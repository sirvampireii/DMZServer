package com.dbzlegacy.adaptivedifficulty.progression.shop;

import com.dmzultra.slots.SlotIndex;
import com.dmzultra.slots.SlotService;
import com.dmzultra.slots.SlotStore;
import com.dmzultra.slots.StandAside;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 4.8.9 (C): the DMZ Ultra side of {@link StarterKitSlots}. Loaded only when Ultra's slots are installed. A slot record
 * keeps the persistent data at {@code parts.forge_data.PlayerPersisted} ({@code SlotService.record} puts every part
 * under {@code parts} by its id; {@code ForgeDataPart.id()} is {@code forge_data}).
 */
final class StarterKitSlotScan {
    private StarterKitSlotScan() {}

    static boolean standingAside() {
        try {
            return StandAside.active();
        } catch (Throwable t) {
            return true;
        }
    }

    static int activeSlot(ServerPlayer player) {
        try {
            return SlotService.activeSlot(player);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** The {@code PlayerPersisted} of every slot of {@code player} but the active one (read from disk). */
    static List<CompoundTag> siblings(ServerPlayer player) {
        List<CompoundTag> out = new ArrayList<>();
        MinecraftServer server = player.m_20194_();
        UUID account = player.m_20148_();
        int active = activeSlot(player);
        SlotIndex index;
        try {
            index = SlotStore.readIndex(server, account);
        } catch (Throwable t) {
            return out;
        }
        if (index == null) {
            return out;
        }
        for (SlotIndex.Entry e : new ArrayList<>(index.slots)) {
            if (e == null || e.slot == active || !SlotStore.hasRecord(server, account, e.slot)) {
                continue;
            }
            try {
                CompoundTag rec = SlotStore.readRecord(server, account, e.slot);
                if (rec != null) {
                    out.add(rec.m_128469_("parts").m_128469_("forge_data").m_128469_(StarterKitSlots.PERSISTED));
                }
            } catch (Throwable ignored) {
                // An unreadable slot carries no flag for this check.
            }
        }
        return out;
    }
}
