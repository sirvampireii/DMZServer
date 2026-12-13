package com.dbzlegacy.adaptivedifficulty.command;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Mohist routes player chat through Bukkit. Registers Bukkit commands that forward the
 * full line to Forge Brigadier (with Brigadier tab complete). LegacyMechanicsGUI must
 * not be installed — it owns chest menus and disables this bridge when present.
 */
public final class MohistCommandBridge {
    private static volatile boolean registered;

    private MohistCommandBridge() {}

    public static void tryRegister(MinecraftServer server) {
        if (registered || server == null) {
            return;
        }
        try {
            Class<?> bukkit = Class.forName("org.bukkit.Bukkit");
            Object pluginManager = bukkit.getMethod("getPluginManager").invoke(null);
            Object legacyGui = pluginManager.getClass().getMethod("getPlugin", String.class)
                    .invoke(pluginManager, "LegacyMechanicsGUI");
            if (legacyGui != null) {
                AdaptiveDifficultyMod.LOGGER.error(
                        "[{}] LegacyMechanicsGUI is loaded — remove plugins/LegacyMechanicsGUI-*.jar "
                                + "and restart. Chest menus and duplicate /lm handlers are active.",
                        AdaptiveDifficultyMod.MOD_ID);
            }
            Object hostPlugin = pluginManager.getClass().getMethod("getPlugin", String.class)
                    .invoke(pluginManager, AdaptiveDifficultyMod.MOD_ID);
            if (hostPlugin == null) {
                hostPlugin = pluginManager.getClass().getMethod("getPlugin", String.class)
                        .invoke(pluginManager, "LegacyMechanics");
            }
            if (hostPlugin == null) {
                AdaptiveDifficultyMod.LOGGER.warn(
                        "[{}] Mohist command bridge: no Bukkit plugin host for {}",
                        AdaptiveDifficultyMod.MOD_ID,
                        AdaptiveDifficultyMod.MOD_ID);
                return;
            }
            Object commandMap = bukkit.getMethod("getCommandMap").invoke(null);
            Class<?> commandExecutor = Class.forName("org.bukkit.command.CommandExecutor");
            Object executor = Proxy.newProxyInstance(
                    commandExecutor.getClassLoader(),
                    new Class<?>[] {commandExecutor},
                    (proxy, method, args) -> {
                        if (!"onCommand".equals(method.getName()) || args == null || args.length < 4) {
                            return false;
                        }
                        Object sender = args[0];
                        String label = String.valueOf(args[2]);
                        String[] cmdArgs = (String[]) args[3];
                        dispatch(server, sender, label, cmdArgs);
                        return true;
                    });

            Class<?> tabCompleter = Class.forName("org.bukkit.command.TabCompleter");
            Object tabCompleterProxy = Proxy.newProxyInstance(
                    tabCompleter.getClassLoader(),
                    new Class<?>[] {tabCompleter},
                    (proxy, method, args) -> {
                        if (!"onTabComplete".equals(method.getName()) || args == null || args.length < 4) {
                            return Collections.emptyList();
                        }
                        Object sender = args[0];
                        String label = String.valueOf(args[2]);
                        String[] cmdArgs = (String[]) args[3];
                        return tabComplete(server, sender, label, cmdArgs);
                    });

            Class<?> pluginCommandClass = Class.forName("org.bukkit.command.PluginCommand");
            Constructor<?> ctor = pluginCommandClass.getDeclaredConstructor(String.class,
                    Class.forName("org.bukkit.plugin.Plugin"));
            ctor.setAccessible(true);

            // 4.7.88: every LM command lives under /lm, so the bridge forwards /lm only. The old top-level roots
            // (difficulty, diff, rival, spar, progression, prestige, padmin, character, skillcheck, skills,
            // enddragon, androidify, terminal) are gone; vanilla keeps its own difficulty command.
            registerOne(server, commandMap, pluginCommandClass, ctor, hostPlugin, executor, tabCompleterProxy,
                    "lm", List.of(), null);

            registered = true;
            AdaptiveDifficultyMod.LOGGER.info(
                    "[{}] Mohist Bukkit→Forge command bridge registered (Forge-only mode)",
                    AdaptiveDifficultyMod.MOD_ID);
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn(
                    "[{}] Mohist command bridge failed (non-Mohist server?): {}",
                    AdaptiveDifficultyMod.MOD_ID,
                    t.toString());
        }
    }

    private static void registerOne(
            MinecraftServer server,
            Object commandMap,
            Class<?> pluginCommandClass,
            Constructor<?> ctor,
            Object hostPlugin,
            Object executor,
            Object tabCompleter,
            String name,
            List<String> aliases,
            String bukkitPermission) throws ReflectiveOperationException {
        Object cmd = ctor.newInstance(name, hostPlugin);
        cmd.getClass().getMethod("setExecutor", Class.forName("org.bukkit.command.CommandExecutor"))
                .invoke(cmd, executor);
        cmd.getClass().getMethod("setTabCompleter", Class.forName("org.bukkit.command.TabCompleter"))
                .invoke(cmd, tabCompleter);
        if (!aliases.isEmpty()) {
            cmd.getClass().getMethod("setAliases", List.class).invoke(cmd, aliases);
        }
        if (bukkitPermission != null && !bukkitPermission.isBlank()) {
            cmd.getClass().getMethod("setPermission", String.class).invoke(cmd, bukkitPermission);
        }
        cmd.getClass().getMethod("setDescription", String.class)
                .invoke(cmd, "LegacyMechanics → Forge (" + name + ")");
        Method register = commandMap.getClass().getMethod("register", String.class,
                Class.forName("org.bukkit.command.Command"));
        register.invoke(commandMap, name, cmd);
    }

