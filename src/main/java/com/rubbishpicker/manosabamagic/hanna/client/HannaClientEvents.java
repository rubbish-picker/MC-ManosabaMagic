package com.rubbishpicker.manosabamagic.hanna.client;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaActivateAbilityPayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaFloatStatePayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaSpaceKeyPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class HannaClientEvents {
    private HannaClientEvents() {
    }

    private static boolean wasMagicKeyDown = false;
    private static boolean wasJumpKeyDown = false;
    private static int spaceResendCooldown = 0;
    private static int clientRemainingFloatTicks = 0;
    private static int clientGroundTicks = 0;
    private static boolean clientHasGivenSlowFalling = false;
    private static boolean clientInitialized = false;
    private static boolean hasServerFloatState = false;
    private static int serverMaxFloatTicks = 0;

    private static int recoveryPerTick() {
        return Math.max(1, Config.HANNA_SERVER.maxFloatDurationTicks.get() / 20);
    }

    public static void resetTransientState() {
        wasMagicKeyDown = false;
        wasJumpKeyDown = false;
        spaceResendCooldown = 0;
        clientRemainingFloatTicks = 0;
        clientGroundTicks = 0;
        clientHasGivenSlowFalling = false;
        clientInitialized = false;
        hasServerFloatState = false;
        serverMaxFloatTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.HANNA, "hanna")) {
            HannaClientState.reset();
            resetTransientState();
            return;
        }

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        boolean magicKeyDown = KeyMappings.USE_MAGIC.isDown();
        boolean jumpKeyDown = mc.options.keyJump.isDown();

        // 使用魔法键切换能力。服务端仍会校验 Hanna 身份。
        if (magicKeyDown && !wasMagicKeyDown) {
            if (!HannaClientState.hasHannaTag()) {
                // Ignore toggle when player doesn't have Hanna tag
            } else {
                boolean nextActive = !HannaClientState.isAbilityActive();
                HannaClientState.setAbilityActive(nextActive);
                PacketDistributor.sendToServer(new HannaActivateAbilityPayload(nextActive));

                if (!nextActive) {
                    // Stop floating when ability is turned off.
                    PacketDistributor.sendToServer(new HannaSpaceKeyPayload(false));
                    wasJumpKeyDown = false;
                    // Do NOT reset clientRemainingFloatTicks - preserve across ability toggles
                }
                if (nextActive) {
                    // Only initialize on first activation
                    if (!clientInitialized) {
                        clientRemainingFloatTicks = Config.HANNA_SERVER.maxFloatDurationTicks.get();
                        clientInitialized = true;
                    }
                    clientGroundTicks = 0;
                }

                mc.player.displayClientMessage(
                        Component.literal(nextActive ? "§aHanna 漂浮已开启（按住"
                                : "§7Hanna 漂浮已关闭（按")
                                .append(nextActive ? mc.options.keyJump.getTranslatedKeyMessage() : Component.empty())
                                .append(nextActive ? Component.literal("漂浮，按") : Component.empty())
                                .append(KeyMappings.useMagicKeyMessage())
                                .append("切换）"),
                        true);
                ManosabaMagic.LOGGER.debug("Hanna ability {}", nextActive ? "activated" : "deactivated");
            }
        }

        // Space key controls floating only when ability is active.
        if (HannaClientState.isAbilityActive()) {
            boolean onGround = mc.player.onGround();

            if (onGround) {
                if (clientRemainingFloatTicks < Config.HANNA_SERVER.maxFloatDurationTicks.get()) {
                    clientRemainingFloatTicks = Math.min(
                            Config.HANNA_SERVER.maxFloatDurationTicks.get(),
                            clientRemainingFloatTicks + recoveryPerTick());
                }
                if (clientRemainingFloatTicks >= Config.HANNA_SERVER.maxFloatDurationTicks.get()) {
                    clientHasGivenSlowFalling = false;
                }
                clientGroundTicks = Math.min(20, clientGroundTicks + 1);
            } else {
                clientGroundTicks = 0;
            }

            if (jumpKeyDown && clientRemainingFloatTicks > 0) {
                Vec3 motion = mc.player.getDeltaMovement();
                double upSpeed = Config.HANNA_SERVER.floatUpSpeed.get();
                double horizontalMultiplier = Config.HANNA_SERVER.horizontalSpeedMultiplier.get();
                mc.player.setDeltaMovement(
                        motion.x * horizontalMultiplier,
                        upSpeed,
                        motion.z * horizontalMultiplier);
                mc.player.fallDistance = 0;
                clientRemainingFloatTicks--;
                if (!clientHasGivenSlowFalling) {
                    clientHasGivenSlowFalling = true;
                }
            } else if (!onGround && clientRemainingFloatTicks > 0 && clientHasGivenSlowFalling) {
                // Consume ticks while airborne even when not holding space (matching server
                // behavior)
                clientRemainingFloatTicks--;
            }

            if (jumpKeyDown != wasJumpKeyDown) {
                PacketDistributor.sendToServer(new HannaSpaceKeyPayload(jumpKeyDown));
                ManosabaMagic.LOGGER.debug(jumpKeyDown ? "Hanna start floating" : "Hanna stop floating");
                if (jumpKeyDown) {
                    spaceResendCooldown = 5;
                }
            } else if (jumpKeyDown) {
                if (spaceResendCooldown <= 0) {
                    // Periodically resend while held to avoid desync.
                    PacketDistributor.sendToServer(new HannaSpaceKeyPayload(true));
                    spaceResendCooldown = 5;
                } else {
                    spaceResendCooldown--;
                }
            }
        } else if (wasJumpKeyDown) {
            PacketDistributor.sendToServer(new HannaSpaceKeyPayload(false));
        }

        wasMagicKeyDown = magicKeyDown;
        wasJumpKeyDown = jumpKeyDown;
    }

    public static float getResourceDrainProgress() {
        Minecraft mc = Minecraft.getInstance();
        int maxTicks = maxFloatTicksForHud();
        boolean hairBound = HannaHairClientState.isBound();
        if (maxTicks <= 0 || mc.player == null || clientRemainingFloatTicks <= 0) {
            return 0.0f;
        }
        if (!hairBound && (!HannaClientState.isAbilityActive() || mc.player.onGround())) {
            return 0.0f;
        }
        return Math.min(1.0f, clientRemainingFloatTicks / (float) maxTicks);
    }

    public static float getResourceRecoverProgress() {
        Minecraft mc = Minecraft.getInstance();
        int maxTicks = maxFloatTicksForHud();
        if (maxTicks <= 0 || mc.player == null || !mc.player.onGround() || HannaHairClientState.isBound()) {
            return 0.0f;
        }
        if (clientRemainingFloatTicks >= maxTicks) {
            return 0.0f;
        }
        return Math.min(1.0f, clientRemainingFloatTicks / (float) maxTicks);
    }

    public static void applyServerFloatState(HannaFloatStatePayload payload) {
        HannaClientState.setAbilityActive(payload.active());
        int maxTicks = Math.max(1, payload.maxFloatTicks());
        clientRemainingFloatTicks = Math.max(0, Math.min(payload.remainingFloatTicks(), maxTicks));
        serverMaxFloatTicks = maxTicks;
        clientInitialized = true;
        hasServerFloatState = true;
        if (!payload.active()) {
            clientHasGivenSlowFalling = false;
            wasJumpKeyDown = false;
        }
    }

    private static int maxFloatTicksForHud() {
        return hasServerFloatState ? Math.max(1, serverMaxFloatTicks)
                : Config.HANNA_SERVER.maxFloatDurationTicks.get();
    }
}
