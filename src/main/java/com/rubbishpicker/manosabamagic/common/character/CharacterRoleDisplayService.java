package com.rubbishpicker.manosabamagic.common.character;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorRpChatService;
import com.rubbishpicker.manosabamagic.mago.MagoSoundService;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@EventBusSubscriber(modid = ManosabaMagic.MODID)
public final class CharacterRoleDisplayService {
    private static final int[] RAINBOW_COLORS = {
            0xF44336, 0xFF9800, 0xFFEB3B, 0x4CAF50, 0x03A9F4, 0x3F51B5, 0x9C27B0
    };
    private static final char[] GARBLED_CHARS = "@#$%&*?/<>[]{}".toCharArray();

    private static final Map<RegisterService.CharacterTag, RoleProfile> ROLE_PROFILES = new EnumMap<>(
            RegisterService.CharacterTag.class);

    static {
        ROLE_PROFILES.put(RegisterService.CharacterTag.ANAN, RoleProfile.solid("夏目安安", 0x1F3A93));
        ROLE_PROFILES.put(RegisterService.CharacterTag.NOA, RoleProfile.rainbow("城崎诺亚"));
        ROLE_PROFILES.put(RegisterService.CharacterTag.MILIA, RoleProfile.solid("佐伯米莉亚", 0xFFD700));
        ROLE_PROFILES.put(RegisterService.CharacterTag.LEIA, RoleProfile.solid("莲见蕾雅", 0xC9A100));
        ROLE_PROFILES.put(RegisterService.CharacterTag.HANNA, RoleProfile.solid("远野汉娜", 0x2E8B57));
        ROLE_PROFILES.put(RegisterService.CharacterTag.SHELLY, RoleProfile.solid("橘雪莉", 0x4A90E2));
        ROLE_PROFILES.put(RegisterService.CharacterTag.EMA, RoleProfile.solid("樱羽艾玛", 0xFF69B4));
        ROLE_PROFILES.put(RegisterService.CharacterTag.HIRO, RoleProfile.solid("二阶堂希罗", 0xD64545));
        ROLE_PROFILES.put(RegisterService.CharacterTag.MERURU, RoleProfile.solid("冰上梅露露", 0xFFFFFF));
        ROLE_PROFILES.put(RegisterService.CharacterTag.NANOKA, RoleProfile.solid("黑部奈叶香", 0x111111));
        ROLE_PROFILES.put(RegisterService.CharacterTag.MAGO, RoleProfile.solid("宝生玛格", 0x8A2BE2));
        ROLE_PROFILES.put(RegisterService.CharacterTag.ALISA, RoleProfile.solid("紫藤亚里沙", 0x8B0000));
        ROLE_PROFILES.put(RegisterService.CharacterTag.COCO, RoleProfile.solid("泽渡可可", 0xFF8C00));
    }

    private CharacterRoleDisplayService() {
    }

    public record HeardChat(ServerPlayer listener, String text) {
    }

    public record DistanceChatDelivery(RegisterService.CharacterTag speakerTag, Component speakerName,
            List<HeardChat> heard) {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player == null) {
            return;
        }

        RegisterService.CharacterTag speakerTag = resolveSpeakerDisplayTag(player);
        Optional<RoleProfile> profileOpt = getRoleProfile(speakerTag);
        if (profileOpt.isEmpty()) {
            return;
        }

        String rawText = event.getRawText();
        if (rawText == null || rawText.isBlank()) {
            return;
        }

