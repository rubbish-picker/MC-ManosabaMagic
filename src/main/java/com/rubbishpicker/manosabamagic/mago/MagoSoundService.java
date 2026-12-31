package com.rubbishpicker.manosabamagic.mago;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.mago.model.MagoSoundEntry;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoBlockedAuraSyncPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoPlaySoundPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoSyncPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MagoSoundService {
    private MagoSoundService() {
    }

    private static final class SoundMeta {
        boolean favorite;
        boolean blocked;
        long favoriteOrder;
    }

    private static final class MagoProfile {
        final LinkedHashMap<String, SoundMeta> heard = new LinkedHashMap<>();
        String selectedSoundId;
        boolean mimicVoiceEnabled;
        long favoriteOrderCounter;
    }

    private static final Map<UUID, MagoProfile> PROFILES = new HashMap<>();
    private static final Map<UUID, Set<String>> LAST_SENT_AURA = new HashMap<>();
    private static final Set<UUID> ACTIVE_MAGO_PLAYERS = new HashSet<>();
    private static final Set<String> SERVER_OBSERVED_SOUNDS = new HashSet<>();
    private static final Map<UUID, Long> COOLDOWN_END_TICKS = new HashMap<>();
    private static final String MAGO_ROOT_KEY = "manosabamagic_mago";
    private static final String HEARD_KEY = "heard";
    private static final String SOUND_ID_KEY = "id";
    private static final String FAVORITE_KEY = "favorite";
    private static final String BLOCKED_KEY = "blocked";
    private static final String SELECTED_KEY = "selected";
    private static final String VOICE_MIMIC_ENABLED_KEY = "voice_mimic_enabled";
    private static final String FAVORITE_ORDER_KEY = "favorite_order";
    private static final String FAVORITE_ORDER_COUNTER_KEY = "favorite_order_counter";
    private static final String VOICE_KEY_PREFIX = "voice:";
    private static final int MAX_FAVORITES = 6;

    public static void castSelectedSound(ServerPlayer caster) {
        if (!GenericRegistryTag.hasTag(caster, "mago")) {
            return;
        }
        long nowTick = caster.serverLevel().getGameTime();
        if (nowTick < COOLDOWN_END_TICKS.getOrDefault(caster.getUUID(), 0L)) {
            return;
        }

        MagoProfile profile = getOrLoadProfile(caster);
        if (profile == null || profile.selectedSoundId == null || profile.selectedSoundId.isBlank()) {
            return;
        }

        ResourceLocation id = ResourceLocation.tryParse(profile.selectedSoundId);
        if (id == null || !BuiltInRegistries.SOUND_EVENT.containsKey(id)) {
            return;
        }

        double radius = Config.MAGO_SERVER.castRadius.get();
        for (ServerPlayer target : ((ServerLevel) caster.level()).players()) {
            if (target.distanceToSqr(caster) > radius * radius) {
                continue;
            }
            PacketDistributor.sendToPlayer(target, new MagoPlaySoundPayload(profile.selectedSoundId));
        }
        int cooldownTicks = Config.MAGO_SERVER.castCooldownTicks.get();
        if (cooldownTicks > 0) {
            COOLDOWN_END_TICKS.put(caster.getUUID(), nowTick + cooldownTicks);
        }
    }

    public static void toggleVoiceMimic(ServerPlayer player) {
        if (!GenericRegistryTag.hasTag(player, "mago")) {
            return;
        }
        MagoProfile profile = getOrLoadProfile(player);
        if (profile == null) {
            return;
        }
        if (!isVoiceKey(profile.selectedSoundId)) {
            profile.mimicVoiceEnabled = false;
        } else {
            profile.mimicVoiceEnabled = !profile.mimicVoiceEnabled;
        }
        saveProfile(player, profile);
        syncToPlayer(player);
        player.sendSystemMessage(Component.literal(
                profile.mimicVoiceEnabled ? "玛格声音模仿：已开启" : "玛格声音模仿：已关闭"), true);
    }

    public static boolean isSelectedVoice(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        MagoProfile profile = getOrLoadProfile(player);
        return profile != null && isVoiceKey(profile.selectedSoundId);
    }

    public static RegisterService.CharacterTag resolveMimicVoiceTag(ServerPlayer player) {
        if (player == null || !GenericRegistryTag.hasTag(player, "mago")) {
            return RegisterService.CharacterTag.NONE;
        }
        MagoProfile profile = getOrLoadProfile(player);
        if (profile == null || !profile.mimicVoiceEnabled) {
            return RegisterService.CharacterTag.NONE;
        }
        return parseVoiceTag(profile.selectedSoundId);
    }

    public static String resolveSpeakerVoiceKey(ServerPlayer speaker) {
        if (speaker == null) {
            return "";
        }
        RegisterService.CharacterTag mimic = resolveMimicVoiceTag(speaker);
        if (mimic != RegisterService.CharacterTag.NONE) {
            return toVoiceKey(mimic);
        }
        RegisterService.CharacterTag self = RegisterService.CharacterTag.fromPlayer(speaker);
        if (self == RegisterService.CharacterTag.NONE) {
            return "";
        }
        return toVoiceKey(self);
    }

    public static void recordHeardVoice(ServerPlayer listener, String voiceKey) {
        if (listener == null || voiceKey == null || voiceKey.isBlank()) {
            return;
        }
        if (!GenericRegistryTag.hasTag(listener, "mago")) {
            return;
        }
        MagoProfile profile = getOrLoadProfile(listener);
        if (!profile.heard.containsKey(voiceKey)) {
            SoundMeta meta = new SoundMeta();
            profile.heard.put(voiceKey, meta);
            trimHeardList(profile);
            saveProfile(listener, profile);
            syncToPlayer(listener);
        }
    }

    public static boolean isVoiceBlockedForListener(ServerPlayer listener, String voiceKey) {
        if (listener == null || voiceKey == null || voiceKey.isBlank()) {
            return false;
        }
        if (!(listener.level() instanceof ServerLevel level)) {
            return false;
        }
        return collectAuraBlockedSoundsFor(listener, level).contains(voiceKey);
    }

    public static void toggleFavorite(ServerPlayer player, String soundId) {
        if (!GenericRegistryTag.hasTag(player, "mago")) {
            return;
        }
        MagoProfile profile = getOrLoadProfile(player);
        SoundMeta meta = getOperableMeta(player, profile, soundId);
        if (meta == null) {
            return;
        }
        boolean nextFavorite = !meta.favorite;
        meta.favorite = nextFavorite;
        if (nextFavorite) {
            meta.favoriteOrder = ++profile.favoriteOrderCounter;
            enforceFavoriteLimit(profile);
        } else {
            meta.favoriteOrder = 0L;
        }
        saveProfile(player, profile);
        syncToPlayer(player);
    }

    public static void toggleBlocked(ServerPlayer player, String soundId) {
        if (!GenericRegistryTag.hasTag(player, "mago")) {
            return;
        }
        MagoProfile profile = getOrLoadProfile(player);
        SoundMeta meta = getOperableMeta(player, profile, soundId);
        if (meta == null) {
            return;
        }
        meta.blocked = !meta.blocked;
        saveProfile(player, profile);
        syncToPlayer(player);
    }

    public static void setSelected(ServerPlayer player, String soundId) {
        if (!GenericRegistryTag.hasTag(player, "mago")) {
            return;
        }
        MagoProfile profile = getOrLoadProfile(player);
        if (getOperableMeta(player, profile, soundId) == null) {
            return;
        }
        profile.selectedSoundId = soundId;
        if (!isVoiceKey(soundId)) {
            profile.mimicVoiceEnabled = false;
        }
        saveProfile(player, profile);
        syncToPlayer(player);
    }

    public static void clearSelected(ServerPlayer player) {
        if (!GenericRegistryTag.hasTag(player, "mago")) {
            return;
        }
        MagoProfile profile = getOrLoadProfile(player);
        profile.selectedSoundId = null;
        profile.mimicVoiceEnabled = false;
        saveProfile(player, profile);
        syncToPlayer(player);
    }

    @SubscribeEvent
    public static void onPlaySoundAtPosition(PlayLevelSoundEvent.AtPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Holder<SoundEvent> sound = event.getSound();
        if (sound == null) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.SOUND_EVENT.getKey(sound.value());
        if (id == null) {
            return;
        }
        recordHeard(level, event.getPosition(), event.getNewVolume(), id.toString());
    }

    @SubscribeEvent
    public static void onPlaySoundAtEntity(PlayLevelSoundEvent.AtEntity event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Holder<SoundEvent> sound = event.getSound();
        if (sound == null) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.SOUND_EVENT.getKey(sound.value());
        if (id == null) {
            return;
        }
        recordHeard(level, event.getEntity().position(), event.getNewVolume(), id.toString());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                UUID playerId = player.getUUID();
                boolean hasMago = GenericRegistryTag.hasTag(player, "mago");
                boolean wasActive = ACTIVE_MAGO_PLAYERS.contains(playerId);
                if (hasMago && !wasActive) {
                    // Player just gained mago tag (e.g. clear -> register mago). Reload and sync
                    // now.
                    PROFILES.remove(playerId);
                    getOrLoadProfile(player);
                    syncToPlayer(player);
                    ACTIVE_MAGO_PLAYERS.add(playerId);
                } else if (!hasMago && wasActive) {
                    ACTIVE_MAGO_PLAYERS.remove(playerId);
                }
            }

            for (ServerPlayer receiver : level.players()) {
                Set<String> auraSet = collectAuraBlockedSoundsFor(receiver, level);
                UUID receiverId = receiver.getUUID();
                Set<String> last = LAST_SENT_AURA.get(receiverId);
                if (last == null || !last.equals(auraSet)) {
                    LAST_SENT_AURA.put(receiverId, new HashSet<>(auraSet));
                    PacketDistributor.sendToPlayer(receiver, new MagoBlockedAuraSyncPayload(auraSet));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!GenericRegistryTag.hasTag(player, "mago")) {
            return;
        }

        getOrLoadProfile(player);
        syncToPlayer(player);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        if (event.getEntity() instanceof ServerPlayer player) {
            MagoProfile profile = PROFILES.get(id);
            if (profile != null) {
                saveProfile(player, profile);
            }
        }
        ACTIVE_MAGO_PLAYERS.remove(id);
        PROFILES.remove(id);
        LAST_SENT_AURA.remove(id);
        COOLDOWN_END_TICKS.remove(id);
    }

    private static void recordHeard(ServerLevel level, Vec3 pos, float volume, String soundId) {
        if (soundId == null || soundId.isBlank()) {
            return;
        }
        SERVER_OBSERVED_SOUNDS.add(soundId);

        double hearRadius = Math.max(16.0, 16.0 * Math.max(1.0f, volume));
        double hearRadiusSqr = hearRadius * hearRadius;

        for (ServerPlayer player : level.players()) {
            if (!GenericRegistryTag.hasTag(player, "mago")) {
                continue;
            }
            if (player.distanceToSqr(pos) > hearRadiusSqr) {
                continue;
            }

            MagoProfile profile = getOrLoadProfile(player);
            if (!profile.heard.containsKey(soundId)) {
                SoundMeta meta = new SoundMeta();
                profile.heard.put(soundId, meta);
                trimHeardList(profile);
                saveProfile(player, profile);
                syncToPlayer(player);
            }
        }
    }

    private static void trimHeardList(MagoProfile profile) {
        int maxSize = Config.MAGO_SERVER.heardListMaxSize.get();
        while (profile.heard.size() > maxSize) {
            String eldest = profile.heard.keySet().iterator().next();
            profile.heard.remove(eldest);
            if (eldest.equals(profile.selectedSoundId)) {
                profile.selectedSoundId = null;
            }
        }
    }

    private static void enforceFavoriteLimit(MagoProfile profile) {
        while (countFavorites(profile) > MAX_FAVORITES) {
            Map.Entry<String, SoundMeta> oldestFavorite = profile.heard.entrySet().stream()
                    .filter(e -> e.getValue().favorite)
                    .min(Comparator.comparingLong(e -> e.getValue().favoriteOrder))
                    .orElse(null);
            if (oldestFavorite == null) {
                break;
            }
            oldestFavorite.getValue().favorite = false;
            oldestFavorite.getValue().favoriteOrder = 0L;
        }
    }

    private static int countFavorites(MagoProfile profile) {
        int count = 0;
        for (SoundMeta meta : profile.heard.values()) {
            if (meta.favorite) {
                count++;
            }
        }
        return count;
    }

    private static Set<String> collectAuraBlockedSoundsFor(ServerPlayer receiver, ServerLevel level) {
        Set<String> blocked = new HashSet<>();
        double auraRadius = Config.MAGO_SERVER.blockAuraRadius.get();
        double auraRadiusSqr = auraRadius * auraRadius;

        for (ServerPlayer magoCandidate : level.players()) {
            if (!GenericRegistryTag.hasTag(magoCandidate, "mago")) {
                continue;
            }
            if (receiver.distanceToSqr(magoCandidate) > auraRadiusSqr) {
                continue;
            }

            MagoProfile profile = getOrLoadProfile(magoCandidate);
            if (profile == null) {
                continue;
            }
            for (var entry : profile.heard.entrySet()) {
                if (entry.getValue().blocked) {
                    blocked.add(entry.getKey());
                }
            }
        }

        return blocked;
    }

    private static void syncToPlayer(ServerPlayer player) {
        MagoProfile profile = getOrLoadProfile(player);
        PacketDistributor.sendToPlayer(player, new MagoSyncPayload(buildEntries(player, profile),
                profile.mimicVoiceEnabled));
    }

    private static List<MagoSoundEntry> buildEntries(ServerPlayer player, MagoProfile profile) {
        List<MagoSoundEntry> entries = new ArrayList<>();
        Set<String> included = new HashSet<>();
        List<Map.Entry<String, SoundMeta>> favorites = profile.heard.entrySet().stream()
                .filter(e -> e.getValue().favorite)
                .sorted((a, b) -> Long.compare(b.getValue().favoriteOrder, a.getValue().favoriteOrder))
                .toList();
        for (Map.Entry<String, SoundMeta> entry : favorites) {
            String soundId = entry.getKey();
            SoundMeta meta = entry.getValue();
            boolean selected = soundId.equals(profile.selectedSoundId);
            entries.add(new MagoSoundEntry(soundId, true, meta.blocked, selected, isVoiceKey(soundId)));
            included.add(soundId);
        }
        for (var entry : profile.heard.entrySet()) {
            String soundId = entry.getKey();
            SoundMeta meta = entry.getValue();
            if (meta.favorite) {
                continue;
            }
            boolean selected = soundId.equals(profile.selectedSoundId);
            entries.add(new MagoSoundEntry(soundId, false, meta.blocked, selected, isVoiceKey(soundId)));
            included.add(soundId);
        }
        if (hasWitchAllSounds(player)) {
            for (String soundId : collectWitchAccessibleSounds()) {
                if (included.add(soundId)) {
                    entries.add(new MagoSoundEntry(soundId, false, false, soundId.equals(profile.selectedSoundId),
                            isVoiceKey(soundId)));
                }
            }
        }
        return entries;
    }

    private static SoundMeta getOperableMeta(ServerPlayer player, MagoProfile profile, String soundId) {
        if (profile == null || soundId == null || soundId.isBlank()) {
            return null;
        }
        SoundMeta meta = profile.heard.get(soundId);
        if (meta != null) {
            return meta;
        }
        if (!hasWitchAllSounds(player) || !isWitchAccessibleSound(soundId)) {
            return null;
        }
        SoundMeta newMeta = new SoundMeta();
        profile.heard.put(soundId, newMeta);
        trimHeardList(profile);
        return profile.heard.get(soundId);
    }

    private static boolean hasWitchAllSounds(ServerPlayer player) {
        return player != null && WitchFactorScoreboard.getStage(player) >= 5;
    }

    private static Set<String> collectWitchAccessibleSounds() {
        Set<String> sounds = new HashSet<>();
        for (RegisterService.CharacterTag tag : RegisterService.CharacterTag.playableValues()) {
            String voiceKey = toVoiceKey(tag);
            if (!voiceKey.isBlank()) {
                sounds.add(voiceKey);
            }
        }
        sounds.addAll(SERVER_OBSERVED_SOUNDS);
        return sounds;
    }

    private static boolean isWitchAccessibleSound(String soundId) {
        return collectWitchAccessibleSounds().contains(soundId);
    }

    static void recordObservedSoundForAutomation(String soundId) {
        if (soundId != null && !soundId.isBlank()) {
            SERVER_OBSERVED_SOUNDS.add(soundId);
        }
    }

    static void clearObservedSoundsForAutomation() {
        SERVER_OBSERVED_SOUNDS.clear();
    }

    static void clearProfileForAutomation(ServerPlayer player) {
        if (player == null) {
            return;
        }
        PROFILES.remove(player.getUUID());
        CompoundTag persistentData = player.getPersistentData();
        CompoundTag persisted = persistentData.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        persisted.remove(MAGO_ROOT_KEY);
        persistentData.put(ServerPlayer.PERSISTED_NBT_TAG, persisted);
    }

    static List<MagoSoundEntry> buildEntriesForAutomation(ServerPlayer player) {
        MagoProfile profile = getOrLoadProfile(player);
        return buildEntries(player, profile);
    }

    private static MagoProfile getOrLoadProfile(ServerPlayer player) {
        return PROFILES.computeIfAbsent(player.getUUID(), ignored -> loadProfile(player));
    }

    private static MagoProfile loadProfile(ServerPlayer player) {
        MagoProfile profile = new MagoProfile();
        boolean changed = false;

        CompoundTag persisted = player.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!persisted.contains(MAGO_ROOT_KEY)) {
            return profile;
        }

        CompoundTag mago = persisted.getCompound(MAGO_ROOT_KEY);
        if (mago.contains(FAVORITE_ORDER_COUNTER_KEY)) {
            profile.favoriteOrderCounter = mago.getLong(FAVORITE_ORDER_COUNTER_KEY);
        }
        profile.mimicVoiceEnabled = mago.getBoolean(VOICE_MIMIC_ENABLED_KEY);
        if (mago.contains(SELECTED_KEY)) {
            String selected = mago.getString(SELECTED_KEY);
            if (!selected.isBlank()) {
                profile.selectedSoundId = selected;
            }
        }

        ListTag heardList = mago.getList(HEARD_KEY, CompoundTag.TAG_COMPOUND);
        long fallbackOrder = 0L;
        for (int i = 0; i < heardList.size(); i++) {
            CompoundTag soundTag = heardList.getCompound(i);
            String soundId = soundTag.getString(SOUND_ID_KEY);
            if (soundId.isBlank()) {
                continue;
            }
            SoundMeta meta = new SoundMeta();
            meta.favorite = soundTag.getBoolean(FAVORITE_KEY);
            meta.blocked = soundTag.getBoolean(BLOCKED_KEY);
            if (soundTag.contains(FAVORITE_ORDER_KEY)) {
                meta.favoriteOrder = soundTag.getLong(FAVORITE_ORDER_KEY);
            } else if (meta.favorite) {
                meta.favoriteOrder = ++fallbackOrder;
                changed = true;
            }
            profile.favoriteOrderCounter = Math.max(profile.favoriteOrderCounter, meta.favoriteOrder);
            profile.heard.put(soundId, meta);
        }

        int favoritesBeforeNormalize = countFavorites(profile);
        enforceFavoriteLimit(profile);
        if (countFavorites(profile) != favoritesBeforeNormalize) {
            changed = true;
        }
        if (profile.selectedSoundId != null && !profile.heard.containsKey(profile.selectedSoundId)) {
            profile.selectedSoundId = null;
            profile.mimicVoiceEnabled = false;
            changed = true;
        }
        if (profile.mimicVoiceEnabled && !isVoiceKey(profile.selectedSoundId)) {
            profile.mimicVoiceEnabled = false;
            changed = true;
        }
        if (profile.favoriteOrderCounter < fallbackOrder) {
            profile.favoriteOrderCounter = fallbackOrder;
            changed = true;
        }
        if (changed) {
            saveProfile(player, profile);
        }

        return profile;
    }

    private static void saveProfile(ServerPlayer player, MagoProfile profile) {
        CompoundTag persistentData = player.getPersistentData();
        CompoundTag persisted = persistentData.getCompound(ServerPlayer.PERSISTED_NBT_TAG);

        CompoundTag mago = new CompoundTag();
        ListTag heardList = new ListTag();
        for (var entry : profile.heard.entrySet()) {
            CompoundTag soundTag = new CompoundTag();
            soundTag.putString(SOUND_ID_KEY, entry.getKey());
            soundTag.putBoolean(FAVORITE_KEY, entry.getValue().favorite);
            soundTag.putBoolean(BLOCKED_KEY, entry.getValue().blocked);
            soundTag.putLong(FAVORITE_ORDER_KEY, entry.getValue().favoriteOrder);
            heardList.add(soundTag);
        }
        mago.put(HEARD_KEY, heardList);
        mago.putLong(FAVORITE_ORDER_COUNTER_KEY, profile.favoriteOrderCounter);
        mago.putBoolean(VOICE_MIMIC_ENABLED_KEY, profile.mimicVoiceEnabled);
        if (profile.selectedSoundId != null && !profile.selectedSoundId.isBlank()) {
            mago.putString(SELECTED_KEY, profile.selectedSoundId);
        }

        persisted.put(MAGO_ROOT_KEY, mago);
        persistentData.put(ServerPlayer.PERSISTED_NBT_TAG, persisted);
    }

    private static boolean isVoiceKey(String soundId) {
        return soundId != null && soundId.startsWith(VOICE_KEY_PREFIX);
    }

    private static String toVoiceKey(RegisterService.CharacterTag tag) {
        if (tag == null || tag == RegisterService.CharacterTag.NONE) {
            return "";
        }
        return VOICE_KEY_PREFIX + tag.name();
    }

    private static RegisterService.CharacterTag parseVoiceTag(String voiceKey) {
        if (!isVoiceKey(voiceKey)) {
            return RegisterService.CharacterTag.NONE;
        }
        String raw = voiceKey.substring(VOICE_KEY_PREFIX.length());
        try {
            return RegisterService.CharacterTag.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return RegisterService.CharacterTag.NONE;
        }
    }
}
