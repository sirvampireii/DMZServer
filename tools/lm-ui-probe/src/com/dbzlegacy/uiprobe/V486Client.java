package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.6 Part A probe (test only): the LM client is required with no toggle.
 *
 * <ul>
 *   <li>JOIN: the probe player (a real client with the same LM jar) is in, its handshake lists LM, its hello named
 *       this server's version and it was not disconnected.</li>
 *   <li>FAKE: a server-side fake player (no network handshake, like the DUK stand-ins) is turned away by the login
 *       gate: {@code rejectWithoutClient} answers true, and a posted login event stops at the gate (the rest of
 *       {@code onLogin} never runs for it) and logs the turn-away.</li>
 *   <li>HELLO: a hello from another LM version is a mismatch, a matching or blank one is not, and the disconnect
 *       text names both versions and the install line. (A real old client joining is the rig's mismatch stage.)</li>
 *   <li>TOGGLE: {@code requireLmClient} is gone from the config class; the rig wrote the live file's stale
 *       {@code "requireLmClient": false} (run.sh STALE_REQUIRE=1) and the server still loaded and still gates.</li>
 *   <li>BOOT: the boot line says the client is required with no toggle and no longer prints requireLmClient; the
 *       native self-test passed.</li>
 * </ul>
 *
 * <p>Lines: {@code V486 CLIENT <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V486Client {
    private V486Client() {}

    public static void run(ServerPlayer player, Consumer<String> note) {
        join(player, note);
        fake(player, note);
        hello(note);
        toggle(note);
        boot(note);
    }

    private static String verdict(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    private static void join(ServerPlayer player, Consumer<String> note) {
        boolean lm = LmNativeNetwork.hasNativeClient(player);
        boolean hello = LmNativeNetwork.helloArrived(player);
        String v = LmNativeNetwork.clientVersion(player);
        boolean connected;
        try {
            connected = player.f_8906_ != null
                    && player.m_20194_().m_6846_().m_11259_(player.m_20148_()) == player;
        } catch (Throwable t) {
            connected = false;
        }
        note.accept("V486 CLIENT JOIN a client with the matching LM jar joins and stays (handshake lists LM, hello "
                + "names this version): " + verdict(lm && hello && AdaptiveDifficultyMod.VERSION.equals(v) && connected
                        && !LmNativeNetwork.helloVersionMismatch(v))
                + " | lmClient=" + lm + " hello=" + hello + " clientVersion=" + v + " server="
                + AdaptiveDifficultyMod.VERSION + " connected=" + connected);
    }

    @SuppressWarnings("unchecked")
    private static void fake(ServerPlayer player, Consumer<String> note) {
        String name = "V486Jin";
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe:" + name + ":" + System.nanoTime()).getBytes(StandardCharsets.UTF_8)),
                name);
        ServerPlayer fake = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(), gp);
        boolean noClient = !LmNativeNetwork.hasNativeClient(fake);
        boolean rejected = LmNativeNetwork.rejectWithoutClient(fake);
        note.accept("V486 CLIENT FAKE a fake player (no handshake) is turned away by the login gate: "
                + verdict(noClient && rejected) + " | hasNativeClient=" + !noClient + " rejectWithoutClient=" + rejected);
        // The real login path: post the login event for a second fake; LM's onLogin must stop at the gate, before
        // its first-login bookkeeping (PERSONAL_OFF_THIS_BOOT.add runs only past the gate).
        com.mojang.authlib.GameProfile gp2 = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe:" + name + "2:" + System.nanoTime()).getBytes(StandardCharsets.UTF_8)),
                name + "2");
        ServerPlayer fake2 = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(), gp2);
        // Posting the event on the whole bus reaches other mods' login handlers first, and some of them assume a
        // netty channel (a fake player has none), so LM's handler is called directly with the same event: that is
        // what the bus would run for LM. No exception and no first-login bookkeeping = it returned at the gate.
        String err = "";
        try {
            new com.dbzlegacy.adaptivedifficulty.event.DifficultyEvents().onLogin(
                    new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(fake2));
        } catch (Throwable t) {
            err = t.toString();
        }
        boolean pastGate;
        String seen = "?";
        try {
            java.lang.reflect.Field f = com.dbzlegacy.adaptivedifficulty.event.DifficultyEvents.class
                    .getDeclaredField("PERSONAL_OFF_THIS_BOOT");
            f.setAccessible(true);
            Set<UUID> set = (Set<UUID>) f.get(null);
            pastGate = set.contains(fake2.m_20148_());
            seen = "probePlayerPastGate=" + set.contains(player.m_20148_());
        } catch (Throwable t) {
            pastGate = true;
            seen = "reflect " + t;
        }
        boolean logged = log().contains("LM client required: turning away " + name + "2 (no LM client)");
        // turnAwayLogged reads logs/latest.log, which may lag the console; the server log is checked after the run.
        note.accept("V486 CLIENT FAKE a fake player's login (LM onLogin) stops at the gate (rest of onLogin never runs): "
                + verdict(!pastGate && err.isEmpty()) + " | pastGate=" + pastGate + " turnAwayLogged=" + logged + " "
                + seen + (err.isEmpty() ? "" : " error=" + err));
    }

    private static void hello(Consumer<String> note) {
        String v = AdaptiveDifficultyMod.VERSION;
        boolean pure = LmNativeNetwork.helloVersionMismatch("4.8.5") && LmNativeNetwork.helloVersionMismatch(v + "-dev")
                && !LmNativeNetwork.helloVersionMismatch(v) && !LmNativeNetwork.helloVersionMismatch("")
                && !LmNativeNetwork.helloVersionMismatch(null);
        String msg = LmNativeNetwork.versionMismatchMessage("4.8.5");
        boolean text = msg.contains("version 4.8.5") && msg.contains("version " + v)
                && msg.contains("LegacyMechanics-" + v + ".jar") && !msg.contains("Invalid") && !msg.contains("!");
        note.accept("V486 CLIENT HELLO another LM version is a mismatch, the same or blank is not: " + verdict(pure));
        note.accept("V486 CLIENT HELLO the mismatch message names both versions and the install line: " + verdict(text)
                + " | " + msg);
    }

    private static void toggle(Consumer<String> note) {
        boolean gone;
        try {
            DifficultyConfig.class.getDeclaredField("requireLmClient");
            gone = false;
        } catch (NoSuchFieldException e) {
            gone = true;
        }
        String cfg = "";
        try {
            cfg = Files.readString(Path.of("config", "legacymechanics.json"));
        } catch (Throwable ignored) {
        }
        boolean stale = cfg.contains("\"requireLmClient\": false");
        note.accept("V486 CLIENT TOGGLE requireLmClient is gone; a stale \"requireLmClient\": false line loads and "
                + "changes nothing: " + verdict(gone && DifficultyConfig.get() != null)
                + " | fieldGone=" + gone + " staleLineLeftAfterLoad=" + stale);
    }

    private static void boot(Consumer<String> note) {
        String log = log();
        String line = "";
        for (String l : log.split("\n")) {
            if (l.contains("LM menus ready on")) {
                line = l.trim();
            }
        }
        boolean ok = line.contains("the Legacy Mechanics client " + AdaptiveDifficultyMod.VERSION + " is required")
                && line.contains("no toggle") && !line.contains("requireLmClient");
        boolean selfTest = log.contains("LM native client self-test OK");
        note.accept("V486 CLIENT BOOT the boot line says the client is required with no toggle: " + verdict(ok)
                + " | " + (line.length() > 260 ? line.substring(line.length() - 260) : line));
        note.accept("V486 CLIENT BOOT native client self-test (no toggle, gate, hello, MATCH_VERSION pins) passed: "
                + verdict(selfTest));
    }

    private static String log() {
        try {
            return Files.readString(Path.of("logs", "latest.log"), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            try {
                return new String(Files.readAllBytes(Path.of("logs", "latest.log")), StandardCharsets.ISO_8859_1);
            } catch (Throwable t2) {
                return "";
            }
        }
    }
}
