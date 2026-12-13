package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.15 amendment probe (test only): a dojo counts at most 3 war wins a day.
 *
 * <p>Wars are finished through the real {@code DojoWar.endWar} on three probe dojos (offline fake fighters, so
 * nobody is healed or moved). Lines: {@code V4815 WARCAP <AREA> <what>: PASS|FAIL | detail}. The probe dojos and war
 * records are removed afterwards and the store is saved again.
 */
public final class V4815WarCap {
    private V4815WarCap() {}

    private static Consumer<String> note;

    private record Snap(int warWins, int warLosses, int points, int clout, int today, int trophies) {
        @Override
        public String toString() {
            return "wins " + warWins + " losses " + warLosses + " points " + points + " clout " + clout + " today "
                    + today + " trophies " + trophies;
        }
    }

    public static void run(ServerPlayer player, Consumer<String> out) {
        note = out;
        MinecraftServer server = player.m_20194_();
        DojoStore store = DojoStore.get();
        List<String> made = new ArrayList<>();
        List<String> wars = new ArrayList<>();
        try {
            DojoStore.Dojo a = dojo(store, made, "ProbeCap A");
            DojoStore.Dojo b = dojo(store, made, "ProbeCap B");
            DojoStore.Dojo c = dojo(store, made, "ProbeCap C");
            long now = System.currentTimeMillis();

            line("UI", "Wars tab Record line at 0", UltraDojoScreens.warRecordValue(a, now).endsWith("wins today 0/3"),
                    UltraDojoScreens.warRecordValue(a, now));

            // Wins 1-3 count; the WAR_WIN points stop at the existing 50/day cap (25 + 25 + 0).
            int[] pointsStep = {DojoCatalog.Earn.WAR_WIN.points, DojoCatalog.Earn.WAR_WIN.points, 0};
            for (int i = 0; i < 3; i++) {
                Snap before = snap(a);
                Snap lb = snap(b);
                Object w = war(server, store, wars, a, b, 3, i == 0 ? 0 : 1);
                Snap after = snap(a);
                Snap la = snap(b);
                int expectPts = Math.min(pointsStep[i], Math.max(0, DojoCatalog.Earn.WAR_WIN.dailyCap - before.points));
                boolean ok = after.warWins == before.warWins + 1 && after.today == i + 1
                        && after.clout == before.clout + DojoCatalog.CLOUT_WAR_WIN
                        && after.points == before.points + expectPts
                        && la.warLosses == lb.warLosses + 1 && la.today == 0;
                line("COUNT", "win " + (i + 1) + " counts (record, points, clout; loser's loss recorded, uses no cap)",
                        ok, before + " -> " + after + "; loser " + lb + " -> " + la);
                if (i == 0) {
                    line("COUNT", "first counted win awards War Champion and Flawless War (loser 0 bouts)",
                            DojoTrophies.has(a, DojoTrophies.Trophy.WAR_CHAMPION)
                                    && DojoTrophies.has(a, DojoTrophies.Trophy.FLAWLESS_WAR), String.valueOf(after));
                }
                line("TEXT", "win " + (i + 1) + " announces as before",
                        !DojoWar.warWonText((DojoStore.WarRecord) w, true).contains("cap"),
                        DojoWar.warWonText((DojoStore.WarRecord) w, true));
            }
            line("UI", "Wars tab Record line at the cap",
                    UltraDojoScreens.warRecordValue(a, now).endsWith("wins today 3/3"),
                    UltraDojoScreens.warRecordValue(a, now));

            // 4th win: still finishes, nothing credited, loser still records the loss.
            Snap before = snap(a);
            Snap lb = snap(b);
            DojoStore.WarRecord w4 = war(server, store, wars, a, b, 3, 2);
            Snap after = snap(a);
            Snap la = snap(b);
            line("CAP", "4th win same day: war finished, no record/points/clout, count stays 3",
                    "DONE".equals(w4.status) && a.masterUuid.equals(w4.winnerDojo)
                            && after.warWins == before.warWins && after.points == before.points
                            && after.clout == before.clout && after.today == 3,
                    before + " -> " + after);
            line("CAP", "4th win: the loser's loss still records", la.warLosses == lb.warLosses + 1, lb + " -> " + la);
            String capText = DojoWar.warWonText(w4, false);
            line("TEXT", "capped win announcement says it doesn't count",
                    capText.contains("Daily war win cap reached, so this win doesn't count toward the record, points"
                            + " or clout."), capText);

            // A dojo already at its cap with no trophies: no War Champion / Flawless War for a capped win.
            c.daily.put("warwins|" + (now / DojoService.DAY_MS), DojoCatalog.WAR_WINS_DAILY_CAP);
            Snap cb = snap(c);
            war(server, store, wars, c, b, 3, 0);
            Snap ca = snap(c);
            line("CAP", "capped win awards no War Champion or Flawless War",
                    !DojoTrophies.has(c, DojoTrophies.Trophy.WAR_CHAMPION)
                            && !DojoTrophies.has(c, DojoTrophies.Trophy.FLAWLESS_WAR) && ca.warWins == cb.warWins,
                    cb + " -> " + ca);

            // Two dojos cap apart: B (0 today, only losses) still counts a win.
            Snap bb = snap(b);
            war(server, store, wars, b, c, 3, 1);
            Snap ba = snap(b);
            line("APART", "a dojo's losses use no cap and its count is its own",
                    ba.warWins == bb.warWins + 1 && ba.today == 1 && snap(a).today == 3, bb + " -> " + ba);

            // Staff-cancelled war consumes no cap.
            DojoStore.WarRecord running = record(store, wars, b, a);
            running.status = "RUNNING";
            Snap sb = snap(b);
            int cancelled = DojoWar.staffCancel(server, b.masterUuid, a.masterUuid);
            Snap sa = snap(b);
            line("STAFF", "a staff-cancelled war uses no cap and grants no win",
                    cancelled >= 1 && sa.today == sb.today && sa.warWins == sb.warWins
                            && snap(a).today == 3, "cancelled " + cancelled + "; " + sb + " -> " + sa);

            // Day rollover: yesterday at the cap, today counts again.
            long day = now / DojoService.DAY_MS;
            DojoStore.Dojo r = dojo(store, made, "ProbeCap Roll");
            r.daily.put("warwins|" + (day - 1), DojoCatalog.WAR_WINS_DAILY_CAP);
            Snap rb = snap(r);
            war(server, store, wars, r, b, 3, 1);
            Snap ra = snap(r);
            line("DAY", "the next day counts again (yesterday at the cap)",
                    ra.warWins == rb.warWins + 1 && ra.today == 1, rb + " -> " + ra);

            // Restart: a count of 2 survives save + load; the 3rd counts after it, the 4th doesn't.
            DojoStore.Dojo p = dojo(store, made, "ProbeCap Persist");
            p.daily.put("warwins|" + day, 2);
            line("UI", "Wars tab Record line mid-cap", UltraDojoScreens.warRecordValue(p, now).endsWith("wins today 2/3"),
                    UltraDojoScreens.warRecordValue(p, now));
            store.markDirty();
            store.save();
            store.load();
            DojoStore.Dojo pr = DojoService.byMaster(p.masterUuid);
            int afterLoad = pr == null ? -1 : DojoService.warWinsToday(pr, System.currentTimeMillis());
            line("SAVE", "a count of 2 survives a store save and load", afterLoad == 2, "after load " + afterLoad);
            if (pr != null) {
                DojoStore.Dojo bl = DojoService.byMaster(b.masterUuid);
                Snap p0 = snap(pr);
                war(server, store, wars, pr, bl, 3, 1);
                Snap p1 = snap(pr);
                war(server, store, wars, pr, bl, 3, 1);
                Snap p2 = snap(pr);
                line("SAVE", "after the reload the 3rd win counts and the 4th doesn't",
                        p1.warWins == p0.warWins + 1 && p1.today == 3 && p2.warWins == p1.warWins && p2.today == 3,
                        p0 + " -> " + p1 + " -> " + p2);
            }
        } catch (Throwable t) {
            line("RUN", "probe ran", false, t.toString());
        } finally {
            store.dojos.keySet().removeAll(made);
            store.wars.removeIf(w -> wars.contains(w.id));
            store.markDirty();
            store.save();
        }
    }

