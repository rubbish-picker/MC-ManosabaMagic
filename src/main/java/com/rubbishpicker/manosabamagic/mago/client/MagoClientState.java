package com.rubbishpicker.manosabamagic.mago.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import com.rubbishpicker.manosabamagic.mago.model.MagoSoundEntry;

public final class MagoClientState {
    private MagoClientState() {
    }

    private static final Map<String, MagoSoundEntry> ENTRIES = new LinkedHashMap<>();
    private static Set<String> blockedAuraSounds = new LinkedHashSet<>();
    private static boolean mimicVoiceEnabled = false;

    public static boolean isKnownMagoTag() {
        return GenericClientState.isKnownTag("mago");
    }

    public static boolean hasMagoTag() {
        return GenericClientState.hasTag("mago");
    }

    public static void setMagoTag(boolean hasTag) {
        GenericClientState.setTag("mago", hasTag);
    }

    public static void setEntries(Collection<MagoSoundEntry> entries) {
        ENTRIES.clear();
        for (MagoSoundEntry entry : entries) {
            ENTRIES.put(entry.soundId(), entry);
        }
    }

    public static void setMimicVoiceEnabled(boolean enabled) {
        mimicVoiceEnabled = enabled;
    }

    public static boolean isMimicVoiceEnabled() {
        return mimicVoiceEnabled;
    }

    public static List<MagoSoundEntry> getEntries() {
        return new ArrayList<>(ENTRIES.values());
    }

    public static List<MagoSoundEntry> getFavorites() {
        List<MagoSoundEntry> favorites = new ArrayList<>();
        for (MagoSoundEntry entry : ENTRIES.values()) {
            if (entry.favorite()) {
                favorites.add(entry);
            }
        }
        return favorites;
    }

    public static String getSelectedSoundId() {
        for (MagoSoundEntry entry : ENTRIES.values()) {
            if (entry.selected()) {
                return entry.soundId();
            }
        }
        return "";
    }

    public static void setBlockedAuraSounds(Set<String> soundIds) {
        blockedAuraSounds = new LinkedHashSet<>(soundIds);
    }

    public static boolean isBlockedByAura(String soundId) {
        return blockedAuraSounds.contains(soundId);
    }

    public static void clearAll() {
        ENTRIES.clear();
        blockedAuraSounds.clear();
        mimicVoiceEnabled = false;
    }

    public static void applyMockPanelPreview() {
        setMagoTag(true);
        mimicVoiceEnabled = true;
        setEntries(List.of(
                new MagoSoundEntry("voice:mago:soft_laugh", true, false, true, true),
                new MagoSoundEntry("voice:mago:night_bloom", true, false, false, true),
                new MagoSoundEntry("minecraft:block.amethyst_block.chime", true, false, false, false),
                new MagoSoundEntry("minecraft:entity.allay.ambient_with_item", true, false, false, false),
                new MagoSoundEntry("minecraft:block.enchantment_table.use", false, false, false, false),
                new MagoSoundEntry("minecraft:block.note_block.bell", false, false, false, false),
                new MagoSoundEntry("minecraft:entity.experience_orb.pickup", false, true, false, false),
                new MagoSoundEntry("minecraft:block.respawn_anchor.charge", false, false, false, false),
                new MagoSoundEntry("minecraft:item.trident.thunder", false, true, false, false),
                new MagoSoundEntry("minecraft:block.beacon.activate", false, false, false, false),
                new MagoSoundEntry("voice:hiro:rewind_warning", false, false, false, true),
                new MagoSoundEntry("minecraft:entity.player.levelup", false, false, false, false)));
        setBlockedAuraSounds(Set.of(
                "minecraft:entity.experience_orb.pickup",
                "minecraft:item.trident.thunder"));
    }
}
