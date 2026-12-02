package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.progression.shop.StarterKitSlots;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * LM 4.8.9 part C probe (test only): the starter kit fires once per account across DMZ Ultra character slots.
 *
 * <p>Needs CustomStartingGear and Capsule on the rig (both sides; their live configs through RIG_SERVER_CONFIG) and DMZ
 * Ultra's slots; DUK on the server for the agent part. A login is re-posted as a real {@code PlayerLoggedInEvent} on the
 * Forge bus, so Ultra (HIGHEST), LM (LOW) and CSG and Capsule (LOWEST) all run in their real order. Ultra's slot API is
 * called by reflection (it is not on the probe's classpath).
 *
 * <p>Lines: {@code V489 STARTER <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V489Starter {
    private V489Starter() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;
    private static ServerPlayer player;
    private static Consumer<String> note;
    private static int active;
    private static int sibling;
    private static ServerPlayer agent;

    static final String WALLET = "lightmanscurrency:wallet_leather";
    static final String JUNK = "minecraft:dirt";
    static final int JUNK_N = 13;

    private static void later(int ticks, Runnable r) {
        int last = STEPS.isEmpty() ? now : STEPS.peekLast().at();
        STEPS.add(new Step(last + ticks, r));
    }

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
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v489 starter step", t);
            }
        }
        return true;
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V489 STARTER " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    // ------------------------------------------------------------------ helpers

    private static Class<?> c(String n) throws ClassNotFoundException {
        return Class.forName(n);
    }

    private static Object call(String cls, String m, Class<?>[] types, Object... args) throws Exception {
        Method mm = c(cls).getDeclaredMethod(m, types);
        mm.setAccessible(true);
        return mm.invoke(null, args);
    }

    private static int activeSlot(ServerPlayer p) throws Exception {
        return (Integer) call("com.dmzultra.slots.SlotService", "activeSlot", new Class<?>[] {ServerPlayer.class}, p);
    }

    private static Object index(ServerPlayer p) throws Exception {
        return call("com.dmzultra.slots.SlotStore", "readIndex", new Class<?>[] {MinecraftServer.class, UUID.class},
                p.m_20194_(), p.m_20148_());
    }

    @SuppressWarnings("unchecked")
    private static List<Object> slots(Object index) throws Exception {
        return (List<Object>) index.getClass().getField("slots").get(index);
    }

    private static int slotOf(Object entry) throws Exception {
        return entry.getClass().getField("slot").getInt(entry);
    }

    private static CompoundTag readRecord(ServerPlayer p, int slot) throws Exception {
        return (CompoundTag) call("com.dmzultra.slots.SlotStore", "readRecord",
                new Class<?>[] {MinecraftServer.class, UUID.class, int.class}, p.m_20194_(), p.m_20148_(), slot);
    }

    /** A sibling slot {@code slot} built from the player's live state (Ultra's own record), with or without the flags. */
    private static void writeSibling(ServerPlayer p, int slot, boolean flags) throws Exception {
        Object index = index(p);
        if (index == null) {
            throw new IllegalStateException("no slot index for " + p.m_7755_().getString());
        }
        long gen = index.getClass().getField("gen").getLong(index);
        CompoundTag rec = (CompoundTag) call("com.dmzultra.slots.SlotService", "record",
                new Class<?>[] {ServerPlayer.class, int.class, long.class, boolean.class}, p, slot, gen, false);
        CompoundTag pp = rec.m_128469_("parts").m_128469_("forge_data").m_128469_(StarterKitSlots.PERSISTED);
        for (String f : StarterKitSlots.FLAGS) {
            if (flags) {
                pp.m_128379_(f, true);
            } else {
                pp.m_128473_(f);
            }
        }
        rec.m_128469_("parts").m_128469_("forge_data").m_128365_(StarterKitSlots.PERSISTED, pp);
        call("com.dmzultra.slots.SlotStore", "writeRecord",
                new Class<?>[] {MinecraftServer.class, UUID.class, int.class, CompoundTag.class},
                p.m_20194_(), p.m_20148_(), slot, rec);
        List<Object> list = slots(index);
        boolean has = false;
        for (Object e : list) {
            has |= slotOf(e) == slot;
        }
        if (!has) {
            Object e = c("com.dmzultra.slots.SlotIndex$Entry").getConstructor().newInstance();
            e.getClass().getField("slot").setInt(e, slot);
            e.getClass().getField("name").set(e, "V489 sibling");
            e.getClass().getField("created").setLong(e, System.currentTimeMillis());
            e.getClass().getField("lastPlayed").setLong(e, System.currentTimeMillis());
            list.add(e);
        }
        writeIndex(p, index);
    }

    private static void dropSibling(ServerPlayer p, int slot) throws Exception {
        Object index = index(p);
        slots(index).removeIf(e -> {
            try {
                return slotOf(e) == slot;
            } catch (Exception x) {
                return false;
            }
        });
        writeIndex(p, index);
    }

    private static void writeIndex(ServerPlayer p, Object index) throws Exception {
        call("com.dmzultra.slots.SlotStore", "writeIndex",
                new Class<?>[] {MinecraftServer.class, c("com.dmzultra.slots.SlotIndex")}, p.m_20194_(), index);
        // Ultra caches the index; drop the cache so the next read sees the file.
        Field f = c("com.dmzultra.slots.SlotService").getDeclaredField("INDEXES");
        f.setAccessible(true);
        ((java.util.Map<?, ?>) f.get(null)).remove(p.m_20148_());
    }

    private static CompoundTag livePersisted(ServerPlayer p) {
        CompoundTag d = PersistentDataAccess.get(p);
        return d.m_128469_(StarterKitSlots.PERSISTED);
    }

    private static boolean flag(CompoundTag pp, String f) {
        return pp != null && pp.m_128471_(f);
    }

    private static String flags(CompoundTag pp) {
        return "csg=" + flag(pp, StarterKitSlots.CSG) + " capsule=" + flag(pp, StarterKitSlots.CAPSULE);
    }

    private static void stripLive(ServerPlayer p) {
        CompoundTag d = PersistentDataAccess.get(p);
        if (!PersistentDataAccess.isWritable(d) || !d.m_128425_(StarterKitSlots.PERSISTED, 10)) {
            return;
        }
        CompoundTag pp = d.m_128469_(StarterKitSlots.PERSISTED);
        for (String f : StarterKitSlots.FLAGS) {
            pp.m_128473_(f);
        }
        d.m_128365_(StarterKitSlots.PERSISTED, pp);
    }

    private static int count(ServerPlayer p, String idOrNamespace) {
        Inventory inv = p.m_150109_();
        int n = 0;
        for (int i = 0; i < inv.m_6643_(); i++) {
            ItemStack s = inv.m_8020_(i);
            if (s.m_41619_()) {
                continue;
            }
            ResourceLocation k = ForgeRegistries.ITEMS.getKey(s.m_41720_());
            if (k == null) {
                continue;
            }
            String id = k.toString();
            if (idOrNamespace.contains(":") ? id.equals(idOrNamespace) : k.m_135827_().equals(idOrNamespace)) {
                n += s.m_41613_();
            }
        }
        return n;
    }

    private static String kit(ServerPlayer p) {
        return "wallets=" + count(p, WALLET) + " capsules=" + count(p, "capsule") + " junk=" + count(p, JUNK);
    }

    private static void giveJunk(ServerPlayer p) {
        Item dirt = ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", "dirt"));
        p.m_150109_().m_36054_(new ItemStack(dirt, JUNK_N));
    }

    private static void login(ServerPlayer p) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p));
    }

    // ------------------------------------------------------------------ run

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        List<String> st = StarterKitSlots.selfTest();
        line("SELFTEST flagged sibling stamps both flags and no kit fires; no flagged slot leaves the kit path alone",
                st.isEmpty(), st.isEmpty() ? "clean" : st.toString());
        boolean csg = net.minecraftforge.fml.ModList.get().isLoaded("customstartinggear");
        boolean capsule = net.minecraftforge.fml.ModList.get().isLoaded("capsule");
        boolean ultra = false;
        try {
            c("com.dmzultra.slots.SlotStore");
            ultra = true;
        } catch (Throwable ignored) {
        }
        if (!csg || !capsule || !ultra) {
            note.accept("V489 STARTER skipped: needs CSG, Capsule and DMZ Ultra slots on the rig (csg=" + csg + " capsule="
                    + capsule + " ultra=" + ultra + ")");
            return;
        }
        later(5, V489Starter::firstLogin);
        later(10, V489Starter::flaglessSlot);
        later(10, V489Starter::healed);
        later(10, V489Starter::newAccount);
        later(10, V489Starter::agentStart);
    }

    /** The rig client's first real login on a new world is a brand-new account: kit once, both flags. */
    private static void firstLogin() {
        CompoundTag pp = livePersisted(player);
        line("NEW a brand-new account's first real login got the wallet and the capsule once (no stamp, nothing to"
                + " copy from)", count(player, WALLET) == 1 && count(player, "capsule") == 1
                        && flag(pp, StarterKitSlots.CSG) && flag(pp, StarterKitSlots.CAPSULE),
                kit(player) + " " + flags(pp));
    }

    /** Slot A flagged (a sibling), the active slot flag-less with junk: a login stamps the flags, nothing is wiped. */
    private static void flaglessSlot() {
        try {
            active = activeSlot(player);
            sibling = active + 1;
            writeSibling(player, sibling, true);
            CompoundTag sib = readRecord(player, sibling).m_128469_("parts").m_128469_("forge_data")
                    .m_128469_(StarterKitSlots.PERSISTED);
            stripLive(player);
            giveJunk(player);
            int w0 = count(player, WALLET);
            int c0 = count(player, "capsule");
            String before = kit(player) + " live " + flags(livePersisted(player)) + " sibling slot " + sibling + " "
                    + flags(sib);
            login(player);
            CompoundTag pp = livePersisted(player);
            line("SLOT a login on a flag-less slot whose sibling has the kit: junk stays, no new wallet or capsule, both"
                    + " flags set live", count(player, JUNK) == JUNK_N && count(player, WALLET) == w0
                            && count(player, "capsule") == c0 && flag(pp, StarterKitSlots.CSG)
                            && flag(pp, StarterKitSlots.CAPSULE),
                    "before: " + before + " | after: " + kit(player) + " " + flags(pp) + " (active slot " + active + ")");
        } catch (Throwable t) {
            line("SLOT setup " + t, false, "");
        }
    }

    /** Logout: LM's capture bakes the stamped flags into the active slot's record; the next login changes nothing. */
    private static void healed() {
        try {
            Object index = call("com.dmzultra.slots.SlotService", "index",
                    new Class<?>[] {MinecraftServer.class, UUID.class}, player.m_20194_(), player.m_20148_());
            Method cap = Class.forName("com.dbzlegacy.adaptivedifficulty.progression.shop.SlotRecordCapture")
                    .getDeclaredMethod("capture", ServerPlayer.class, c("com.dmzultra.slots.SlotIndex"), String.class);
            cap.setAccessible(true);
            cap.invoke(null, player, index, "v489 probe logout");
            CompoundTag own = readRecord(player, active).m_128469_("parts").m_128469_("forge_data")
                    .m_128469_(StarterKitSlots.PERSISTED);
            line("HEAL the logout capture saves both flags into the slot's own record",
                    flag(own, StarterKitSlots.CSG) && flag(own, StarterKitSlots.CAPSULE), "slot " + active + " " + flags(own));
            String before = kit(player);
            login(player);
            line("HEAL the same slot again after the heal: nothing granted, nothing wiped", kit(player).equals(before),
                    before + " -> " + kit(player));
        } catch (Throwable t) {
            line("HEAL " + t, false, "");
        }
    }

    /**
     * No flagged slot anywhere (the sibling gone from the index, live flags stripped): the kit fires exactly once, as
     * before 4.8.9, and a second login does nothing. This is also the wipe the fix prevents: CSG clears the junk.
     */
    private static void newAccount() {
        try {
            dropSibling(player, sibling);
            stripLive(player);
            giveJunk(player);
            String before = kit(player);
            login(player);
            CompoundTag pp = livePersisted(player);
            line("FRESH with no flagged slot anywhere the kit fires once as before (CSG's clear included): one wallet, one"
                    + " capsule, both flags", count(player, WALLET) == 1 && count(player, "capsule") == 1
                            && flag(pp, StarterKitSlots.CSG) && flag(pp, StarterKitSlots.CAPSULE),
                    before + " -> " + kit(player) + " " + flags(pp));
            String after = kit(player);
            login(player);
            line("ONLY a player whose only flagged slot is the one they log in on: no second kit, no stamp",
                    kit(player).equals(after), after + " -> " + kit(player));
        } catch (Throwable t) {
            line("FRESH " + t, false, "");
        }
    }

    /** DUK agent: LM's check skips it, even with a flagged sibling slot and no flags live. */
    private static void agentStart() {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("dmzultimatekey")) {
            note.accept("V489 STARTER AGENT skipped: DUK is not on this rig server");
            return;
        }
        try {
            Class<?> agents = c("com.dmzlegacy.ultimatekey.agent.Agents");
            Method spawn = agents.getDeclaredMethod("spawn", MinecraftServer.class, String.class,
                    net.minecraft.server.level.ServerLevel.class, Vec3.class);
            spawn.setAccessible(true);
            agent = (ServerPlayer) spawn.invoke(null, player.m_20194_(), "V489Agent", player.m_284548_(),
                    player.m_20182_().m_82520_(6, 0, 6));
        } catch (Throwable t) {
            line("AGENT DUK's Agents.spawn made an agent", false, t.toString());
            return;
        }
        later(40, () -> {
            try {
                boolean isAgent = com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.isDukAgent(agent);
                stripLive(agent);
                boolean slots = index(agent) != null;
                if (slots) {
                    writeSibling(agent, activeSlot(agent) + 1, true);
                }
                StarterKitSlots.onLogin(agent);
                CompoundTag pp = livePersisted(agent);
                line("AGENT a DUK agent is neither stamped nor stamps (flagged sibling, no flags live, LM's login check)",
                        isAgent && !flag(pp, StarterKitSlots.CSG) && !flag(pp, StarterKitSlots.CAPSULE),
                        "isDukAgent=" + isAgent + " index=" + slots + " live " + flags(pp));
            } catch (Throwable t) {
                line("AGENT " + t, false, "");
            }
            try {
                Method despawn = c("com.dmzlegacy.ultimatekey.agent.Agents").getDeclaredMethod("despawn",
                        c("com.dmzlegacy.ultimatekey.agent.AgentPlayer"), boolean.class);
                despawn.setAccessible(true);
                despawn.invoke(null, agent, false);
            } catch (Throwable t) {
                note.accept("V489 STARTER AGENT despawn " + t);
            }
        });
    }
}