    private static DojoStore.Dojo dojo(DojoStore store, List<String> made, String name) {
        DojoStore.Dojo d = new DojoStore.Dojo();
        d.masterUuid = UUID.randomUUID().toString();
        d.masterName = name;
        d.name = name;
        store.dojos.put(d.masterUuid, d);
        made.add(d.masterUuid);
        return d;
    }

    private static DojoStore.WarRecord record(DojoStore store, List<String> wars, DojoStore.Dojo from,
            DojoStore.Dojo to) {
        DojoStore.WarRecord w = new DojoStore.WarRecord();
        w.id = "probe-cap-" + UUID.randomUUID();
        w.fromDojo = from.masterUuid;
        w.fromName = from.name;
        w.toDojo = to.masterUuid;
        w.toName = to.name;
        w.status = "RUNNING";
        w.startedAt = System.currentTimeMillis();
        store.wars.add(w);
        wars.add(w.id);
        return w;
    }

    /** A war {@code from} wins {@code fromScore}-{@code toScore}, finished through the real endWar. */
    @SuppressWarnings("unchecked")
    private static DojoStore.WarRecord war(MinecraftServer server, DojoStore store, List<String> wars,
            DojoStore.Dojo from, DojoStore.Dojo to, int fromScore, int toScore) throws Exception {
        DojoStore.WarRecord w = record(store, wars, from, to);
        w.fromScore = fromScore;
        w.toScore = toScore;
        Class<?> runC = Class.forName("com.dbzlegacy.adaptivedifficulty.dojo.DojoWar$Run");
        Constructor<?> ctor = runC.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object run = ctor.newInstance();
        UUID champ = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        field(runC, "rec").set(run, w);
        Map<UUID, String> dojoOf = (Map<UUID, String>) field(runC, "dojoOf").get(run);
        dojoOf.put(champ, from.masterUuid);
        dojoOf.put(other, to.masterUuid);
        List<UUID> seeds = new ArrayList<>(List.of(champ, other));
        field(runC, "seeds").set(run, seeds);
        Method end = DojoWar.class.getDeclaredMethod("endWar", MinecraftServer.class, runC, UUID.class);
        end.setAccessible(true);
        end.invoke(null, server, run, champ);
        return w;
    }

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Snap snap(DojoStore.Dojo d) {
        return new Snap(d.warWins, d.warLosses, d.points, d.clout,
                DojoService.warWinsToday(d, System.currentTimeMillis()), d.trophies == null ? 0 : d.trophies.size());
    }

    private static void line(String area, String what, boolean pass, String detail) {
        note.accept("V4815 WARCAP " + area + " " + what + ": " + (pass ? "PASS" : "FAIL") + " | " + detail);
    }
}