    static void dispatch(MinecraftServer server, Object sender, String label, String[] args) {
        CommandSourceStack source = commandSource(server, sender);
        if (source == null) {
            return;
        }
        String[] coalesced = LmAdminArgCoalesce.forMohist(label, args);
        String line = commandLine(label, coalesced);
        try {
            server.m_129892_().m_230957_(source, line);
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] Command dispatch failed for /{}: {}",
                    AdaptiveDifficultyMod.MOD_ID, line, t.toString());
        }
    }

    private static List<String> tabComplete(
            MinecraftServer server, Object sender, String label, String[] args) {
        CommandSourceStack source = commandSource(server, sender);
        if (source == null) {
            return Collections.emptyList();
        }
        String[] coalesced = LmAdminArgCoalesce.forMohist(label, args);
        String line = commandLine(label, coalesced);
        if (LmCommandSuggestions.needsTrailingSpaceForTab(label, coalesced, source) && !line.endsWith(" ")) {
            line = line + " ";
        }
        try {
            var dispatcher = server.m_129892_().m_82094_();
            // 4.7.88: only nodes this sender may use (admin nodes need staff in creative).
            List<String> usable = LmCommandSuggestions.usableSuggestions(dispatcher, source, line);
            List<String> out = new ArrayList<>();
            String partial = LmCommandSuggestions.playerNamePartial(label, coalesced, source);
            if (LmCommandSuggestions.expectsPlayerName(label, coalesced, source)) {
                List<String> players = LmCommandSuggestions.isOfflineClearSlot(label, coalesced)
                        ? LmCommandSuggestions.filterClearTargets(source, partial)
                        : LmCommandSuggestions.filterPlayerSlot(label, coalesced, source, partial);
                if (!players.isEmpty()) {
                    return players;
                }
            }
            for (String text : usable) {
                if (!partial.isEmpty() && !text.toLowerCase(Locale.ROOT).startsWith(partial.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                out.add(text);
            }
            return out;
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.debug("[{}] Tab complete failed for /{}: {}",
                    AdaptiveDifficultyMod.MOD_ID, line, t.toString());
            return Collections.emptyList();
        }
    }

    private static String commandLine(String label, String[] args) {
        StringBuilder line = new StringBuilder(label);
        if (args != null) {
            for (String arg : args) {
                line.append(' ');
                if (arg != null) {
                    line.append(arg);
                }
            }
        }
        return line.toString();
    }

    /**
     * The Forge source for a Bukkit sender. 4.8.15: only the real console (and RCON) becomes the server's own
     * source; a player becomes a source carrying that player's own permission level; anything else the bridge
     * cannot resolve to an online player (command blocks, proxied or NPC senders) gets {@code null}, so the
     * command does not run at all instead of running as the console.
     */
    public static CommandSourceStack commandSource(MinecraftServer server, Object sender) {
        if (server == null || sender == null) {
            return null;
        }
        String senderName = sender.getClass().getName();
        if (isBukkitConsole(sender)) {
            return server.m_129893_();
        }
        try {
            Object handle = sender.getClass().getMethod("getHandle").invoke(sender);
            if (handle instanceof ServerPlayer sp) {
                return forPlayer(sp);
            }
            if (handle != null) {
                // A Bukkit sender with a non-player handle (command block, entity): never a player or console.
                return refuse(sender);
            }
        } catch (Throwable ignored) {
        }
        if (senderName.contains("Player")) {
            try {
                Object uuidObj = sender.getClass().getMethod("getUniqueId").invoke(sender);
                if (uuidObj instanceof UUID uuid) {
                    ServerPlayer sp = server.m_6846_().m_11259_(uuid);
                    if (sp != null) {
                        return forPlayer(sp);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return refuse(sender);
    }

    /**
     * The real console or RCON, by Bukkit interface (Mohist's console class is {@code ColouredConsoleSender}, so a
     * name match is not enough). A proxied sender is never the console.
     */
    private static boolean isBukkitConsole(Object sender) {
        for (String type : new String[] {
                "org.bukkit.command.ConsoleCommandSender", "org.bukkit.command.RemoteConsoleCommandSender"}) {
            try {
                if (Class.forName(type, false, sender.getClass().getClassLoader()).isInstance(sender)) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        String name = sender.getClass().getName();
        return !name.contains("Proxied")
                && (name.endsWith("ConsoleCommandSender") || name.endsWith("ColouredConsoleSender"));
    }

    private static CommandSourceStack refuse(Object sender) {
        AdaptiveDifficultyMod.LOGGER.warn(
                "[{}] /lm from a sender that is neither the console nor an online player ({}) was not run.",
                AdaptiveDifficultyMod.MOD_ID, sender == null ? "null" : sender.getClass().getSimpleName());
        return null;
    }

    /**
     * Entity-attached stack so feedback and brigadier suggestions reach the player on Mohist. 4.8.15: the stack
     * carries the player's own permission level (their op level, 0 for a normal player). It used to copy the
     * console's level 4 unchanged, which let every bridged player pass level checks meant for staff.
     */
    public static CommandSourceStack forPlayer(ServerPlayer sp) {
        MinecraftServer server = sp == null ? null : sp.m_20194_();
        if (server == null) {
            return null;
        }
        return server.m_129893_().m_81329_(sp).m_81325_(playerPermissionLevel(sp));
    }

    /** Highest vanilla permission level (0-4) the player holds. */
    public static int playerPermissionLevel(ServerPlayer sp) {
        if (sp == null) {
            return 0;
        }
        for (int level = 4; level > 0; level--) {
            try {
                if (sp.m_20310_(level)) {
                    return level;
                }
            } catch (Throwable ignored) {
                return 0;
            }
        }
        return 0;
    }
}
