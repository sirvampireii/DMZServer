package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.data.ChangelogNotice;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * LM 4.8.7 Part D probe (test only): DUK agents are exempt from the LM client login gate.
 *
 * <p>Needs DUK on the rig server only ({@code RIG_SERVER_ONLY=<dmzultimatekey jar>}; DUK has no network channel, so
 * the client does not need it). The agent is a real DUK agent: DUK's own {@code Agents.spawn} builds the AgentPlayer
 * and logs it in through {@code PlayerList.placeNewPlayer} with DUK's AgentConnection (the path live uses), and DUK's
 * own {@code Agents.despawn} logs it out through {@code PlayerList.remove} (the path that hit Ultra's slot logout).
 *
 * <ul>
 *   <li>SELFTEST: isDukAgent(null) is false; with DUK loaded the lookup resolves to Agents.isAgent(Entity).</li>
 *   <li>REAL / FAKE: the probe player (real client) is not an agent and has the LM client; a Forge FakePlayer (LM's
 *       probe shape) is not an agent and is still turned away by the gate.</li>
 *   <li>AGENT: the spawned agent is an agent, has no LM client, is online past the gate (onLogin ran on), the log has
 *       "exempting DUK agent" once and no "turning away" for it, and no changelog notice is queued or written.</li>
 *   <li>STAY: still online after the hold ({@code -Duiprobe.dukHoldTicks}, default 200; the v487duk run holds past 5
 *       minutes).</li>
 *   <li>LOGOUT: after DUK's despawn, no "could not save / read ...'s character slot" line for it.</li>
 * </ul>
 *
 * <p>Lines: {@code V487 DUK <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V487Duk {
    private V487Duk() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;
    private static Consumer<String> note;
    private static ServerPlayer agent;
    private static String agentName;
    private static int logStart;

    private static void later(int ticks, Runnable r) {
        int last = STEPS.isEmpty() ? now : STEPS.peekLast().at();
        STEPS.add(new Step(last + ticks, r));
    }

    /** UiProbe calls this every server tick; true while steps remain. {@code done} runs once at the end. */
    public static boolean tick(Runnable done) {
        if (STEPS.isEmpty()) {
            if (onDone != null) {
                Runnable r = onDone;
                onDone = null;
                r.run();
            }
            return false;
        }
        onDone = done;
        now++;
        while (!STEPS.isEmpty() && STEPS.peekFirst().at() <= now) {
            Step s = STEPS.pollFirst();
            try {
                s.work().run();
            } catch (Throwable t) {
                line("STEP error " + t, false, "");
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v487 duk step", t);
            }
        }
        return true;
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V487 DUK " + what + ": " + (ok ? "PASS" : "FAIL") + (detail.isEmpty() ? "" : " | " + detail));
    }

    public static void run(ServerPlayer player, Consumer<String> out) {
        note = out;
        STEPS.clear();
        now = 0;
        MinecraftServer server = player.m_20194_();
        boolean duk = net.minecraftforge.fml.ModList.get().isLoaded("dmzultimatekey");

        Method m = null;
        String mErr = "";
        try {
            Method look = LmNativeNetwork.class.getDeclaredMethod("dukIsAgentMethod");
            look.setAccessible(true);
            m = (Method) look.invoke(null);
        } catch (Throwable t) {
            mErr = t.toString();
        }
        boolean target = m != null && m.getDeclaringClass().getName().equals("com.dmzlegacy.ultimatekey.agent.Agents")
                && m.getName().equals("isAgent") && m.getParameterCount() == 1
                && m.getParameterTypes()[0] == net.minecraft.world.entity.Entity.class;
        line("SELFTEST isDukAgent(null) is false; with DUK loaded the lookup is DUK's Agents.isAgent(Entity)",
                !LmNativeNetwork.isDukAgent(null) && (duk ? target : m == null),
                "dmzultimatekey loaded=" + duk + " method=" + (m == null ? "none " + mErr : m.toGenericString()));

        boolean realOk = !LmNativeNetwork.isDukAgent(player) && LmNativeNetwork.hasNativeClient(player);
        line("REAL the probe player (real client) is not an agent and has the LM client", realOk,
                "isDukAgent=" + LmNativeNetwork.isDukAgent(player) + " hasNativeClient=" + LmNativeNetwork.hasNativeClient(player));

        String fname = "V487Fake";
        ServerPlayer fake = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(),
                new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(("uiprobe:" + fname + ":" + System.nanoTime())
                        .getBytes(StandardCharsets.UTF_8)), fname));
        boolean fakeAgent = LmNativeNetwork.isDukAgent(fake);
        boolean fakeRejected = LmNativeNetwork.rejectWithoutClient(fake);
        line("FAKE a Forge FakePlayer (LM probe shape) is not a DUK agent and is still turned away by the gate",
                !fakeAgent && fakeRejected, "isDukAgent=" + fakeAgent + " rejectWithoutClient=" + fakeRejected);

        if (!duk) {
            note.accept("V487 DUK AGENT skipped: DUK is not on this rig server (the v487duk run adds it)");
            return;
        }
        int hold = Integer.getInteger("uiprobe.dukHoldTicks", 200);
        agentName = "V487Agent";
        logStart = log().length();
        later(5, () -> spawn(server, player));
        later(60, V487Duk::checkLogin);
        later(hold, () -> checkStay(server, hold));
        later(5, V487Duk::despawn);
        later(60, V487Duk::checkLogout);
    }

    private static void spawn(MinecraftServer server, ServerPlayer player) {
        try {
            Class<?> agents = Class.forName("com.dmzlegacy.ultimatekey.agent.Agents");
            Method spawn = agents.getDeclaredMethod("spawn", MinecraftServer.class, String.class,
                    net.minecraft.server.level.ServerLevel.class, Vec3.class);
            spawn.setAccessible(true);
            Vec3 at = player.m_20182_().m_82520_(6, 0, 6);
            agent = (ServerPlayer) spawn.invoke(null, server, agentName, player.m_284548_(), at);
            note.accept("V487 DUK SETUP spawned " + (agent == null ? "null" : agent.getClass().getName() + " "
                    + agent.m_7755_().getString()) + " through DUK's Agents.spawn (placeNewPlayer, AgentConnection)");
        } catch (Throwable t) {
            Throwable c = t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null ? t.getCause() : t;
            line("SETUP DUK's Agents.spawn made an agent", false, c.toString());
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v487 duk spawn", c);
        }
    }

    @SuppressWarnings("unchecked")
    private static void checkLogin() {
        if (agent == null) {
            line("AGENT the agent logged in", false, "no agent");
            return;
        }
        MinecraftServer server = agent.m_20194_();
        String name = agent.m_7755_().getString();
        boolean isAgent = LmNativeNetwork.isDukAgent(agent);
        boolean noClient = !LmNativeNetwork.hasNativeClient(agent);
        boolean online = server.m_6846_().m_11259_(agent.m_20148_()) == agent && !agent.m_213877_();
        boolean pastGate;
        try {
            java.lang.reflect.Field f = com.dbzlegacy.adaptivedifficulty.event.DifficultyEvents.class
                    .getDeclaredField("PERSONAL_OFF_THIS_BOOT");
            f.setAccessible(true);
            pastGate = ((Set<UUID>) f.get(null)).contains(agent.m_20148_());
        } catch (Throwable t) {
            pastGate = false;
        }
        line("AGENT the spawned player is a DUK agent with no LM client (AgentPlayer, not a FakePlayer)",
                isAgent && noClient && !(agent instanceof net.minecraftforge.common.util.FakePlayer),
                "isDukAgent=" + isAgent + " hasNativeClient=" + !noClient + " class=" + agent.getClass().getSimpleName());
        line("AGENT the agent is online and LM's onLogin ran past the gate (was turned away before 4.8.7)",
                online && pastGate, "online=" + online + " pastGate=" + pastGate);
        String lg = log().substring(Math.min(logStart, log().length()));
        int exempt = count(lg, "LM client required: exempting DUK agent " + name + " (no LM client)");
        boolean turned = lg.contains("turning away " + name);
        line("AGENT the log has the exemption line once and no turn-away for the agent", exempt == 1 && !turned,
                "exempting=" + exempt + " turningAway=" + turned);
        boolean queued = ChangelogNotice.pending(agent.m_20148_());
        String seen = ChangelogNotice.seen(agent.m_20148_());
        line("AGENT no changelog join notice is queued or written for the agent (keyed on the LM client)",
                !queued && seen.isEmpty(), "pending=" + queued + " seen='" + seen + "'");
    }

    private static void checkStay(MinecraftServer server, int hold) {
        if (agent == null) {
            return;
        }
        boolean online = server.m_6846_().m_11259_(agent.m_20148_()) == agent && !agent.m_213877_();
        String lg = log().substring(Math.min(logStart, log().length()));
        boolean left = lg.contains(agent.m_7755_().getString() + " lost connection");
        line("STAY the agent is still online " + (hold / 20) + " s after login", online && !left,
                "online=" + online + " lostConnection=" + left);
    }

    private static void despawn() {
        if (agent == null) {
            return;
        }
        try {
            Class<?> agents = Class.forName("com.dmzlegacy.ultimatekey.agent.Agents");
            Class<?> ap = Class.forName("com.dmzlegacy.ultimatekey.agent.AgentPlayer");
            Method d = agents.getDeclaredMethod("despawn", ap, boolean.class);
            d.setAccessible(true);
            d.invoke(null, agent, false);
            note.accept("V487 DUK SETUP despawned the agent through DUK's Agents.despawn (PlayerList.remove)");
        } catch (Throwable t) {
            Throwable c = t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null ? t.getCause() : t;
            line("SETUP DUK's Agents.despawn", false, c.toString());
        }
    }

    private static void checkLogout() {
        if (agent == null) {
            return;
        }
        MinecraftServer server = agent.m_20194_();
        String name = agent.m_7755_().getString();
        boolean gone = server.m_6846_().m_11259_(agent.m_20148_()) == null;
        String lg = log().substring(Math.min(logStart, log().length()));
        boolean save = lg.contains("could not save " + name + "'s character slot");
        boolean read = lg.contains("could not read " + name + "'s character slots");
        line("LOGOUT the agent's logout leaves no character slot save warning (slot capture skips agents)",
                gone && !save && !read, "loggedOut=" + gone + " couldNotSave=" + save + " couldNotRead=" + read);
        note.accept("V487 DUK CLEANUP done");
    }

    private static int count(String s, String what) {
        int n = 0;
        for (int i = s.indexOf(what); i >= 0; i = s.indexOf(what, i + what.length())) {
            n++;
        }
        return n;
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
