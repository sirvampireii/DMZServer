package com.dbzlegacy.adaptivedifficulty.command;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.gui.MechanicsGuiApi;
import com.dbzlegacy.adaptivedifficulty.gui.MechanicsMenu;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogData;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogNotice;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraChangelogScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.telemetry.SystemTelemetry;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import com.dbzlegacy.adaptivedifficulty.progression.form.FirstSuperformChoice;
import com.dbzlegacy.adaptivedifficulty.progression.form.FirstSuperformMastery;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * {@code /lm} — Legacy Mechanics hub (player menus + staff admin). 4.7.88: the one command tree; every system's
 * branch ({@code /lm difficulty}, {@code /lm rival}, {@code /lm spar}, {@code /lm dojo}, {@code /lm prestige},
 * {@code /lm character}, {@code /lm progression}, {@code /lm skillcheck}, {@code /lm terminal},
 * {@code /lm admin <system>}) registers into it from its own class; Brigadier merges them.
 */
public final class MechanicsCommands {
    private MechanicsCommands() {}

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new MechanicsCommands());
    }

    @SubscribeEvent
    public void onRegister(RegisterCommandsEvent event) {
        event.getDispatcher().register(build());
        AdaptiveDifficultyMod.LOGGER.info("[{}] registered /lm", AdaptiveDifficultyMod.MOD_ID);
    }

    /**
     * Staff receive the full tree in ClientboundCommandsPacket. Catch a missing
     * ArgumentTypeInfos entry at boot instead of kicking staff on login (the 4.6.205
     * regression). Runs at LOW priority so every LM tree registered during this event
     * (/lm character, /lm progression, /lm prestige, /lm terminal, …) is inside the audited dispatcher.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onRegisterAudit(RegisterCommandsEvent event) {
        CommandTreeArgumentGuard.audit(event.getDispatcher());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = CommandAccess.lmRoot();
        return root.executes(ctx -> open(ctx.getSource(), "main"))
                .then(Commands.m_82127_("gui").executes(ctx -> open(ctx.getSource(), "main")))
                .then(Commands.m_82127_("help").executes(ctx -> playerHelp(ctx.getSource())))
                .then(hudLiteral())
                .then(changelogLiteral())
                .then(Commands.m_82127_("saga").executes(ctx -> openSystem(ctx.getSource(), "saga")))
                .then(Commands.m_82127_("open")
                        .then(LmCommandSuggestions.word("system", LmCommandSuggestions.LM_OPEN_SYSTEMS)
                                .executes(ctx -> openSystem(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "system")))))
                .then(Commands.m_82127_("page")
                        .then(Commands.m_82129_("page", StringArgumentType.word())
                                .executes(ctx -> open(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "page")))))
                .then(Commands.m_82127_("do")
                        .then(CommandAccess.staffLiteral("syslog")
                                .then(LmCommandSuggestions.word("mode", LmCommandSuggestions.SYSLOG_MODES)
                                        .executes(ctx -> {
                                            if (StaffAccess.denyUnlessStaff(ctx.getSource()) == 0) {
                                                return 0;
                                            }
                                            ServerPlayer p = playerOrNull(ctx.getSource());
                                            if (p == null) {
                                                return 0;
                                            }
                                            String msg = MechanicsGuiApi.handleDo(
                                                    p, "syslog",
                                                    StringArgumentType.getString(ctx, "mode"),
                                                    "logs");
                                            p.m_213846_(Component.m_237113_(msg));
                                            return open(ctx.getSource(), "logs");
                                        }))))
                .then(fusionResetLiteral())
                .then(LmRevive.literal())
                .then(masteryLiteral())
                .then(CommandAccess.adminRoot()
                        .executes(ctx -> adminHelp(ctx.getSource()))
                        .then(Commands.m_82127_("help").executes(ctx -> adminHelp(ctx.getSource())))
                        .then(Commands.m_82127_("reload").executes(ctx -> adminReload(ctx.getSource())))
                        .then(Commands.m_82127_("config").executes(ctx -> adminConfig(ctx.getSource())))
                        .then(adminClearRoot())
                        .then(characterCooldownAdmin())
                        .then(Commands.m_82127_("syslog")
                                .executes(ctx -> adminSyslog(ctx.getSource(), "status"))
                                .then(LmCommandSuggestions.word("mode", LmCommandSuggestions.SYSLOG_MODES)
                                        .executes(ctx -> adminSyslog(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "mode")))))
                        .then(adminInspectRoot()));
    }

    /**
     * {@code /lm hud on|off}, bare {@code /lm hud} for the state: the same switch as the More tab's HUD toggle
     * ({@link com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud}, key {@code lm_hud}, default on).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> hudLiteral() {
        return Commands.m_82127_("hud")
                .executes(ctx -> hud(ctx.getSource(), null))
                .then(Commands.m_82127_("status").executes(ctx -> hud(ctx.getSource(), null)))
                .then(Commands.m_82127_("on").executes(ctx -> hud(ctx.getSource(), Boolean.TRUE)))
                .then(Commands.m_82127_("off").executes(ctx -> hud(ctx.getSource(), Boolean.FALSE)));
    }

    private static int hud(CommandSourceStack source, Boolean want) {
        ServerPlayer player = playerOrNull(source);
        if (player == null) {
            return 0;
        }
        if (want != null) {
            com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.set(player, want);
        }
        LmCommandFeedback.tell(source, hudStateLine(player, want != null));
        return 1;
    }

    /** Plain words for the HUD switch. Public for the probe. */
    public static String hudStateLine(ServerPlayer player, boolean changed) {
        boolean on = com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.enabled(player);
        String head = changed ? (on ? "HUD turned on." : "HUD turned off.") : (on ? "Your HUD is on." : "Your HUD is off.");
        String body = on
                ? " Fight, spar and war notices show on your screen. Turn it off with /lm hud off."
                : " Those notices show in chat and boss bars instead. Turn it on with /lm hud on.";
        String color = on ? UltraStyle.GREEN : UltraStyle.YELLOW;
        String extra = on && !com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.takesHud(player)
                ? UltraStyle.GRAY + " The HUD needs the Legacy Mechanics client; without it you still get chat."
                : "";
        return color + head + UltraStyle.GRAY + body + extra;
    }

    /**
     * 4.8.7 (A): {@code /lm changelog}, wired like {@code /lm hud}: bare opens What's new; {@code <version>} opens that
     * release's notes; {@code search <words>} filters. Staff ({@code staffLiteral}): {@code reload}, {@code status},
     * {@code notice <player>} (send the join line again now), {@code forget <player>} (it shows at their next login).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> changelogLiteral() {
        return Commands.m_82127_("changelog")
                .executes(ctx -> changelogOpen(ctx.getSource(), UltraChangelogScreens.PAGE))
                .then(Commands.m_82127_("search")
                        .executes(ctx -> {
                            LmCommandFeedback.tell(ctx.getSource(),
                                    LmCommandMessages.tryCommand("/lm changelog search <words>"));
                            return 0;
                        })
                        .then(Commands.m_82129_("words", StringArgumentType.greedyString())
                                .executes(ctx -> changelogOpen(ctx.getSource(), UltraChangelogScreens.listId(null,
                                        StringArgumentType.getString(ctx, "words"), 0)))))
                .then(CommandAccess.staffLiteral("reload").executes(ctx -> changelogReload(ctx.getSource())))
                .then(CommandAccess.staffLiteral("status").executes(ctx -> changelogStatus(ctx.getSource())))
                .then(CommandAccess.staffLiteral("notice")
                        .then(LmCommandSuggestions.playerWord("player")
                                .executes(ctx -> changelogNotice(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player")))))
                .then(CommandAccess.staffLiteral("forget")
                        .then(LmCommandSuggestions.playerWord("player")
                                .executes(ctx -> changelogForget(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player")))))
                .then(Commands.m_82129_("version", StringArgumentType.word())
                        .executes(ctx -> changelogVersion(ctx.getSource(),
                                StringArgumentType.getString(ctx, "version"))));
    }

    private static int changelogOpen(CommandSourceStack source, String page) {
        ServerPlayer player = playerOrNull(source);
        if (player == null) {
            return 0;
        }
        MechanicsMenu.open(player, page);
        return 1;
    }

    private static int changelogVersion(CommandSourceStack source, String version) {
        String v = version == null ? "" : version.trim();
        if (ChangelogData.release(v) == null) {
            LmCommandFeedback.tell(source, UltraStyle.YELLOW + "There are no notes for version " + v + ". "
                    + UltraStyle.GRAY + "Type /lm changelog to see every release, or /lm changelog search <words>.");
            return 0;
        }
        return changelogOpen(source, UltraChangelogScreens.notesId(v, 0));
    }

    private static int changelogReload(CommandSourceStack source) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        ChangelogData.Loaded l = ChangelogData.reload();
        LmCommandFeedback.tell(source, LmCommandMessages.reloaded("the changelog") + UltraStyle.GRAY + " "
                + l.releases().size() + " releases, " + l.entryCount() + " entries, " + l.overrideFiles()
                + " override files, " + l.hiddenCount() + " hidden.");
        if (!l.errors().isEmpty()) {
            LmCommandFeedback.tell(source, UltraStyle.YELLOW + l.errors().size() + " problem"
                    + (l.errors().size() == 1 ? "" : "s") + " (those entries were skipped). First: " + UltraStyle.GRAY
                    + l.errors().get(0) + UltraStyle.YELLOW + " See /lm changelog status for all of them.");
        }
        return 1;
    }

    /** {@code /lm changelog status}: the switch, the join notice, this version, counts and any load problems. */
    public static String changelogStatusText() {
        DifficultyConfig cfg = DifficultyConfig.get();
        ChangelogData.Loaded l = ChangelogData.get();
        StringBuilder sb = new StringBuilder();
        sb.append(UltraStyle.GOLD).append("Changelog status").append('\n');
        sb.append(UltraStyle.GRAY).append("Changelog: ").append(UltraStyle.WHITE)
                .append(cfg.changelogEnabled ? "on" : "off").append('\n');
        sb.append(UltraStyle.GRAY).append("Join notice: ").append(UltraStyle.WHITE)
                .append(cfg.changelogJoinNotice ? "on, " + cfg.changelogNoticeDelaySeconds + " s after login" : "off")
                .append('\n');
        sb.append(UltraStyle.GRAY).append("This version: ").append(UltraStyle.WHITE)
                .append(AdaptiveDifficultyMod.VERSION).append('\n');
        sb.append(UltraStyle.GRAY).append("Releases: ").append(UltraStyle.WHITE).append(l.releases().size())
                .append(UltraStyle.GRAY).append("  Entries: ").append(UltraStyle.WHITE).append(l.entryCount())
                .append(UltraStyle.GRAY).append("  Override files: ").append(UltraStyle.WHITE).append(l.overrideFiles())
                .append(UltraStyle.GRAY).append("  Hidden: ").append(UltraStyle.WHITE).append(l.hiddenCount())
                .append('\n');
        if (l.errors().isEmpty()) {
            sb.append(UltraStyle.GRAY).append("Load problems: ").append(UltraStyle.GREEN).append("none");
        } else {
            sb.append(UltraStyle.GRAY).append("Load problems (").append(l.errors().size())
                    .append("; those entries were skipped):");
            for (String e : l.errors()) {
                sb.append('\n').append(UltraStyle.YELLOW).append("- ").append(e);
            }
        }
        return sb.toString();
    }

    private static int changelogStatus(CommandSourceStack source) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        LmCommandFeedback.tellLines(source, changelogStatusText());
        return 1;
    }

    private static int changelogNotice(CommandSourceStack source, String name) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        ServerPlayer target = onlinePlayer(source.m_81377_(), name);
        if (target == null) {
            LmCommandFeedback.tell(source, LmCommandMessages.playerOffline(name));
            return 0;
        }
        ChangelogNotice.send(target);
        LmCommandFeedback.tell(source, UltraStyle.GREEN + "Sent the What's new line to " + target.m_6302_() + ".");
        return 1;
    }

    private static int changelogForget(CommandSourceStack source, String name) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        String want = name == null ? "" : name.trim();
        java.util.UUID id = null;
        ServerPlayer target = onlinePlayer(source.m_81377_(), want);
        if (target != null) {
            id = target.m_20148_();
        } else {
            for (java.util.Map.Entry<java.util.UUID, String> e
                    : net.minecraftforge.common.UsernameCache.getMap().entrySet()) {
                if (e.getValue() != null && e.getValue().equalsIgnoreCase(want)) {
                    id = e.getKey();
                }
            }
        }
        if (id == null) {
            LmCommandFeedback.tell(source, LmCommandMessages.playerNotFound(want));
            return 0;
        }
        ChangelogNotice.forget(id);
        LmCommandFeedback.tell(source, UltraStyle.GREEN + "Done. " + (target != null ? target.m_6302_() : want)
                + " gets the What's new line again at their next login.");
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> adminClearRoot() {
        return Commands.m_82127_("clear")
                .then(LmCommandSuggestions.word("player", LmCommandSuggestions.CLEAR_TARGETS)
                        .executes(ctx -> adminClear(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "player"),
                                "all"))
                        .then(LmCommandSuggestions.word("scope", LmCommandSuggestions.LM_CLEAR_SCOPES)
                                .executes(ctx -> adminClear(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player"),
                                        StringArgumentType.getString(ctx, "scope")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> characterCooldownClearTree() {
        return Commands.m_82127_("clear")
                .executes(ctx -> {
                    LmCommandFeedback.tell(ctx.getSource(),
                            LmCommandMessages.tryCommand(
                                    "/lm admin character cooldown clear <player> [race|class|reskin|all]"));
                    return 0;
                })
                .then(LmCommandSuggestions.playerWord("player")
                        .executes(ctx -> adminCharacterCooldownClear(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "player"),
                                "all"))
                        .then(LmCommandSuggestions.word(
                                        "kind", LmCommandSuggestions.LM_CHARACTER_COOLDOWN_KINDS)
                                .executes(ctx -> adminCharacterCooldownClear(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player"),
                                        StringArgumentType.getString(ctx, "kind")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> masteryLiteral() {
        return CommandAccess.staffLiteral("mastery")
                .then(masteryGrant("grant-first-superform", FirstSuperformChoice.Kind.SUPER))
                .then(masteryGrant("grant-first-legendary", FirstSuperformChoice.Kind.LEGENDARY))
                .then(masteryGrant("grant-first-godform", FirstSuperformChoice.Kind.GOD));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> masteryGrant(
            String name, FirstSuperformChoice.Kind kind) {
        String usage = "/lm mastery " + name + " <amount> [player]";
        String consoleUsage = "/lm mastery " + name + " <amount> <player>";
        return Commands.m_82127_(name)
                .executes(ctx -> {
                    LmCommandFeedback.tell(ctx.getSource(), LmCommandMessages.tryCommand(usage));
                    return 0;
                })
                .then(Commands.m_82129_("amount", DoubleArgumentType.doubleArg(0.01))
                        .executes(ctx -> grantMastery(
                                ctx.getSource(),
                                DoubleArgumentType.getDouble(ctx, "amount"),
                                null,
                                kind,
                                consoleUsage))
                        .then(LmCommandSuggestions.playerWord("player")
                                .executes(ctx -> grantMastery(
                                        ctx.getSource(),
                                        DoubleArgumentType.getDouble(ctx, "amount"),
                                        StringArgumentType.getString(ctx, "player"),
                                        kind,
                                        consoleUsage))))
                .then(LmCommandSuggestions.playerWordUnlessNumber("target")
                        .then(Commands.m_82129_("masteryAmount", DoubleArgumentType.doubleArg(0.01))
                                .executes(ctx -> grantMastery(
                                        ctx.getSource(),
                                        DoubleArgumentType.getDouble(ctx, "masteryAmount"),
                                        StringArgumentType.getString(ctx, "target"),
                                        kind,
                                        consoleUsage))));
    }

    /**
     * Bukkit and console entry. Mohist owns {@code /lm}, so a named player has to
     * resolve here when the GUI plugin calls in, and when brigadier already parsed
     * {@code <player> <amount>} or {@code <amount> <player>}.
     */
    public static String grantNamed(
            MinecraftServer server,
            String playerName,
            double amount,
            String kindToken,
            boolean notifyTarget) {
        FirstSuperformChoice.Kind kind = kindFromToken(kindToken);
        if (kind == null || server == null || playerName == null || playerName.isBlank()) {
            return LmCommandMessages.tryCommand(
                    "/lm mastery grant-first-superform <amount> <player>");
        }
        ServerPlayer target = onlinePlayer(server, playerName);
        if (target == null) {
            return LmCommandMessages.playerOffline(playerName);
        }
        return finishGrant(target, amount, kind, notifyTarget).message;
    }

    private static int grantMastery(
            CommandSourceStack source,
            double amount,
            String playerName,
            FirstSuperformChoice.Kind kind,
            String consoleUsage) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        ServerPlayer target;
        if (playerName == null || playerName.isBlank()) {
            target = source.m_230896_();
            if (target == null) {
                LmCommandFeedback.tell(source, LmCommandMessages.tryCommand(consoleUsage));
                return 0;
            }
        } else {
            target = onlinePlayer(source.m_81377_(), playerName);
            if (target == null) {
                LmCommandFeedback.tell(source, LmCommandMessages.playerOffline(playerName));
                return 0;
            }
        }
        FirstSuperformMastery.Outcome outcome = finishGrant(
                target, amount, kind, source.m_230896_() != target);
        LmCommandFeedback.tell(source, outcome.message);
        return outcome.ok ? 1 : 0;
    }

    private static FirstSuperformMastery.Outcome finishGrant(
            ServerPlayer target,
            double amount,
            FirstSuperformChoice.Kind kind,
            boolean notifyTarget) {
        FirstSuperformMastery.Outcome outcome = FirstSuperformMastery.grant(target, amount, kind);
        if (outcome.ok && notifyTarget && target != null) {
            target.m_213846_(Component.m_237113_(UltraStyle.noticeLine(noticeFor(kind))));
        }
        return outcome;
    }

    private static FirstSuperformChoice.Kind kindFromToken(String token) {
        if (token == null) {
            return null;
        }
        String lower = token.toLowerCase(Locale.ROOT);
        // Most specific first, so a future token cannot match two kinds.
        if (lower.contains("god")) {
            return FirstSuperformChoice.Kind.GOD;
        }
        if (lower.contains("legendary")) {
            return FirstSuperformChoice.Kind.LEGENDARY;
        }
        if (lower.contains("super")) {
            return FirstSuperformChoice.Kind.SUPER;
        }
        return null;
    }

    private static String noticeFor(FirstSuperformChoice.Kind kind) {
        if (kind == FirstSuperformChoice.Kind.LEGENDARY) {
            return "Mastery was granted on your first legendary form.";
        }
        if (kind == FirstSuperformChoice.Kind.GOD) {
            return "Mastery was granted on your first god form.";
        }
        return "Mastery was granted on your first super form.";
    }

    private static LiteralArgumentBuilder<CommandSourceStack> fusionResetLiteral() {
        return CommandAccess.staffLiteral("fusionreset")
                .executes(ctx -> {
                    LmCommandFeedback.tell(ctx.getSource(),
                            LmCommandMessages.tryCommand("/lm fusionreset <player>"));
                    return 0;
                })
                .then(LmCommandSuggestions.playerWord("player")
                        .executes(ctx -> fusionReset(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "player"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> characterCooldownAdmin() {
        return Commands.m_82127_("character")
                .then(Commands.m_82127_("cooldown")
                        .then(characterCooldownClearTree()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> adminInspectRoot() {
        return Commands.m_82127_("inspect")
                .executes(ctx -> {
                    LmCommandFeedback.tell(ctx.getSource(),
                            LmCommandMessages.tryCommand("/lm admin inspect <player>"));
                    LmCommandFeedback.tell(ctx.getSource(),
                            LmCommandMessages.tryCommand("/lm admin inspect clear"));
                    return 0;
                })
                .then(Commands.m_82127_("clear")
                        .executes(ctx -> adminInspect(ctx.getSource(), "clear", "hub")))
                .then(LmCommandSuggestions.playerWord("player")
                        .executes(ctx -> adminInspect(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "player"),
                                "hub"))
                        .then(LmCommandSuggestions.word(
                                        "system", LmCommandSuggestions.LM_INSPECT_SYSTEMS)
                                .executes(ctx -> adminInspect(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player"),
                                        StringArgumentType.getString(ctx, "system")))));
    }

    private static int open(CommandSourceStack source, String page) {
        ServerPlayer player = playerOrNull(source);
        if (player == null) {
            return 0;
        }
        MechanicsMenu.open(player, page);
        return 1;
    }

    private static int openSystem(CommandSourceStack source, String system) {
        ServerPlayer player = playerOrNull(source);
        if (player == null) {
            return 0;
        }
        return openSystemMenu(player, system) ? 1 : 0;
    }

    /** Opens the standard LM inventory/chat menu for a system (shared with staff CNPC test GUI). */
    public static boolean openSystemMenu(ServerPlayer player, String system) {
        if (player == null) {
            return false;
        }
        String s = system == null ? "" : system.toLowerCase();
        // Prefer Bukkit companion when present; Forge opens chat/menu fallbacks.
        return switch (s) {
            case "difficulty", "diff" -> {
                com.dbzlegacy.adaptivedifficulty.gui.DifficultyMenu.open(player, "main");
                yield true;
            }
            case "rival" -> {
                com.dbzlegacy.adaptivedifficulty.gui.RivalMenu.open(player, "main");
                yield true;
            }
            case "spar", "sparring" -> {
                com.dbzlegacy.adaptivedifficulty.gui.SparMenu.open(player, "main");
                yield true;
            }
            // 4.7.88: the same destinations as the hub's Dojo tile (open:dojo -> dojo|main -> openDojoEntry, which
            // shows the "Your dojos" picker first for a player in two dojos) and Goals tab (hub|goals).
            case "dojo" -> {
                com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.openDojoEntry(player);
                yield true;
            }
            case "goals" -> {
                com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui.open(
                        player, "hub", com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraHubScreens.PAGE_GOALS);
                yield true;
            }
            case "progression", "prog" -> {
                if (!StaffAccess.isStaff(player)) {
                    player.m_213846_(Component.m_237113_(LmCommandMessages.STAFF_ONLY));
                    yield false;
                }
                com.dbzlegacy.adaptivedifficulty.gui.ProgressionMenu.open(player, "main");
                yield true;
            }
            case "prestige" -> {
                com.dbzlegacy.adaptivedifficulty.gui.PrestigeMenu.open(player, "main");
                yield true;
            }
            case "character", "characterservices", "charservices", "char" -> {
                com.dbzlegacy.adaptivedifficulty.gui.CharacterServicesMenu.open(player, "main");
                yield true;
            }
            case "android_remove", "androidremove", "removeandroid" -> {
                com.dbzlegacy.adaptivedifficulty.gui.ProgressionMenu.open(player, "android_remove");
                yield true;
            }
            case "skills", "skill" -> {
                if (!StaffAccess.isStaff(player)) {
                    player.m_213846_(Component.m_237113_(LmCommandMessages.STAFF_ONLY));
                    yield false;
                }
                com.dbzlegacy.adaptivedifficulty.gui.SkillsMenu.open(player, "core");
                yield true;
            }
            case "skillcheck" -> {
                if (!StaffAccess.hasSkillCheck(player)) {
                    player.m_213846_(Component.m_237113_(LmCommandMessages.SKILLCHECK_DONATOR));
                    yield false;
                }
                com.dbzlegacy.adaptivedifficulty.progression.shop.SkillCheckService.open(player, "core");
                yield true;
            }
            case "saga", "sagareset", "saga_reset" -> {
                com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui.open(player, "character", "reset");
                yield true;
            }
            case "config", "cfgedit", "configeditor" -> {
                if (!StaffAccess.isStaff(player)) {
                    player.m_213846_(Component.m_237113_(LmCommandMessages.STAFF_ONLY));
                    yield false;
                }
                com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui.open(player, "config", "list");
                yield true;
            }
            case "hub", "main", "help", "lm", "legacymechanics" -> {
                MechanicsMenu.open(player, "main");
                yield true;
            }
            default -> {
                player.m_213846_(Component.m_237113_(LmCommandMessages.unknownOpenTarget(
                        s,
                        "difficulty, rival, spar, dojo, goals, prestige, character, skillcheck, saga")));
                yield false;
            }
        };
    }

    private static int playerHelp(CommandSourceStack source) {
        LmCommandFeedback.tellLines(source, LmCommandHelp.lmPlayer());
        return 1;
    }

    private static int adminHelp(CommandSourceStack source) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        LmCommandFeedback.tellLines(source, LmCommandHelp.lmAdmin());
        return 1;
    }

    private static int adminInspect(CommandSourceStack source, String playerName, String system) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        ServerPlayer admin = playerOrNull(source);
        if (admin == null) {
            source.m_81352_(Component.m_237113_(LmCommandMessages.PLAYERS_ONLY_INSPECT));
            return 0;
        }
        if (playerName == null || playerName.isBlank()
                || "clear".equalsIgnoreCase(playerName)
                || "self".equalsIgnoreCase(playerName)
                || "me".equalsIgnoreCase(playerName)) {
            return com.dbzlegacy.adaptivedifficulty.gui.ForgeInspectGui.clear(admin) ? 1 : 0;
        }
        ServerPlayer subject = admin.m_20194_() == null
                ? null
                : admin.m_20194_().m_6846_().m_11255_(playerName.trim());
        if (subject == null && admin.m_20194_() != null) {
            String want = playerName.trim().toLowerCase();
            for (ServerPlayer p : admin.m_20194_().m_6846_().m_11314_()) {
                if (p.m_7755_().getString().toLowerCase().equals(want)) {
                    subject = p;
                    break;
                }
            }
        }
        if (subject == null) {
            admin.m_213846_(Component.m_237113_(LmCommandMessages.playerOffline(playerName)));
            return 0;
        }
        String sys = system == null || system.isBlank() ? "hub" : system;
        return com.dbzlegacy.adaptivedifficulty.gui.ForgeInspectGui.open(admin, subject, sys) ? 1 : 0;
    }

    private static int adminClear(CommandSourceStack source, String player, String scope) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        String msg = com.dbzlegacy.adaptivedifficulty.data.PlayerDataClear.clear(
                source.m_81377_(), player, scope);
        LmCommandFeedback.tellLines(source, msg);
        return msg != null && msg.startsWith(UltraStyle.RED) ? 0 : 1;
    }

    private static int fusionReset(CommandSourceStack source, String player) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        ServerPlayer target = onlinePlayer(source.m_81377_(), player);
        if (target == null) {
            LmCommandFeedback.tell(source, LmCommandMessages.playerOffline(player));
            return 0;
        }
        String msg = FusionCooldownReset.reset(target);
        LmCommandFeedback.tell(source, msg);
        if (source.m_230896_() != target && msg != null && !msg.startsWith(UltraStyle.RED)) {
            target.m_213846_(Component.m_237113_(
                    UltraStyle.noticeLine("Staff cleared your fusion cooldown.")));
        }
        return msg != null && msg.startsWith(UltraStyle.RED) ? 0 : 1;
    }

    static ServerPlayer onlinePlayer(MinecraftServer server, String raw) {
        if (server == null || raw == null || raw.isBlank()) {
            return null;
        }
        String name = raw.trim();
        ServerPlayer exact = server.m_6846_().m_11255_(name);
        if (exact != null) {
            return exact;
        }
        String want = name.toLowerCase(Locale.ROOT);
        for (ServerPlayer candidate : server.m_6846_().m_11314_()) {
            String online = candidate.m_6302_();
            if (online != null && online.toLowerCase(Locale.ROOT).equals(want)) {
                return candidate;
            }
        }
        return null;
    }

    private static int adminCharacterCooldownClear(CommandSourceStack source, String player, String kind) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        String msg = com.dbzlegacy.adaptivedifficulty.data.PlayerDataClear.clearCharacterCooldowns(
                source.m_81377_(), player, kind);
        LmCommandFeedback.tellLines(source, msg);
        return msg != null && msg.startsWith(UltraStyle.RED) ? 0 : 1;
    }

    private static int adminConfig(CommandSourceStack source) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        return openSystem(source, "config");
    }

    private static int adminReload(CommandSourceStack source) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        boolean ok = DifficultyConfig.reload();
        LmCommandFeedback.tell(
                source,
                ok
                        ? LmCommandMessages.reloaded("Legacy Mechanics config")
                        : UltraStyle.dangerLine(
                                "Config reload failed—check the server log. Your live settings are unchanged."));
        return ok ? 1 : 0;
    }

    private static int adminSyslog(CommandSourceStack source, String mode) {
        if (StaffAccess.denyUnlessStaff(source) == 0) {
            return 0;
        }
        String m = mode == null ? "status" : mode.toLowerCase();
        String msg = switch (m) {
            case "on", "true", "enable" -> {
                SystemTelemetry.setEnabled(true);
                yield UltraStyle.confirm("Event log ON");
            }
            case "off", "false", "disable" -> {
                SystemTelemetry.setEnabled(false);
                yield UltraStyle.noticeLine("Event log OFF");
            }
            case "flush" -> {
                SystemTelemetry.flushAndClose();
                yield UltraStyle.confirm("Logs flushed.");
            }
            default -> UltraStyle.LABEL + SystemTelemetry.statusLine();
        };
        LmCommandFeedback.tellLines(source, msg);
        return 1;
    }

    private static ServerPlayer playerOrNull(CommandSourceStack source) {
        ServerPlayer player = source.m_230896_();
        if (player == null) {
            source.m_81352_(Component.m_237113_(LmCommandMessages.PLAYERS_ONLY));
        }
        return player;
    }
}
