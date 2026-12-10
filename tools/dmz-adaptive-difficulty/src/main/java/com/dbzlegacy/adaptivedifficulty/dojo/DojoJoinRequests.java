package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.11 (C): an Ask to join that waits for the master. With the master online, Ask to join still sends the live bond
 * invite (SparringSystem.apprenticeInvite, unchanged). With the master offline, the request is recorded on the dojo
 * ({@link Dojo#joinRequestAt}) for {@link #WAIT_MS}; the master answers it on Masters &amp; Disciples, online or not
 * the asker. Accepting checks the same things the live invite checks (no master already, the leave cooldown, the dojo's
 * capacity, not already in a dojo) and binds the same bond ({@link SparringSystem#bindMentorByUuid}).
 */
public final class DojoJoinRequests {
    private DojoJoinRequests() {}

    /** How long a recorded request waits for the master. */
    public static final long WAIT_MS = 7L * 24L * 60L * 60L * 1000L;

    /** Record {@code p}'s request to join {@code d}; the reply line for the menu. */
    public static String record(ServerPlayer p, Dojo d) {
        String why = d == null ? "dojo closed" : DojoService.joinProblem(p, d, false);
        if (why != null) {
            return "You can't ask to join right now: " + why + ".";
        }
        String id = p.m_20148_().toString();
        prune(d);
        if (d.joinRequestAt.containsKey(id)) {
            return "Your request to join " + d.name + " is already waiting for " + d.masterName + ".";
        }
        d.joinRequestAt.put(id, System.currentTimeMillis());
        d.joinRequestName.put(id, p.m_7755_().getString());
        DojoStore.get().markDirty();
        return "Asked to join " + d.name + ". It waits up to 7 days for " + d.masterName + ".";
    }

    /** Requests waiting on {@code d}, oldest first: {uuid, name}. */
    public static List<String[]> pending(Dojo d) {
        List<String[]> out = new ArrayList<>();
        if (d == null) {
            return out;
        }
        prune(d);
        for (Map.Entry<String, Long> e : d.joinRequestAt.entrySet()) {
            out.add(new String[] {e.getKey(), d.joinRequestName.getOrDefault(e.getKey(), "?")});
        }
        return out;
    }

    /** True when {@code asker} has a request waiting on {@code d}. */
    public static boolean waiting(Dojo d, UUID asker) {
        return d != null && asker != null && d.joinRequestAt.containsKey(asker.toString());
    }

    /** The master accepts {@code asker}'s request: the same checks and bond as the live invite. */
    public static String accept(ServerPlayer master, String asker) {
        Dojo d = DojoService.byMaster(master.m_20148_().toString());
        if (d == null || !d.open || !d.joinRequestAt.containsKey(asker)) {
            return "That request is gone.";
        }
        String name = d.joinRequestName.getOrDefault(asker, "?");
        UUID id;
        try {
            id = UUID.fromString(asker);
        } catch (IllegalArgumentException e) {
            remove(d, asker);
            return "That request is gone.";
        }
        String why = null;
        SparStore.MentorBond theirs = SparStore.get().bondsByPlayer.get(asker);
        if (DojoService.dojoOf(id) != null) {
            why = name + " joined a dojo since asking.";
        } else if (theirs != null && theirs.mentorUuid != null && !theirs.mentorUuid.isBlank()) {
            why = name + " has a master now.";
        } else if (theirs != null && System.currentTimeMillis() < theirs.mentorChangeReadyAt) {
            why = name + " left a master recently and can join again in "
                    + DojoService.cooldownText(theirs.mentorChangeReadyAt - System.currentTimeMillis()) + ".";
        } else if (DojoService.disciples(d).size() >= DojoService.disciplesAllowed(d.masterUuid)) {
            return "Your dojo is full. Buy Disciple capacity on Upgrades, then accept.";
        }
        remove(d, asker);
        if (why != null) {
            return why + " The request is closed.";
        }
        SparringSystem.bindMentorByUuid(d.masterUuid, master.m_7755_().getString(), asker, name);
        ServerPlayer on = master.m_20194_() == null ? null : master.m_20194_().m_6846_().m_11259_(id);
        if (on != null) {
            on.m_213846_(Component.m_237113_(d.masterName + " accepted you into " + d.name + "."));
        }
        return name + " joined " + d.name + " as your disciple.";
    }

    /** The master declines {@code asker}'s request. */
    public static String decline(ServerPlayer master, String asker) {
        Dojo d = DojoService.byMaster(master.m_20148_().toString());
        if (d == null || !d.joinRequestAt.containsKey(asker)) {
            return "That request is gone.";
        }
        String name = d.joinRequestName.getOrDefault(asker, "?");
        remove(d, asker);
        return "Declined " + name + "'s request to join.";
    }

    /** A master with requests waiting hears about them when they log in. */
    public static void onLogin(ServerPlayer master) {
        Dojo d = DojoService.byMaster(master.m_20148_().toString());
        int n = pending(d).size();
        if (n > 0) {
            master.m_213846_(Component.m_237113_((n == 1 ? "1 player asked" : n + " players asked") + " to join " + d.name
                    + " while you were away. Answer on Dojo > Masters & Disciples."));
        }
    }

    static void remove(Dojo d, String asker) {
        d.joinRequestAt.remove(asker);
        d.joinRequestName.remove(asker);
        DojoStore.get().markDirty();
    }

    static void prune(Dojo d) {
        long now = System.currentTimeMillis();
        List<String> old = new ArrayList<>();
        for (Map.Entry<String, Long> e : d.joinRequestAt.entrySet()) {
            if (e.getValue() == null || now - e.getValue() > WAIT_MS) {
                old.add(e.getKey());
            }
        }
        for (String k : old) {
            remove(d, k);
        }
    }
}
