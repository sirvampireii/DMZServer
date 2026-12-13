package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.command.MohistCommandBridge;
import com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy;
import com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.CoinKind;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.util.FakePlayerFactory;

/**
 * LM 4.8.15 probe (test only), fixes 1 and 2.
 *
 * <p>COIN: coins granted into an empty, a nearly full (60 coins and 35 stacks of dirt) and a full inventory. What the
 * inventory gained plus what was dropped at the player's feet must equal the grant exactly, and only the part that
 * did not fit is dropped. Copper (one 64 chunk) and Netherite (64 + 64 + 2 chunks).
 *
 * <p>PERMS: the bridged source for a plain player carries level 0 and passes no staff, admin or revive-others check in
 * survival or creative; an opped player does (admin only in creative); the real console does; a command-block style
 * source (no entity, level 2), a command run as a non-player entity, and a sender the bridge cannot resolve do not.
 * A plain player can still use ordinary /lm commands. Lines: {@code V4815 COINPERMS <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V4815CoinPerms {
    private V4815CoinPerms() {}

    private static Consumer<String> note;
    private static ServerPlayer player;

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        try {
            coins();
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 coins", t);
            line("COIN", "ran to the end", false, t.toString());
        }
        try {
            perms();
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 perms", t);
            line("PERMS", "ran to the end", false, t.toString());
        }
    }

    // ------------------------------------------------------------------ coins

    private record Grant(long invGain, long dropped) {
        long total() {
            return invGain + dropped;
        }

        @Override
        public String toString() {
            return "inventory +" + invGain + ", dropped " + dropped;
        }
    }

    private static void coins() {
        if (!AncientCoinEconomy.realCoinsAvailable()) {
            line("COIN", "Lightman's Currency is loaded on the rig", false, "real coins unavailable");
            return;
        }
        ServerPlayer f = fake("V4815Coins");
        f.m_7678_(player.m_20185_(), player.m_20186_(), player.m_20189_(), 0f, 0f);
        f.m_143403_(GameType.SURVIVAL);
        Inventory inv = f.m_150109_();
        try {
            for (CoinKind kind : List.of(CoinKind.COPPER, CoinKind.NETHERITE)) {
                long n = kind == CoinKind.COPPER ? 64 : 130;

                inv.m_6211_();
                Grant empty = grant(f, kind, n);
                line("COIN", kind + ": empty inventory takes all " + n + ", nothing dropped",
                        empty.invGain == n && empty.dropped == 0, empty.toString());

                inv.m_6211_();
                AncientCoinEconomy.grantExact(f, kind, 60);
                clearDrops(f);
                fillDirt(inv);
                long had = AncientCoinEconomy.countOf(f, kind);
                Grant partial = grant(f, kind, n);
                line("COIN", kind + ": room for part of a chunk (60 held, rest full) - inventory + dropped = " + n
                                + " exactly, only the remainder dropped",
                        had == 60 && partial.total() == n && partial.invGain > 0 && partial.dropped > 0
                                && partial.dropped < n,
                        partial + ", held before " + had);

                inv.m_6211_();
                fillAll(inv);
                Grant full = grant(f, kind, n);
                line("COIN", kind + ": full inventory drops the whole " + n,
                        full.invGain == 0 && full.dropped == n, full.toString());
            }
        } finally {
            inv.m_6211_();
            clearDrops(f);
        }
    }

    private static Grant grant(ServerPlayer f, CoinKind kind, long n) {
        Set<UUID> before = new HashSet<>();
        for (ItemEntity e : drops(f)) {
            before.add(e.m_20148_());
        }
        long invBefore = AncientCoinEconomy.countOf(f, kind);
        AncientCoinEconomy.grantExact(f, kind, n);
        long invGain = AncientCoinEconomy.countOf(f, kind) - invBefore;
        long dropped = 0;
        for (ItemEntity e : drops(f)) {
            if (!before.contains(e.m_20148_())) {
                dropped += e.m_32055_().m_41613_();
                e.m_146870_();
            }
        }
        return new Grant(invGain, dropped);
    }

    private static List<ItemEntity> drops(ServerPlayer f) {
        return f.m_284548_().m_45976_(ItemEntity.class, f.m_20191_().m_82400_(6.0));
    }

    private static void clearDrops(ServerPlayer f) {
        for (ItemEntity e : drops(f)) {
            e.m_146870_();
        }
    }

    /** Every main slot but the first (which holds the 60 coins) gets a full stack of dirt. */
    private static void fillDirt(Inventory inv) {
        for (int i = 0; i < inv.f_35974_.size(); i++) {
            if (inv.f_35974_.get(i).m_41619_()) {
                inv.f_35974_.set(i, new ItemStack(Items.f_42329_, 64));
            }
        }
    }

    private static void fillAll(Inventory inv) {
        for (int i = 0; i < inv.f_35974_.size(); i++) {
            inv.f_35974_.set(i, new ItemStack(Items.f_42329_, 64));
        }
    }

    // ------------------------------------------------------------------ perms

    private static void perms() {
        MinecraftServer server = player.m_20194_();
        CommandDispatcher<CommandSourceStack> d = server.m_129892_().m_82094_();
        ServerPlayer plain = fake("V4815Plain");
        ServerPlayer staff = fake("V4815Staff");
        plain.m_7678_(player.m_20185_(), player.m_20186_(), player.m_20189_(), 0f, 0f);
        staff.m_7678_(player.m_20185_(), player.m_20186_(), player.m_20189_(), 0f, 0f);
        GameProfile staffProfile = staff.m_36316_();
        server.m_6846_().m_5749_(staffProfile);
        try {
            // Plain player through the bridge.
            plain.m_143403_(GameType.SURVIVAL);
            CommandSourceStack ps = MohistCommandBridge.forPlayer(plain);
            line("PERMS", "a plain player's bridged source carries level 0 (not the console's 4)",
                    ps != null && !ps.m_6761_(1) && MohistCommandBridge.playerPermissionLevel(plain) == 0,
                    ps == null ? "null source" : "level4=" + ps.m_6761_(4));
            line("PERMS", "plain player (survival): not staff, no admin, no revive others or revive all",
                    !StaffAccess.isStaffSource(ps) && !StaffAccess.isAdminSource(ps)
                            && !StaffAccess.hasReviveOthersSource(ps),
                    "");
            line("PERMS", "plain player (survival): /lm admin does not parse",
                    !parses(d, ps, "lm admin help"), "");
            plain.m_143403_(GameType.CREATIVE);
            CommandSourceStack pc = MohistCommandBridge.forPlayer(plain);
            line("PERMS", "plain player in creative: still no staff, admin or revive others; /lm admin does not parse",
                    !StaffAccess.isStaffSource(pc) && !StaffAccess.isAdminSource(pc)
                            && !StaffAccess.hasReviveOthersSource(pc) && !parses(d, pc, "lm admin help"),
                    "");
            plain.m_143403_(GameType.SURVIVAL);
            line("PERMS", "plain player keeps ordinary /lm commands (/lm revive, /lm prestige parse)",
                    parses(d, ps, "lm revive") && parses(d, ps, "lm prestige"), "");

            // Opped player through the bridge.
            staff.m_143403_(GameType.SURVIVAL);
            CommandSourceStack ss = MohistCommandBridge.forPlayer(staff);
            line("PERMS", "an opped player's bridged source carries their op level",
                    ss != null && ss.m_6761_(2) && MohistCommandBridge.playerPermissionLevel(staff) >= 2,
                    "level " + MohistCommandBridge.playerPermissionLevel(staff));
            line("PERMS", "staff in survival: staff and revive others yes, admin no",
                    StaffAccess.isStaffSource(ss) && StaffAccess.hasReviveOthersSource(ss)
                            && !StaffAccess.isAdminSource(ss),
                    "");
            staff.m_143403_(GameType.CREATIVE);
            CommandSourceStack sc = MohistCommandBridge.forPlayer(staff);
            line("PERMS", "staff in creative: /lm admin allowed",
                    StaffAccess.isAdminSource(sc) && parses(d, sc, "lm admin help"), "");

            // Console, command block, run-as-entity, unresolvable sender.
            CommandSourceStack console = server.m_129893_();
            line("PERMS", "real console: staff, admin and revive others",
                    StaffAccess.isStaffSource(console) && StaffAccess.isAdminSource(console)
                            && StaffAccess.hasReviveOthersSource(console) && parses(d, console, "lm admin help"),
                    "");
            CommandSourceStack block = server.m_129893_().m_81325_(2);
            line("PERMS", "command block / function source (no entity, level 2): no staff, admin or revive others",
                    !StaffAccess.isStaffSource(block) && !StaffAccess.isAdminSource(block)
                            && !StaffAccess.hasReviveOthersSource(block) && !parses(d, block, "lm admin help"),
                    "");
            ArmorStand stand = new ArmorStand(EntityType.f_20529_, player.m_284548_());
            CommandSourceStack asEntity = server.m_129893_().m_81329_(stand);
            line("PERMS", "a command run as a non-player entity (even at level 4): no staff or admin",
                    !StaffAccess.isStaffSource(asEntity) && !StaffAccess.isAdminSource(asEntity), "");
            line("PERMS", "a sender the bridge cannot resolve runs nothing (no console fallback)",
                    MohistCommandBridge.commandSource(server, new Object()) == null, "");
        } finally {
            server.m_6846_().m_5750_(staffProfile);
            plain.m_143403_(GameType.SURVIVAL);
            staff.m_143403_(GameType.SURVIVAL);
        }
    }

    private static boolean parses(CommandDispatcher<CommandSourceStack> d, CommandSourceStack src, String line) {
        if (src == null) {
            return false;
        }
        var parse = d.parse(line, src);
        return !parse.getReader().canRead() && parse.getExceptions().isEmpty()
                && parse.getContext().getCommand() != null;
    }

    private static ServerPlayer fake(String name) {
        return FakePlayerFactory.get(player.m_284548_(), new GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe:" + name).getBytes(StandardCharsets.UTF_8)), name));
    }

    private static void line(String area, String what, boolean ok, String detail) {
        note.accept("V4815 COINPERMS " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
