package com.rubbishpicker.manosabamagic.common;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.rubbishpicker.manosabamagic.alisa.AlisaFireService;
import com.rubbishpicker.manosabamagic.anan.AnanInputControlState;
import com.rubbishpicker.manosabamagic.anan.AnanMindControlService;
import com.rubbishpicker.manosabamagic.common.character.CharacterRoleSyncService;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.service.GenericTagSyncService;
import com.rubbishpicker.manosabamagic.ema.EmaDeathStareService;
import com.rubbishpicker.manosabamagic.hanna.HannaFloatService;
import com.rubbishpicker.manosabamagic.hanna.HannaHairControlService;
import com.rubbishpicker.manosabamagic.leia.LeiaGazeService;
import com.rubbishpicker.manosabamagic.meruru.MeruruHealService;
import com.rubbishpicker.manosabamagic.milia.MiliaTagSwapService;
import com.rubbishpicker.manosabamagic.nanoka.NanokaVisionService;
import com.rubbishpicker.manosabamagic.noa.NoaPaintingHallucinationService;
import com.rubbishpicker.manosabamagic.noa.liquid.NoaLiquidCarryService;
import com.rubbishpicker.manosabamagic.shelly.ShellyAbilityService;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public class RegisterService {
    public static final String NO_CHARACTER_TAG = "clear";

    public enum CharacterTag {
        NOA(GenericRegistryTag.getTagName("noa")),
        COCO(GenericRegistryTag.getTagName("coco")),
        EMA(GenericRegistryTag.getTagName("ema")),
        HANNA(GenericRegistryTag.getTagName("hanna")),
        MAGO(GenericRegistryTag.getTagName("mago")),
        MILIA(GenericRegistryTag.getTagName("milia")),
        SHELLY(GenericRegistryTag.getTagName("shelly")),
        MERURU(GenericRegistryTag.getTagName("meruru")),
        ALISA(GenericRegistryTag.getTagName("alisa")),
        LEIA(GenericRegistryTag.getTagName("leia")),
        ANAN(GenericRegistryTag.getTagName("anan")),
        HIRO(GenericRegistryTag.getTagName("hiro")),
        NANOKA(GenericRegistryTag.getTagName("nanoka")),
        NONE(NO_CHARACTER_TAG);

        private static final CharacterTag[] PLAYABLE_VALUES = Arrays.stream(values())
                .filter(tag -> tag != NONE)
                .toArray(CharacterTag[]::new);
        private static final Map<String, CharacterTag> BY_TAG_NAME = Arrays.stream(values())
                .collect(java.util.stream.Collectors.toUnmodifiableMap(CharacterTag::getTagName, tag -> tag));

        private final String tagName;

        CharacterTag(String tagName) {
            this.tagName = tagName;
        }

        public String getTagName() {
            return tagName;
        }

        public static CharacterTag[] playableValues() {
            return PLAYABLE_VALUES;
        }

        public static CharacterTag fromPlayer(Player player) {
            var tags = player.getTags();
            for (CharacterTag characterTag : PLAYABLE_VALUES) {
                if (tags.contains(characterTag.tagName)) {
                    return characterTag;
                }
            }
            return NONE;
        }

        public static CharacterTag fromTagName(String tagName) {
            return BY_TAG_NAME.getOrDefault(tagName, NONE);
        }
    }

    public static final String[] ALL_CHARACTER_TAGS = Stream.concat(
            Arrays.stream(CharacterTag.playableValues()).map(CharacterTag::getTagName),
            Stream.of(NO_CHARACTER_TAG))
            .toArray(String[]::new);

    private static final Map<CharacterTag, Consumer<Player>> ROLE_REMOVAL_HANDLERS = createRoleRemovalHandlers();

    public static boolean isKnownCharacterTag(String characterTag) {
        return CharacterTag.fromTagName(characterTag) != CharacterTag.NONE || NO_CHARACTER_TAG.equals(characterTag);
    }

    public static void clearAllCharacterTags(Player player) {
        if (clearAllCharacterTagsInternal(player)) {
            syncCharacterState(player);
        }
    }

    public static boolean hasExactCharacterTag(Player player, String characterTag) {
        if (!isKnownCharacterTag(characterTag)) {
            return false;
        }

        CharacterTag currentTag = CharacterTag.fromPlayer(player);
        if (NO_CHARACTER_TAG.equals(characterTag)) {
            return currentTag == CharacterTag.NONE && countCharacterTags(player) == 0;
        }

        CharacterTag expectedTag = CharacterTag.fromTagName(characterTag);
        return currentTag == expectedTag && countCharacterTags(player) == 1;
    }

    public static void resyncCharacterState(Player player) {
        syncCharacterState(player);
    }

    public static void applyCharacterTag(Player player, String characterTag) {
        if (!isKnownCharacterTag(characterTag)) {
            throw new IllegalArgumentException("Unknown character tag: " + characterTag);
        }

        boolean changed = clearAllCharacterTagsInternal(player);
        if (!NO_CHARACTER_TAG.equals(characterTag)) {
            changed = player.addTag(characterTag) || changed;
        }
        if (changed) {
            syncCharacterState(player);
        }
    }

    public static void applyCharacterTag(Player player, CharacterTag characterTag) {
        boolean changed = clearAllCharacterTagsInternal(player);
        if (characterTag != CharacterTag.NONE) {
            changed = player.addTag(characterTag.getTagName()) || changed;
        }
        if (changed) {
            syncCharacterState(player);
        }
    }

    public static void handleRoleChange(Player player, CharacterTag previousRole, CharacterTag currentRole) {
        if (player == null || previousRole == currentRole) {
            return;
        }
        if (previousRole != CharacterTag.NONE) {
            handleCharacterTagRemoved(player, previousRole);
        }
        syncCharacterState(player);
    }

    private static boolean clearAllCharacterTagsInternal(Player player) {
        boolean changed = false;
        for (CharacterTag tag : CharacterTag.playableValues()) {
            if (player.getTags().contains(tag.getTagName())) {
                player.removeTag(tag.getTagName());
                handleCharacterTagRemoved(player, tag);
                changed = true;
            }
        }
        return changed;
    }

    private static void handleCharacterTagRemoved(Player player, CharacterTag removedTag) {
        Consumer<Player> handler = ROLE_REMOVAL_HANDLERS.get(removedTag);
        if (handler != null) {
            handler.accept(player);
        }
    }

    private static int countCharacterTags(Player player) {
        int count = 0;
        var tags = player.getTags();
        for (CharacterTag tag : CharacterTag.playableValues()) {
            if (tags.contains(tag.getTagName())) {
                count++;
            }
        }
        return count;
    }

    private static void syncCharacterState(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        GenericTagSyncService.syncAllToPlayer(serverPlayer);
        CharacterRoleSyncService.syncPlayerRole(serverPlayer);
    }

    private static Map<CharacterTag, Consumer<Player>> createRoleRemovalHandlers() {
        EnumMap<CharacterTag, Consumer<Player>> handlers = new EnumMap<>(CharacterTag.class);
        handlers.put(CharacterTag.ALISA, AlisaFireService::clearState);
        handlers.put(CharacterTag.ANAN, player -> {
            AnanMindControlService.clearState(player);
            AnanInputControlState.clearState(player);
        });
        handlers.put(CharacterTag.EMA, player -> withServerPlayer(player, EmaDeathStareService::clearState));
        handlers.put(CharacterTag.HANNA, player -> {
            HannaFloatService.clearState(player);
            HannaHairControlService.clearState(player);
        });
        handlers.put(CharacterTag.LEIA, LeiaGazeService::clearState);
        handlers.put(CharacterTag.MERURU, MeruruHealService::clearState);
        handlers.put(CharacterTag.MILIA, MiliaTagSwapService::clearState);
        handlers.put(CharacterTag.NANOKA, NanokaVisionService::clearState);
        handlers.put(CharacterTag.SHELLY, ShellyAbilityService::clearState);
        handlers.put(CharacterTag.NOA, player -> {
            withServerPlayer(player, NoaLiquidCarryService::clearState);
            NoaPaintingHallucinationService.clearState(player);
        });
        return handlers;
    }

    private static void withServerPlayer(Player player, Consumer<ServerPlayer> action) {
        if (player instanceof ServerPlayer serverPlayer) {
            action.accept(serverPlayer);
        }
    }
}
