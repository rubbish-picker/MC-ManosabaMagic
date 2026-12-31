package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public final class WitchVisualHallucinationTools {
    private static final ResourceLocation SHADOW_TEXTURE = ResourceLocation
            .fromNamespaceAndPath(ManosabaMagic.MODID, "textures/entity/nanoka_ghost.png");

    private static boolean shadowVisible = false;
    private static Vec3 shadowPos = Vec3.ZERO;
    private static long shadowExpireTick = 0L;
    private static long nextShadowAttemptTick = 0L;
    private static RemotePlayer shadowAvatar = null;

    private static ItemEntity stage3FakeItemEntity = null;
    private static Vec3 stage3FakeItemAnchor = null;
    private static Item stage3FakeItemDebugItem = null;
    private static ItemStack stage3FakeItemRenderStack = ItemStack.EMPTY;
    private static String stage3FakeItemDebugStatus = "idle";
    private static long stage3NextItemAttemptTick = 0L;
    private static long stage3FakeItemExpireTick = 0L;

    private WitchVisualHallucinationTools() {
    }

    public static void reset(Minecraft mc) {
        WitchVisualAberrationTools.reset();
        shadowVisible = false;
        shadowPos = Vec3.ZERO;
        shadowExpireTick = 0L;
        nextShadowAttemptTick = 0L;
        stage3FakeItemDebugStatus = "reset";
        removeFakeItem(mc);
    }

    public static void tick(Minecraft mc, long gameTick, int seed) {
        if (mc.level == null
                || mc.player == null
                || !WitchEffectTuning.isMasterEnabled()
                || !isStageVisualActive()
                || !Config.WITCH_CLIENT.stage3VisualEnabled.get()) {
            reset(mc);
            return;
        }
        WitchVisualAberrationTools.tick(mc.player);
        tickStaticShadow(mc, gameTick, seed);
        tickItemMimicry(mc, gameTick, seed);
    }

    public static void renderGui(GuiGraphics gg, Minecraft mc, long nowMs) {
        if (mc.level == null
                || mc.player == null
                || !WitchEffectTuning.isMasterEnabled()
                || !isStageVisualActive()
                || !Config.WITCH_CLIENT.stage3VisualEnabled.get()) {
            return;
        }

        WitchVisualAberrationTools.renderGui(gg, mc, nowMs);
        renderItemMimicDebugHud(gg, mc);
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    public static void renderLevel(RenderLevelStageEvent event, Minecraft mc, long gameTick) {
        if (mc.level == null
                || mc.player == null
                || !WitchEffectTuning.isMasterEnabled()
                || !isStageVisualActive()
                || !Config.WITCH_CLIENT.stage3VisualEnabled.get()) {
            return;
        }
        renderFakeItemModel(event, mc, gameTick);
        if (!shadowVisible || !Config.WITCH_CLIENT.stage3ShadowEnabled.get()) {
            return;
        }
        if (gameTick >= shadowExpireTick) {
            shadowVisible = false;
            return;
        }

        if (shadowAvatar == null || shadowAvatar.level() != mc.level) {
            UUID id = UUID.nameUUIDFromBytes("witch_shadow".getBytes(StandardCharsets.UTF_8));
            shadowAvatar = new RemotePlayer(mc.level, new GameProfile(id, "witch_shadow"));
            shadowAvatar.setInvisible(false);
        }

        shadowAvatar.setPos(shadowPos.x, shadowPos.y, shadowPos.z);
        float bodyYaw = 180.0f - mc.player.getYRot();
        shadowAvatar.setYRot(bodyYaw);
        shadowAvatar.setYBodyRot(bodyYaw);
        shadowAvatar.setYHeadRot(bodyYaw);
        shadowAvatar.setXRot(0.0f);
        shadowAvatar.walkAnimation.update(0.0f, 0.0f);

        EntityRenderer<? super RemotePlayer> renderer = mc.getEntityRenderDispatcher().getRenderer(shadowAvatar);
        if (!(renderer instanceof PlayerRenderer playerRenderer)) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        Vec3 worldPos = shadowAvatar.position();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        PlayerModel model = playerRenderer.getModel();

        pose.pushPose();
        pose.translate(worldPos.x - cam.x, worldPos.y - cam.y, worldPos.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - shadowAvatar.getYRot()));
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);

        model.attackTime = 0.0f;
        model.riding = false;
        model.young = false;
        model.crouching = false;
        model.setupAnim(shadowAvatar, 0.0f, 0.0f, shadowAvatar.tickCount, shadowAvatar.getYRot(), 0.0f);

        float alpha = Config.WITCH_CLIENT.stage3ShadowAlpha.get().floatValue() * WitchEffectTuning.stageProgress(3);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(0.0f, 0.0f, 0.0f, alpha);
        model.renderToBuffer(
                pose,
                buffer.getBuffer(RenderType.entityTranslucent(SHADOW_TEXTURE)),
                0x00F000F0,
                OverlayTexture.NO_OVERLAY);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
        pose.popPose();
        buffer.endBatch(RenderType.entityTranslucent(SHADOW_TEXTURE));

        renderWhiteNoiseEyes(event, shadowPos, alpha);
    }

    private static void tickStaticShadow(Minecraft mc, long gameTick, int seed) {
        if (!Config.WITCH_CLIENT.stage3ShadowEnabled.get()) {
            shadowVisible = false;
            return;
        }
        float severity = WitchEffectTuning.stageProgress(3);
        if (severity <= 0.0f) {
            shadowVisible = false;
            return;
        }
        if (shadowVisible) {
            Vec3 eye = mc.player.getEyePosition();
            Vec3 toShadow = shadowPos.add(0.0, 1.2, 0.0).subtract(eye).normalize();
            float dot = (float) mc.player.getLookAngle().normalize().dot(toShadow);
            if (dot > 0.78f) {
                float teleportChance = (Config.WITCH_CLIENT.stage3ShadowTeleportChancePermille.get() / 1000.0f) * severity;
                if (mc.player.getRandom().nextFloat() < teleportChance) {
                    Vec3 teleported = findShadowSpawnPosBehind(mc, seed);
                    if (teleported != null) {
                        shadowPos = teleported;
                        shadowExpireTick = gameTick + scaleValueBySeverity(120, severity, 20);
                    } else {
                        shadowVisible = false;
                    }
                } else {
                    shadowVisible = false;
                }
            }
            return;
        }

        if (gameTick < nextShadowAttemptTick) {
            return;
        }
        int minGap = Config.WITCH_CLIENT.stage3ShadowAttemptMinTicks.get();
        int maxGap = Math.max(minGap, Config.WITCH_CLIENT.stage3ShadowAttemptMaxTicks.get());
        int delta = maxGap - minGap + 1;
        nextShadowAttemptTick = gameTick + minGap + (delta > 1 ? mc.player.getRandom().nextInt(delta) : 0);

        float chance = (Config.WITCH_CLIENT.stage3ShadowSpawnChancePermille.get() / 1000.0f) * severity;
        if (mc.player.getRandom().nextFloat() > chance) {
            return;
        }

        Vec3 spawn = findShadowSpawnPosPeripheral(mc, seed);
        if (spawn != null) {
            shadowPos = spawn;
            shadowExpireTick = gameTick + scaleValueBySeverity(180, severity, 36);
            shadowVisible = true;
        }
    }

    private static Vec3 findShadowSpawnPosPeripheral(Minecraft mc, int seed) {
        double sideSign = ((mc.player.getRandom().nextInt() + seed) & 1) == 0 ? -1.0 : 1.0;
        double angleDeg = 70.0 + mc.player.getRandom().nextDouble() * 40.0;
        double yaw = Math.toRadians(mc.player.getYRot() + sideSign * angleDeg);
        double minDist = Config.WITCH_CLIENT.stage3ShadowDistanceMin.get();
        double maxDist = Math.max(minDist, Config.WITCH_CLIENT.stage3ShadowDistanceMax.get());
        double dist = minDist + mc.player.getRandom().nextDouble() * (maxDist - minDist);
        double x = mc.player.getX() - Math.sin(yaw) * dist;
        double z = mc.player.getZ() + Math.cos(yaw) * dist;
        return validateGroundSpawn(mc, x, z);
    }

    private static Vec3 findShadowSpawnPosBehind(Minecraft mc, int seed) {
        double yaw = Math.toRadians(mc.player.getYRot() + 180.0f + (float) ((seed & 1) == 0 ? -18.0 : 18.0));
        double minDist = Config.WITCH_CLIENT.stage3ShadowDistanceMin.get();
        double maxDist = Math.max(minDist, Config.WITCH_CLIENT.stage3ShadowDistanceMax.get());
        double dist = minDist + mc.player.getRandom().nextDouble() * (maxDist - minDist);
        double x = mc.player.getX() - Math.sin(yaw) * dist;
        double z = mc.player.getZ() + Math.cos(yaw) * dist;
        return validateGroundSpawn(mc, x, z);
    }

    private static Vec3 validateGroundSpawn(Minecraft mc, double x, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int centerY = Mth.floor(mc.player.getY());
        for (int dy = 2; dy >= -6; dy--) {
            BlockPos ground = new BlockPos(bx, centerY + dy, bz);
            BlockPos feet = ground.above();
            if (!mc.level.getBlockState(ground).isFaceSturdy(mc.level, ground, Direction.UP)) {
                continue;
            }
            if (!mc.level.getBlockState(feet).isAir()) {
                continue;
            }
            Vec3 spawn = new Vec3(bx + 0.5, feet.getY(), bz + 0.5);
            Vec3 eye = mc.player.getEyePosition();
            HitResult hit = mc.level.clip(new ClipContext(eye, spawn.add(0.0, 0.9, 0.0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.MISS) {
                return spawn;
            }
        }
        return null;
    }

    private static void renderWhiteNoiseEyes(RenderLevelStageEvent event, Vec3 pos, float alpha) {
        PoseStack pose = event.getPoseStack();
        Vec3 cameraPos = event.getCamera().getPosition();
        double dx = cameraPos.x - pos.x;
        double dz = cameraPos.z - pos.z;
        double len = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
        float rx = (float) (-dz / len * 0.06f);
        float rz = (float) (dx / len * 0.06f);

        float cx = (float) pos.x;
        float cz = (float) pos.z;
        float y = (float) pos.y + 1.55f;
        float noise = 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 37.0);
        float eyeAlpha = Mth.clamp(alpha * (0.55f + 0.45f * noise), 0.0f, 1.0f);
        renderEyeQuad(pose, cx - 0.10f, y, cz, rx, rz, eyeAlpha);
        renderEyeQuad(pose, cx + 0.10f, y, cz, rx, rz, eyeAlpha);
    }

    private static void renderEyeQuad(PoseStack poseStack, float cx, float cy, float cz, float rx, float rz, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        var t = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        var b = t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(poseStack.last(), cx - rx, cy - 0.02f, cz - rz).setColor(1.0f, 1.0f, 1.0f, alpha);
        b.addVertex(poseStack.last(), cx + rx, cy - 0.02f, cz + rz).setColor(1.0f, 1.0f, 1.0f, alpha);
        b.addVertex(poseStack.last(), cx + rx, cy + 0.02f, cz + rz).setColor(1.0f, 1.0f, 1.0f, alpha);
        b.addVertex(poseStack.last(), cx - rx, cy + 0.02f, cz - rz).setColor(1.0f, 1.0f, 1.0f, alpha);
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(b.buildOrThrow());

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void tickItemMimicry(Minecraft mc, long gameTick, int seed) {
        if (!Config.WITCH_CLIENT.stage3ItemMimicEnabled.get()) {
            stage3FakeItemDebugStatus = "disabled";
            removeFakeItem(mc);
            return;
        }
        float severity = WitchEffectTuning.stageProgress(3);
        if (severity <= 0.0f) {
            stage3FakeItemDebugStatus = "inactive";
            removeFakeItem(mc);
            return;
        }

        if (stage3FakeItemEntity != null) {
            if (!stage3FakeItemEntity.isRemoved()) {
                stage3FakeItemEntity.setNoGravity(true);
                stage3FakeItemEntity.setDeltaMovement(0.0, 0.0, 0.0);
                if (stage3FakeItemAnchor != null) {
                    double bob = Math.sin(gameTick / 9.0) * 0.045;
                    stage3FakeItemEntity.setPos(stage3FakeItemAnchor.x, stage3FakeItemAnchor.y + bob, stage3FakeItemAnchor.z);
                }
                if (Config.WITCH_CLIENT.stage3ItemMimicDebugEnabled.get() && gameTick % 6L == 0L) {
                    mc.level.addParticle(
                            net.minecraft.core.particles.ParticleTypes.END_ROD,
                            stage3FakeItemEntity.getX(),
                            stage3FakeItemEntity.getY() + 0.18,
                            stage3FakeItemEntity.getZ(),
                            0.0,
                            0.01,
                            0.0);
                }
                if (mc.player.distanceToSqr(stage3FakeItemEntity) < 1.8 * 1.8) {
                    double sx = stage3FakeItemEntity.getX();
                    double sy = stage3FakeItemEntity.getY();
                    double sz = stage3FakeItemEntity.getZ();
                    stage3FakeItemEntity.discard();
                    float pickupVolume = Mth.clamp(
                            Config.WITCH_CLIENT.stage3ItemMimicPickupVolume.get().floatValue(),
                            0.0f,
                            3.0f) * severity;
                    mc.level.playLocalSound(sx, sy, sz,
                            SoundEvents.GLASS_BREAK, SoundSource.AMBIENT, 0.40f * pickupVolume, 1.25f, false);
                }
            }
            if (stage3FakeItemEntity.isRemoved() || gameTick >= stage3FakeItemExpireTick) {
                stage3FakeItemDebugStatus = "expired";
                removeFakeItem(mc);
            } else {
                stage3FakeItemDebugStatus = "active";
                return;
            }
        }

        if (gameTick < stage3NextItemAttemptTick) {
            stage3FakeItemDebugStatus = "cooldown";
            return;
        }
        int min = Config.WITCH_CLIENT.stage3ItemMimicMinIntervalTicks.get();
        int max = Math.max(min, Config.WITCH_CLIENT.stage3ItemMimicMaxIntervalTicks.get());
        min = scaleIntervalInverseSeverity(min, severity, 20);
        max = Math.max(min, scaleIntervalInverseSeverity(max, severity, 20));
        if (Config.WITCH_CLIENT.stage3ItemMimicDebugEnabled.get()) {
            min = Math.min(min, 80);
            max = Math.min(max, 160);
        }
        int delta = max - min + 1;
        stage3NextItemAttemptTick = gameTick + min + (delta > 1 ? mc.player.getRandom().nextInt(delta) : 0);

        Vec3 spawn = findItemMimicSpawn(mc, seed);
        if (spawn == null) {
            stage3FakeItemDebugStatus = "spawn-failed";
            if (Config.WITCH_CLIENT.stage3ItemMimicDebugEnabled.get()) {
                stage3NextItemAttemptTick = gameTick + 20L;
            }
            return;
        }

        Item item = resolveItem(Config.WITCH_CLIENT.stage3ItemMimicItemId.get());
        if (item == null) {
            item = net.minecraft.world.item.Items.DIAMOND;
        }
        stage3FakeItemDebugItem = item;
        stage3FakeItemRenderStack = new ItemStack(item);
        stage3FakeItemEntity = new ItemEntity(mc.level, spawn.x, spawn.y + 0.15, spawn.z, new ItemStack(item));
        stage3FakeItemEntity.setNoGravity(true);
        stage3FakeItemEntity.setPickUpDelay(32767);
        stage3FakeItemEntity.setDeltaMovement(0.0, 0.0, 0.0);
        mc.level.addFreshEntity(stage3FakeItemEntity);
        stage3FakeItemAnchor = stage3FakeItemEntity.position();
        stage3FakeItemExpireTick = gameTick + scaleValueBySeverity(140, severity, 20);
        stage3FakeItemDebugStatus = "spawned";
    }

    private static Vec3 findItemMimicSpawn(Minecraft mc, int seed) {
        double sideSign = ((mc.player.getRandom().nextInt() + seed * 17) & 1) == 0 ? -1.0 : 1.0;
        double yaw = Math.toRadians(mc.player.getYRot() + sideSign * (32.0 + mc.player.getRandom().nextDouble() * 36.0));
        double dist = 3.6 + mc.player.getRandom().nextDouble() * 2.2;
        double x = mc.player.getX() - Math.sin(yaw) * dist;
        double z = mc.player.getZ() + Math.cos(yaw) * dist;
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int centerY = Mth.floor(mc.player.getY());

        for (int dy = 2; dy >= -6; dy--) {
            BlockPos ground = new BlockPos(bx, centerY + dy, bz);
            BlockPos feet = ground.above();
            BlockPos head = feet.above();
            if (!mc.level.getBlockState(ground).isFaceSturdy(mc.level, ground, Direction.UP)) {
                continue;
            }
            if (!mc.level.getBlockState(feet).isAir() || !mc.level.getBlockState(head).isAir()) {
                continue;
            }
            Vec3 spawn = new Vec3(bx + 0.5, feet.getY() + 0.18, bz + 0.5);
            HitResult hit = mc.level.clip(new ClipContext(
                    mc.player.getEyePosition(),
                    spawn.add(0.0, 0.2, 0.0),
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    mc.player));
            if (hit.getType() == HitResult.Type.MISS) {
                return spawn;
            }
        }
        return null;
    }

    private static Item resolveItem(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        ResourceLocation key = ResourceLocation.tryParse(id.trim());
        if (key == null) {
            return null;
        }
        return BuiltInRegistries.ITEM.getOptional(key).orElse(null);
    }

    private static void removeFakeItem(Minecraft mc) {
        if (stage3FakeItemEntity != null && !stage3FakeItemEntity.isRemoved()) {
            stage3FakeItemEntity.discard();
        }
        stage3FakeItemEntity = null;
        stage3FakeItemAnchor = null;
        stage3FakeItemDebugItem = null;
        stage3FakeItemRenderStack = ItemStack.EMPTY;
        stage3FakeItemExpireTick = 0L;
    }

    private static void renderFakeItemModel(RenderLevelStageEvent event, Minecraft mc, long gameTick) {
        if (stage3FakeItemAnchor == null || stage3FakeItemRenderStack.isEmpty()) {
            return;
        }
        if (stage3FakeItemEntity == null || stage3FakeItemEntity.isRemoved()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        double bob = Math.sin(gameTick / 9.0) * 0.045;

        pose.pushPose();
        pose.translate(
                stage3FakeItemAnchor.x - cam.x,
                stage3FakeItemAnchor.y + bob - cam.y,
                stage3FakeItemAnchor.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees((gameTick * 4L) % 360L));
        pose.scale(0.9f, 0.9f, 0.9f);
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        mc.getItemRenderer().renderStatic(
                stage3FakeItemRenderStack,
                ItemDisplayContext.GROUND,
                0x00F000F0,
                OverlayTexture.NO_OVERLAY,
                pose,
                buffer,
                mc.level,
                0);
        buffer.endBatch();
        pose.popPose();
    }

    private static void renderItemMimicDebugHud(GuiGraphics gg, Minecraft mc) {
        if (!Config.WITCH_CLIENT.stage3ItemMimicDebugEnabled.get()) {
            return;
        }
        int x = 6;
        int y = 6;
        long now = mc.level != null ? mc.level.getGameTime() : 0L;
        long remain = Math.max(0L, stage3NextItemAttemptTick - now);
        if (stage3FakeItemEntity == null || stage3FakeItemEntity.isRemoved()) {
            gg.drawString(mc.font, String.format("[W3 Mimic] waiting (%s, t-%d)", stage3FakeItemDebugStatus, remain),
                    x, y, 0xFF9FB7C9, false);
            return;
        }
        double dist = Math.sqrt(mc.player.distanceToSqr(stage3FakeItemEntity));
        String itemId = stage3FakeItemDebugItem == null ? "unknown" : BuiltInRegistries.ITEM.getKey(stage3FakeItemDebugItem).toString();
        gg.drawString(mc.font, String.format("[W3 Mimic] %.1fm %s", dist, itemId), x, y, 0xFF9FE6FF, false);
        if (stage3FakeItemAnchor != null) {
            gg.drawString(
                    mc.font,
                    String.format("pos %.1f %.1f %.1f", stage3FakeItemAnchor.x, stage3FakeItemAnchor.y, stage3FakeItemAnchor.z),
                    x,
                    y + 10,
                    0xFF8FB0C4,
                    false);
        }
    }

    private static int scaleIntervalInverseSeverity(int value, float severity, int minValue) {
        int base = Math.max(minValue, value);
        float inv = 1.0f / Mth.clamp(severity, 0.10f, 1.0f);
        return Math.max(minValue, Math.round(base * inv));
    }

    private static int scaleValueBySeverity(int value, float severity, int minValue) {
        int base = Math.max(minValue, value);
        return Math.max(minValue, Math.round(base * Mth.clamp(severity, 0.0f, 1.0f)));
    }

    private static boolean isStageVisualActive() {
        int stage = WitchEffectTuning.currentStage();
        return (stage == 3 || stage == 4) && WitchEffectTuning.isStageEnabled(3);
    }
}
