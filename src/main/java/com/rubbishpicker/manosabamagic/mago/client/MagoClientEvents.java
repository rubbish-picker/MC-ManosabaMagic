package com.rubbishpicker.manosabamagic.mago.client;

import java.util.List;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.mago.client.gui.MagoRadialSoundScreen;
import com.rubbishpicker.manosabamagic.mago.client.gui.MagoSoundPanelScreen;
import com.rubbishpicker.manosabamagic.mago.model.MagoSoundEntry;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoCastPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MagoClientEvents {
    private MagoClientEvents() {
    }

    private static final int LONG_PRESS_THRESHOLD = 7;
    private static final int WHEEL_SLOT_COUNT = 6;

    private static int holdTicks = 0;
    private static boolean wasSkillDown = false;
    private static boolean wheelOpened = false;
    private static int wheelGraceTicks = 0;
    private static long localCooldownEndTick = 0L;
    private static int localCooldownDurationTicks = 0;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MAGO, "mago")) {
            localCooldownEndTick = 0L;
            localCooldownDurationTicks = 0;
            holdTicks = 0;
            wasSkillDown = false;
            wheelOpened = false;
            return;
        }

        if (KeyMappings.MAGO_PANEL != null && KeyMappings.MAGO_PANEL.consumeClick()) {
            if (!(mc.screen instanceof MagoSoundPanelScreen)) {
                MagoSoundPanelScreen.open(mc);
            }
            return;
        }

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        boolean skillDown = KeyMappings.isPhysicallyDown(mc, KeyMappings.USE_MAGIC);
        Screen current = mc.screen;

        if (skillDown && !wasSkillDown) {
            holdTicks = 0;
            wheelOpened = false;
        }

        if (skillDown) {
            holdTicks++;
            if (!wheelOpened && holdTicks >= LONG_PRESS_THRESHOLD) {
                List<String> favorites = MagoClientState.getFavorites().stream()
                        .map(MagoSoundEntry::soundId)
                        .limit(WHEEL_SLOT_COUNT)
                        .toList();
                mc.setScreen(new MagoRadialSoundScreen(favorites));
                wheelOpened = true;
                wheelGraceTicks = 2;
            }
        } else if (wasSkillDown) {
            if (wheelGraceTicks > 0 && current instanceof MagoRadialSoundScreen) {
                skillDown = true;
            } else if (current instanceof MagoRadialSoundScreen wheel) {
                wheel.onWheelReleased();
            } else if (!wheelOpened && holdTicks > 0) {
                boolean isVoiceToggle = MagoClientState.getSelectedSoundId().startsWith("voice:");
                if (isVoiceToggle || mc.level.getGameTime() >= localCooldownEndTick) {
                    PacketDistributor.sendToServer(new MagoCastPayload());
                    if (!isVoiceToggle) {
                        localCooldownDurationTicks = Config.MAGO_SERVER.castCooldownTicks.get();
                        localCooldownEndTick = mc.level.getGameTime() + localCooldownDurationTicks;
                    }
                }
            }
            holdTicks = 0;
            wheelOpened = false;
        }

        if (wheelGraceTicks > 0) {
            wheelGraceTicks--;
        }

        wasSkillDown = skillDown;
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (event.getSound() == null) {
            return;
        }

        String soundId = event.getSound().getLocation().toString();
        if (MagoClientState.isBlockedByAura(soundId)) {
            event.setSound(null);
        }
    }

    public static float getCooldownProgress(Minecraft mc) {
        if (mc == null || mc.level == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MAGO, "mago")) {
            return 0.0f;
        }
        if (localCooldownDurationTicks <= 0) {
            return 0.0f;
        }
        long remaining = localCooldownEndTick - mc.level.getGameTime();
        if (remaining <= 0L) {
            return 0.0f;
        }
        return remaining / (float) localCooldownDurationTicks;
    }

}