        RoleProfile profile = profileOpt.get();
        String speakerVoiceKey = MagoSoundService.resolveSpeakerVoiceKey(player);
        event.setCanceled(true);
        DistanceChatDelivery delivery = resolveDelivery(player, speakerTag, rawText, speakerVoiceKey);
        relayDistanceChat(delivery, speakerVoiceKey);
        WitchFactorRpChatService.recordChat(player, speakerTag, rawText, delivery);
    }

    @SubscribeEvent
    public static void onNameFormat(PlayerEvent.NameFormat event) {
        resolveRoleName(event.getEntity()).ifPresent(event::setDisplayname);
    }

    public static Optional<Component> resolveRoleName(net.minecraft.world.entity.player.Player player) {
        RegisterService.CharacterTag tag = RegisterService.CharacterTag.fromPlayer(player);
        return getRoleProfile(tag).map(RoleProfile::buildNameComponent);
    }

    public static Optional<Component> resolveRoleName(RegisterService.CharacterTag tag) {
        return getRoleProfile(tag).map(RoleProfile::buildNameComponent);
    }

    public static int resolveRoleColor(RegisterService.CharacterTag tag) {
        return getRoleProfile(tag).map(RoleProfile::primaryColor).orElse(0x85EBFF);
    }

    private static RegisterService.CharacterTag resolveSpeakerDisplayTag(ServerPlayer player) {
        RegisterService.CharacterTag baseTag = RegisterService.CharacterTag.fromPlayer(player);
        if (baseTag == RegisterService.CharacterTag.MAGO) {
            RegisterService.CharacterTag mimicTag = MagoSoundService.resolveMimicVoiceTag(player);
            if (mimicTag != RegisterService.CharacterTag.NONE) {
                return mimicTag;
            }
        }
        return baseTag;
    }

    private static Optional<RoleProfile> getRoleProfile(RegisterService.CharacterTag tag) {
        if (tag == null || tag == RegisterService.CharacterTag.NONE) {
            return Optional.empty();
        }
        return Optional.ofNullable(ROLE_PROFILES.get(tag));
    }

    public static DistanceChatDelivery resolveDelivery(ServerPlayer speaker, RegisterService.CharacterTag speakerTag,
            String rawText, String speakerVoiceKey) {
        if (speaker == null || rawText == null || rawText.isBlank()) {
            return new DistanceChatDelivery(speakerTag, Component.empty(), List.of());
        }
        Optional<RoleProfile> profileOpt = getRoleProfile(speakerTag);
        Component speakerName = profileOpt.map(RoleProfile::buildNameComponent)
                .orElse(Component.literal(speaker.getGameProfile().getName()));
        List<HeardChat> heard = new ArrayList<>();
        if (!Config.CHAT_SERVER.distanceChatEnabled.get()) {
            for (ServerPlayer listener : speaker.server.getPlayerList().getPlayers()) {
                if (listener == null || listener.isRemoved()) {
                    continue;
                }
                if (MagoSoundService.isVoiceBlockedForListener(listener, speakerVoiceKey)) {
                    continue;
                }
                heard.add(new HeardChat(listener, rawText));
            }
            return new DistanceChatDelivery(speakerTag, speakerName, List.copyOf(heard));
        }

        double clearDistance = Math.max(0.0D, Config.CHAT_SERVER.clearDistance.get());
        double maxDistance = Math.max(clearDistance + 0.01D, Config.CHAT_SERVER.maxDistance.get());
        float maxGarbleChance = Mth.clamp(Config.CHAT_SERVER.maxGarbleChance.get().floatValue(), 0.0f, 1.0f);
        double clearDistanceSqr = clearDistance * clearDistance;
        double maxDistanceSqr = maxDistance * maxDistance;

        for (ServerPlayer listener : speaker.server.getPlayerList().getPlayers()) {
            if (listener == null || listener.isRemoved()) {
                continue;
            }
            if (listener.level() != speaker.level()) {
                continue;
            }
            if (MagoSoundService.isVoiceBlockedForListener(listener, speakerVoiceKey)) {
                continue;
            }

            String outputText;
            if (listener == speaker) {
                outputText = rawText;
            } else {
                double distanceSqr = listener.distanceToSqr(speaker);
                if (distanceSqr > maxDistanceSqr) {
                    continue;
                }
                if (distanceSqr <= clearDistanceSqr) {
                    outputText = rawText;
                } else {
                    double distance = Math.sqrt(distanceSqr);
                    float normalized = (float) ((distance - clearDistance) / (maxDistance - clearDistance));
                    float garbleChance = Mth.clamp(normalized, 0.0f, 1.0f) * maxGarbleChance;
                    outputText = garbleText(rawText, garbleChance, listener.getRandom().nextInt());
                }
            }

            heard.add(new HeardChat(listener, outputText));
        }
        return new DistanceChatDelivery(speakerTag, speakerName, List.copyOf(heard));
    }

    private static void relayDistanceChat(DistanceChatDelivery delivery, String speakerVoiceKey) {
        if (delivery == null || delivery.heard().isEmpty()) {
            return;
        }
        for (HeardChat heard : delivery.heard()) {
            ServerPlayer listener = heard.listener();
            if (listener == null || listener.isRemoved()) {
                continue;
            }
            MutableComponent formatted = Component.empty()
                    .append(delivery.speakerName())
                    .append(Component.literal("："))
                    .append(Component.literal(heard.text()));
            listener.sendSystemMessage(formatted, false);
            MagoSoundService.recordHeardVoice(listener, speakerVoiceKey);
        }
    }

    private static String garbleText(String source, float garbleChance, int salt) {
        if (garbleChance <= 0.0f || source.isEmpty()) {
            return source;
        }

        StringBuilder builder = new StringBuilder(source.length());
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            if (!Character.isLetterOrDigit(current)) {
                builder.append(current);
                continue;
            }

            // Mix each character independently so repeated ASCII letters do not all flip
            // together within the same message.
            int hash = mixGarbleSeed(current, i, salt, isAsciiWordChar(current));
            float roll = ((hash >>> 8) & 0xFFFF) / 65535.0f;
            if (roll < garbleChance) {
                int idx = Math.floorMod(hash, GARBLED_CHARS.length);
                builder.append(GARBLED_CHARS[idx]);
            } else {
                builder.append(current);
            }
        }
        return builder.toString();
    }

    private static boolean isAsciiWordChar(char current) {
        return (current >= 'a' && current <= 'z')
                || (current >= 'A' && current <= 'Z')
                || (current >= '0' && current <= '9');
    }

    private static int mixGarbleSeed(char current, int index, int salt, boolean asciiWordChar) {
        int hash = salt;
        hash ^= current * 0x45D9F3B;
        hash = Integer.rotateLeft(hash, 13);
        hash ^= (index + 1) * 0x27D4EB2D;
        if (asciiWordChar) {
            hash ^= 0x7F4A7C15;
        }
        hash ^= (hash >>> 16);
        hash *= 0x85EBCA6B;
        hash ^= (hash >>> 13);
        hash *= 0xC2B2AE35;
        hash ^= (hash >>> 16);
        return hash;
    }

    private record RoleProfile(String fullName, Integer rgbColor, boolean rainbow) {
        private static RoleProfile solid(String fullName, int rgbColor) {
            return new RoleProfile(fullName, rgbColor, false);
        }

        private static RoleProfile rainbow(String fullName) {
            return new RoleProfile(fullName, null, true);
        }

        private int primaryColor() {
            return rainbow ? RAINBOW_COLORS[0] : rgbColor;
        }

        private MutableComponent buildNameComponent() {
            if (rainbow) {
                MutableComponent result = Component.empty();
                for (int i = 0; i < fullName.length(); i++) {
                    int color = RAINBOW_COLORS[i % RAINBOW_COLORS.length];
                    result.append(Component.literal(String.valueOf(fullName.charAt(i)))
                            .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(color))));
                }
                return result;
            }
            return Component.literal(fullName).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgbColor)));
        }
    }
}
