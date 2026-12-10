package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.PlayerCombatProfile;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.evolution.EnemyEvolution;
import com.dbzlegacy.adaptivedifficulty.scaling.MobScaling;
import com.dbzlegacy.adaptivedifficulty.telemetry.BalanceTelemetry;
import com.dbzlegacy.adaptivedifficulty.tier.DifficultyTier;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * LM 4.8.12 probe (test only): the duel kit-fighter reaches endermen and skeletons, and the telemetry hit line says
 * which kit the mob had.
 *
 * <p>Real mobs are spawned beside the probe player and ticked through {@link EnemyEvolution#tick(Mob, long, boolean)}
 * synchronously (no server tick runs between the calls), with the mob's age stepped by hand, so every beat is exact.
 * The action a beat took is read back from its cooldown key ({@code dmz_ad_duel_cd_<action>}).
 *
 * <p>Areas: {@code ROUTE} (Mythic+ duel, sub-Mythic the 4.8.11 kit, the flag follows the tier), {@code BEAT} (one action
 * per beat, cycled per band, flare and the ki gap), {@code SOLO} (duel mobs never pack), {@code TEL} (the hit line).
 * Lines: {@code V4812 DUEL <AREA> <what>: PASS|FAIL | detail}. Every mob it spawns is removed at the end.
 */
public final class V4812Duel {
    private V4812Duel() {}

    private static final long A = 1000L; // first beat age: past every 4.8.11 cooldown and the ki-shot gap
    private static final int UNLOCK = 7; // T7 band: God to Zenith, so Eternal and Mythic both resolve as themselves

    public static void run(ServerPlayer player, Consumer<String> note) {
        ServerLevel level = player.m_284548_();
        List<Mob> spawned = new ArrayList<>();
        float hp = player.m_21223_();
        try {
            DifficultyConfig cfg = DifficultyConfig.get();
            line(note, "SETUP", "enemy evolution on, kit-fighter tier", cfg.enableEnemyEvolution,
                    "enableEnemyEvolution=" + cfg.enableEnemyEvolution + " kitFighter=" + EnemyEvolution.duelTier());
            long mythic = DifficultyTier.MYTHIC.threshold();
            long eternal = DifficultyTier.ETERNAL.threshold();

            // ---- ROUTE + BEAT: Mythic enderman, close band (combo, slam, blink)
            Mob ender = spawn(level, player, "enderman", 2.0, mythic, spawned);
            Mob enderMid = spawn(level, player, "enderman", 7.0, mythic, spawned);
            Mob enderFar = spawn(level, player, "enderman", 18.0, mythic, spawned);
            Mob enderLow = spawn(level, player, "enderman", 7.0, eternal, spawned);
            Mob skel = spawn(level, player, "skeleton", 3.0, mythic, spawned);
            Mob skelMid = spawn(level, player, "skeleton", 10.0, mythic, spawned);
            Mob skelFar = spawn(level, player, "skeleton", 20.0, mythic, spawned);
            Mob skelLow = spawn(level, player, "skeleton", 3.0, eternal, spawned);
            Mob skelIdle = spawn(level, player, "skeleton", 12.0, mythic, spawned);
            Mob blaze = spawn(level, player, "blaze", 8.0, mythic, spawned);
            Mob plain = spawn(level, player, "zombie", 6.0, 0L, spawned);

            String e1 = beat(ender, player, A, mythic);
            CompoundTag et = tag(ender);
            line(note, "ROUTE", "a Mythic enderman fights as a duel kit-fighter (flag set, tier Mythic)",
                    et.m_128471_(EnemyEvolution.TAG_DUEL) && "Mythic".equals(et.m_128461_("dmz_ad_ability_tier")),
                    "duel=" + et.m_128471_(EnemyEvolution.TAG_DUEL) + " tier=" + et.m_128461_("dmz_ad_ability_tier"));
            String again = beat(ender, player, A + 5, mythic);
            String e2 = beat(ender, player, A + 18, mythic);
            String e3 = beat(ender, player, A + 36, mythic);
            line(note, "BEAT", "enderman close band: combo, slam, blink (a teleport), one action per 18-tick beat",
                    "combo".equals(e1) && again.isEmpty() && "slam".equals(e2) && "blink".equals(e3),
                    "beats " + e1 + ", (5 ticks later) '" + again + "', " + e2 + ", " + e3);

            // Mid band: blast, flare, blink in turn (flare is a beat, never two beats running).
            List<String> mid = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                place(enderMid, player, 7.0);
                mid.add(beat(enderMid, player, A + 18L * i, mythic));
            }
            boolean flareSeen = mid.contains("flare");
            boolean flareBackToBack = false;
            for (int i = 1; i < mid.size(); i++) {
                flareBackToBack |= "flare".equals(mid.get(i)) && "flare".equals(mid.get(i - 1));
            }
            line(note, "BEAT", "enderman mid band: ki blast, Solar Flare and blink cycle; flare is a beat, never every beat",
                    flareSeen && !flareBackToBack && mid.stream().allMatch(a -> List.of("blast", "flare", "blink").contains(a)),
                    String.join(", ", mid));
            List<String> far = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                place(enderFar, player, 18.0);
                far.add(beat(enderFar, player, A + 18L * i, mythic));
            }
            line(note, "BEAT", "enderman far band: ki laser and ki wave; flare is out of reach at 18 blocks",
                    !far.contains("flare") && far.stream().allMatch(a -> a.isEmpty() || List.of("laser", "wave").contains(a))
                            && far.stream().anyMatch(a -> !a.isEmpty()),
                    String.join(", ", far));

            // Sub-Mythic enderman: the 4.8.11 kit (flare up close), no duel keys.
            beat(enderLow, player, A, eternal);
            CompoundTag lt = tag(enderLow);
            line(note, "ROUTE", "an Eternal enderman keeps its 4.8.11 kit (Solar Flare at 7 blocks, no duel flag or duel keys)",
                    !lt.m_128471_(EnemyEvolution.TAG_DUEL) && lt.m_128454_("dmz_ad_flare") == A && duelKeys(lt).isEmpty(),
                    "duel=" + lt.m_128471_(EnemyEvolution.TAG_DUEL) + " flare=" + lt.m_128454_("dmz_ad_flare")
                            + " duelKeys=" + duelKeys(lt));

            // The flag follows the tier: the Mythic enderman ticked at Eternal difficulty drops it.
            beat(ender, player, A + 200, eternal);
            line(note, "ROUTE", "the duel flag clears when the mob's tier falls below the kit-fighter tier",
                    !tag(ender).m_128471_(EnemyEvolution.TAG_DUEL), "after an Eternal tick");
            beat(ender, player, A + 400, mythic);

            // ---- Skeletons: close band (stepblast, reposition) with the shared ki-shot gap.
            List<String> close = new ArrayList<>();
            List<Long> shots = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                place(skel, player, 3.0);
                long before = tag(skel).m_128454_("dmz_ad_ki_shot");
                close.add(beat(skel, player, A + 18L * i, mythic));
                long after = tag(skel).m_128454_("dmz_ad_ki_shot");
                if (after != before) {
                    shots.add(after);
                }
            }
            CompoundTag st = tag(skel);
            line(note, "ROUTE", "a Mythic skeleton fights as a duel kit-fighter",
                    st.m_128471_(EnemyEvolution.TAG_DUEL), "duel=" + st.m_128471_(EnemyEvolution.TAG_DUEL));
            boolean gapOk = true;
            for (int i = 1; i < shots.size(); i++) {
                gapOk &= shots.get(i) - shots.get(i - 1) >= 32L;
            }
            line(note, "BEAT", "skeleton close band: step back + ki blast, then reposition while the ki gap (32 at Mythic) runs",
                    "stepblast".equals(close.get(0)) && "reposition".equals(close.get(1)) && gapOk
                            && close.stream().allMatch(a -> List.of("stepblast", "reposition").contains(a)),
                    String.join(", ", close) + " | ki shots at " + shots);
            List<String> smid = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                place(skelMid, player, 10.0);
                smid.add(beat(skelMid, player, A + 18L * i, mythic));
            }
            line(note, "BEAT", "skeleton mid band: ki laser or barrage, reposition between shots",
                    List.of("laser", "barrage").contains(smid.get(0)) && "reposition".equals(smid.get(1)),
                    String.join(", ", smid));
            place(skelFar, player, 20.0);
            String fin = beat(skelFar, player, A, mythic);
            line(note, "BEAT", "skeleton far band opens with the charged-beam finisher", "charged".equals(fin), fin);

            // Arrows: a duel skeleton's arrow is eaten with no extra ki shot; the ki gap still eats it when not ready.
            CompoundTag ft = tag(skelFar);
            skelFar.f_19797_ = (int) (A + 500);
            long shotBefore = ft.m_128454_("dmz_ad_ki_shot");
            boolean eaten = EnemyEvolution.tryReplaceProjectile(skelFar, player);
            boolean noExtra = ft.m_128454_("dmz_ad_ki_shot") == shotBefore;
            skelFar.f_19797_ = (int) (shotBefore + 5);
            boolean eatenInGap = EnemyEvolution.tryReplaceProjectile(skelFar, player);
            line(note, "BEAT", "a duel skeleton's arrow is eaten with no extra ki shot (and inside the ki gap too)",
                    eaten && noExtra && eatenInGap, "eaten=" + eaten + " noExtraShot=" + noExtra + " inGap=" + eatenInGap);

            beat(skelLow, player, A, eternal);
            CompoundTag slt = tag(skelLow);
            line(note, "ROUTE", "an Eternal skeleton keeps its 4.8.11 kit (no duel flag or duel keys)",
                    !slt.m_128471_(EnemyEvolution.TAG_DUEL) && duelKeys(slt).isEmpty(),
                    "duel=" + slt.m_128471_(EnemyEvolution.TAG_DUEL) + " duelKeys=" + duelKeys(slt));

            // ---- SOLO: duel mobs never call or answer a pack (isDuelMob gates the call, the answer and frenzy).
            line(note, "SOLO", "duel mobs are solo: Mythic enderman and skeleton, and an idle Mythic skeleton not yet ticked",
                    EnemyEvolution.isDuelMob(ender) && EnemyEvolution.isDuelMob(skel) && EnemyEvolution.isDuelMob(skelIdle),
                    "ender=" + EnemyEvolution.isDuelMob(ender) + " skel=" + EnemyEvolution.isDuelMob(skel)
                            + " idle=" + EnemyEvolution.isDuelMob(skelIdle));
            line(note, "SOLO", "not duel mobs: an Eternal enderman and skeleton, a Mythic blaze (no duel kit), a plain zombie",
                    !EnemyEvolution.isDuelMob(enderLow) && !EnemyEvolution.isDuelMob(skelLow)
                            && !EnemyEvolution.isDuelMob(blaze) && !EnemyEvolution.isDuelMob(plain),
                    "enderLow=" + EnemyEvolution.isDuelMob(enderLow) + " skelLow=" + EnemyEvolution.isDuelMob(skelLow)
                            + " blaze=" + EnemyEvolution.isDuelMob(blaze) + " zombie=" + EnemyEvolution.isDuelMob(plain));

            // ---- TEL: the hit line carries abilityTier, duel, evolved after the 4.8.11 fields.
            PlayerCombatProfile profile = PlayerCombatProfile.of(player);
            JsonObject hd = hit(player, ender, profile);
            JsonObject hl = hit(player, enderLow, profile);
            JsonObject hp0 = hit(player, plain, profile);
            line(note, "TEL", "a Mythic duel mob's hit line: abilityTier MYTHIC, duel true, evolved true",
                    hd != null && "MYTHIC".equals(str(hd, "abilityTier")) && bool(hd, "duel") && bool(hd, "evolved"),
                    String.valueOf(hd == null ? "unparsable" : sub(hd)));
            line(note, "TEL", "a sub-Mythic mob's hit line: its band tier (ETERNAL), duel false",
                    hl != null && "ETERNAL".equals(str(hl, "abilityTier")) && !bool(hl, "duel") && bool(hl, "evolved"),
                    String.valueOf(hl == null ? "unparsable" : sub(hl)));
            line(note, "TEL", "an unpainted mob's hit line: abilityTier NONE, duel false, evolved false",
                    hp0 != null && "NONE".equals(str(hp0, "abilityTier")) && !bool(hp0, "duel") && !bool(hp0, "evolved"),
                    String.valueOf(hp0 == null ? "unparsable" : sub(hp0)));
            List<String> keys = hd == null ? List.of() : new ArrayList<>(hd.keySet());
            List<String> want = List.of("ts", "player", "uuid", "race", "class", "android", "tier", "dmzLevel",
                    "paintEase", "formBoost", "formBand", "kp", "inf", "pu", "liveHp", "flatMit", "paintedAtk",
                    "cancelThr", "cancelRatio", "wouldCancel", "preDmg", "cancelled", "postDmg", "landing",
                    "hitFracPre", "hitFracPost", "mob", "unlock", "adPainted", "abilityTier", "duel", "evolved");
            line(note, "TEL", "the line is valid JSON with the 4.8.11 fields first, in order, then the three new ones",
                    keys.equals(want), "keys=" + keys);
        } catch (Throwable t) {
            line(note, "RUN", "probe ran to the end", false, t.toString());
        } finally {
            spawned.forEach(net.minecraft.world.entity.Entity::m_146870_);
            player.m_21153_(Math.max(hp, 1.0f));
        }
    }

    /** Ticks the kit at this age; returns the duel action that fired ("" when none). */
    private static String beat(Mob mob, ServerPlayer player, long age, long difficulty) {
        mob.f_19797_ = (int) age;
        mob.m_6710_(player);
        CompoundTag before = tag(mob).m_6426_();
        EnemyEvolution.tick(mob, difficulty, false);
        CompoundTag after = tag(mob);
        for (String k : after.m_128431_()) {
            if (k.startsWith("dmz_ad_duel_cd_") && after.m_128454_(k) == age && before.m_128454_(k) != age) {
                return k.substring("dmz_ad_duel_cd_".length());
            }
        }
        return "";
    }

    private static Mob spawn(ServerLevel level, ServerPlayer player, String id, double dx, long difficulty, List<Mob> out) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("minecraft", id));
        Mob mob = (Mob) type.m_20615_(level);
        out.add(mob);
        mob.m_21557_(true); // no AI: only the probe moves it
        mob.m_6034_(player.m_20185_() + dx, player.m_20186_(), player.m_20189_());
        level.m_7967_(mob);
        CompoundTag t = tag(mob);
        if (difficulty > 0L) {
            t.m_128356_(MobScaling.TAG_DIFFICULTY, difficulty);
            t.m_128405_("dmz_ad_unlock_tier", UNLOCK);
            t.m_128379_(MobScaling.TAG_SCALED, true);
        }
        return mob;
    }

    private static void place(Mob mob, ServerPlayer player, double dx) {
        mob.m_6034_(player.m_20185_() + dx, player.m_20186_(), player.m_20189_());
    }

    private static CompoundTag tag(Mob mob) {
        return PersistentDataAccess.get(mob);
    }

    private static List<String> duelKeys(CompoundTag t) {
        List<String> out = new ArrayList<>();
        for (String k : t.m_128431_()) {
            if (k.startsWith("dmz_ad_duel")) {
                out.add(k);
            }
        }
        return out;
    }

    private static JsonObject hit(ServerPlayer player, Mob mob, PlayerCombatProfile profile) {
        try {
            String line = BalanceTelemetry.hitLine(player, mob, profile, 10.0f, false, 10.0f);
            if (!line.endsWith("\n") || line.indexOf('\n') != line.length() - 1) {
                return null;
            }
            return JsonParser.parseString(line.trim()).getAsJsonObject();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String sub(JsonObject o) {
        return "abilityTier=" + str(o, "abilityTier") + " duel=" + bool(o, "duel") + " evolved=" + bool(o, "evolved")
                + " mob=" + str(o, "mob");
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isBoolean()
                && o.get(k).getAsBoolean();
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V4812 DUEL " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
