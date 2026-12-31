package com.rubbishpicker.manosabamagic.coco.client.pip;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.coco.client.CocoClientState;
import com.rubbishpicker.manosabamagic.common.mixin.MinecraftMainTargetAccessor;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

public final class CocoPipRenderer {
    private CocoPipRenderer() {
    }

    private static final int UPDATE_EVERY_N_FRAMES = 3;

    private static RenderTarget pipTarget;
    private static int pipTargetGuiW;
    private static int pipTargetGuiH;
    private static int pipTargetPixelW;
    private static int pipTargetPixelH;

    private static final CocoPipCamera pipCamera = new CocoPipCamera();
    private static Camera activePipCamera = pipCamera;
    private static int frameCounter;
    private static boolean isRenderingPip;

    // ========== 独立的 LevelRenderer 实例，避免污染主渲染器 ==========
    private static LevelRenderer pipLevelRenderer;
    private static RenderBuffers pipRenderBuffers;

    private static final boolean IRIS_DIAGNOSTICS = Boolean.getBoolean("manosaba.coco.pip.irisDiagnostics");
    private static int irisDiagnosticSequence;
    private static int irisTerrainLayerTraceCount;
    private static int irisSodiumWorldTraceCount;
    private static int irisSodiumChunkRenderTraceCount;

    public static boolean isAvailable() {
        return true;
    }

    public static void renderToTarget(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        // 防重入：我们在 AFTER_LEVEL 里再 renderLevel 一次，会再次触发事件
        if (isRenderingPip) {
            return;
        }

        frameCounter++;
        if ((frameCounter % UPDATE_EVERY_N_FRAMES) != 0) {
            return;
        }

        Optional<UUID> targetId = CocoClientState.getPipTarget();
        if (targetId.isEmpty()) {
            return;
        }

        Player target = mc.level.getPlayerByUUID(targetId.get());
        if (target == null) {
            return;
        }

        boolean irisShaderpackEnabled = isIrisShaderpackEnabled();

        ensureTargetAllocated(mc, irisShaderpackEnabled);
        if (pipTarget == null) {
            return;
        }

        boolean useMainLevelRenderer = irisShaderpackEnabled;
        // Iris/Sodium owns important LevelRenderer-side chunk state; with shaders active, reuse that renderer.
        if (!useMainLevelRenderer) {
            ensurePipLevelRendererCreated(mc);
        }
        LevelRenderer renderer = useMainLevelRenderer ? mc.levelRenderer : pipLevelRenderer;
        if (renderer == null) {
            return;
        }

        renderOnceIntoTarget(mc, event, target, irisShaderpackEnabled, renderer);
    }

    public static boolean hasTexture() {
        return pipTarget != null;
    }

    public static boolean isRenderingPipPass() {
        return isRenderingPip;
    }

    public static void blitToGui(GuiGraphics gg, int x, int y, int w, int h) {
        if (pipTarget == null) {
            return;
        }

        int tex = pipTarget.getColorTextureId();

        gg.flush();
        RenderSystem.disableDepthTest();
        // GUI 叠加层通常应禁用面剔除；否则 QUAD 可能被剔除导致“什么都没画出来”。
        RenderSystem.disableCull();
        // 避免 RenderTarget 的 alpha=0 导致整块区域透明（尤其是离屏 clearColor 设为 alpha=0 时）。
        RenderSystem.disableBlend();
        float brightness = (float) (double) Config.COCO_CLIENT.pipBrightness.get();
        RenderSystem.setShaderColor(brightness, brightness, brightness, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, tex);

        Matrix4f mat = gg.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // RenderTarget 贴到 GUI 通常需要上下翻转 V 坐标
        bb.addVertex(mat, (float) x, (float) (y + h), 0.0F).setUv(0.0F, 0.0F);
        bb.addVertex(mat, (float) (x + w), (float) (y + h), 0.0F).setUv(1.0F, 0.0F);
        bb.addVertex(mat, (float) (x + w), (float) y, 0.0F).setUv(1.0F, 1.0F);
        bb.addVertex(mat, (float) x, (float) y, 0.0F).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(bb.buildOrThrow());

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        // 恢复 GUI 常见状态
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private static void renderOnceIntoTarget(Minecraft mc, RenderLevelStageEvent event, Player target,
            boolean irisShaderpackEnabled, LevelRenderer renderer) {
        MinecraftMainTargetAccessor targetAccessor = (MinecraftMainTargetAccessor) (Object) mc;
        RenderTarget oldTarget = targetAccessor.cocoGetMainRenderTarget();
        boolean swapMainRenderTarget = true;

        // ========== 保存主相机的 viewport 参数和投影矩阵，用于渲染后恢复 ==========
        int mainViewportW = mc.getWindow().getWidth();
        int mainViewportH = mc.getWindow().getHeight();
        // 保存当前的投影矩阵，以便在 PIP 渲染后恢复
        Matrix4f oldProjectionMatrix = new Matrix4f(RenderSystem.getProjectionMatrix());
        PipRenderState oldRenderState = snapshotRenderState();

        Camera renderCamera = irisShaderpackEnabled ? mc.gameRenderer.getMainCamera() : pipCamera;
        CameraSnapshot oldMainCamera = irisShaderpackEnabled ? snapshotCamera(renderCamera) : null;
        activePipCamera = renderCamera;
        isRenderingPip = true;
        boolean traceIris = irisShaderpackEnabled && IRIS_DIAGNOSTICS;
        int traceId = traceIris ? ++irisDiagnosticSequence : 0;
        if (traceIris) {
            logIrisDiagnostic("begin", traceId, mc, oldTarget, target,
                    "renderer=" + rendererSummary(renderer)
                            + " refIris=reference/iris-src-1.21.1/common/src/main/java/net/irisshaders/iris/mixin/MixinLevelRenderer.java:94");
        }
        try {
            // 1) 切输出目标到我们的离屏 TextureTarget。Iris/Sodium 的 shaderpack 管线会把
            // chunk 写入自己的 gbuffer，再由 final pass 写回 Minecraft.mainRenderTarget；
            // 因此 PIP 渲染必须让整套 Iris world pipeline 把 PIP 当成这一帧的主 target。
            if (swapMainRenderTarget) {
                targetAccessor.cocoSetMainRenderTarget(pipTarget);
            }

            // 2) 绑定写入 + viewport
            // 注意：如果取消注释 clear，会清空 PIP target 的内容，使闪烁更明显（用于调试）
            // RenderSystem.clear(16640, Minecraft.ON_OSX);
            pipTarget.bindWrite(true);
            // Iris final passes leave depth writes disabled. Vanilla LevelRenderer assumes the caller
            // enters world rendering with depth writes enabled, otherwise its depth clear is ignored.
            RenderSystem.depthMask(true);
            RenderSystem.clearDepth(1.0D);
            FogRenderer.setupNoFog();
            RenderSystem.enableCull();

            RenderSystem.viewport(0, 0, pipTarget.width, pipTarget.height);
            if (traceIris) {
                logIrisDiagnostic("after-pip-bind", traceId, mc, oldTarget, target,
                        "refIris=reference/iris-src-1.21.1/common/src/main/java/net/irisshaders/iris/mixin/state_tracking/MixinRenderTarget.java:42-48");
            }

            // 3) 设置 PIP 相机
            setupPipCamera(mc, event, target, renderCamera);

            // 4) 用我们自己的 view/projection 渲染
            float fovDeg = Config.COCO_CLIENT.pipCameraFov.get().floatValue();
            float aspect = (float) pipTarget.width / (float) pipTarget.height;
            Matrix4f projection = new Matrix4f().perspective(
                    (float) (fovDeg * Math.PI / 180.0),
                    aspect,
                    0.05F,
                    mc.gameRenderer.getDepthFar());

            Quaternionf q = renderCamera.rotation().conjugate(new Quaternionf());
            Vec3 camPos = renderCamera.getPosition();
            // 对齐原版：frustumMatrix 仅包含相机旋转（无平移）。平移由各渲染路径用 camPos 单独处理。
            Matrix4f frustumMatrix = new Matrix4f().rotation(q);

            // ★ 关键修复：设置 RenderSystem 的投影矩阵，避免使用主渲染器的投影矩阵（包含本地玩家的 FOV 修改器）
            RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);

            try {
                renderer.prepareCullFrustum(camPos, frustumMatrix, projection);
                if (traceIris) {
                    logIrisDiagnostic("before-renderLevel", traceId, mc, oldTarget, target,
                            "renderer=" + rendererSummary(renderer)
                                    + " mcRef=reference/minecraft/client/renderer/LevelRenderer.java:921");
                }

                mc.gameRenderer.lightTexture().updateLightTexture(
                        event.getPartialTick().getGameTimeDeltaPartialTick(true));

                renderer.renderLevel(event.getPartialTick(), false, renderCamera, mc.gameRenderer,
                        mc.gameRenderer.lightTexture(), frustumMatrix, projection);
                makePipTargetOpaque();
                if (traceIris) {
                    logIrisDiagnostic("after-renderLevel", traceId, mc, oldTarget, target,
                            "renderer=" + rendererSummary(renderer)
                                    + " pipSamples=" + samplePipTargetPixels()
                                    + " refIris=reference/iris-src-1.21.1/common/src/main/java/net/irisshaders/iris/pipeline/IrisRenderingPipeline.java:847-1094");
                }
            } finally {
            }

        } finally {
            // 恢复输出目标
            try {
                if (swapMainRenderTarget) {
                    targetAccessor.cocoSetMainRenderTarget(oldTarget);
                }
                oldTarget.bindWrite(true);
            } catch (Throwable ignored) {
            }

            restoreRenderState(oldRenderState);

            // 恢复主相机的 viewport
            try {
                RenderSystem.viewport(0, 0, mainViewportW, mainViewportH);
            } catch (Throwable ignored) {
            }

            // 恢复主渲染器的投影矩阵
            try {
                RenderSystem.setProjectionMatrix(oldProjectionMatrix, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
            } catch (Throwable ignored) {
            }

            if (oldMainCamera != null) {
                restoreCamera(renderCamera, oldMainCamera);
            }
            activePipCamera = pipCamera;

            if (traceIris) {
                logIrisDiagnostic("restored", traceId, mc, oldTarget, target,
                        "mcRef=reference/minecraft/client/renderer/GameRenderer.java:1277-1280");
            }
            isRenderingPip = false;
        }
    }

    private static void setupPipCamera(Minecraft mc, RenderLevelStageEvent event, Player target, Camera camera) {
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        // 使用 target 玩家作为相机实体，这样 FOV 修改器（如疾跑时的 FOV 变化）会基于目标玩家而非本地玩家。
        // detached=true 让相机处于"第三人称/分离"语义；下面会覆盖 position/rotation。
        // 这样可以避免本地玩家疾跑时导致 PIP 画面拉伸的问题。
        camera.setup(mc.level, target, true, false, partial);

        double camHeight = Config.COCO_CLIENT.pipCameraHeight.get();
        // 根据配置决定俯仰角度
        float pitch = Config.COCO_CLIENT.pipCameraPitch.get().floatValue();

        // Target position
        double tx = Mth.lerp(partial, target.xo, target.getX());
        double ty = Mth.lerp(partial, target.yo, target.getY());
        double tz = Mth.lerp(partial, target.zo, target.getZ());

        // 垂直俯瞰：相机在目标正上方
        float yaw = target.getViewYRot(partial);
        Vec3 camPos = new Vec3(
                tx,
                ty + target.getEyeHeight() + camHeight,
                tz);

        setCameraPosition(camera, camPos);
        setCameraRotation(camera, yaw, pitch, 0.0F);

    }

    private static void ensureTargetAllocated(Minecraft mc, boolean irisShaderpackEnabled) {
        int guiW = Config.COCO_CLIENT.pipWidth.get();
        int guiH = Config.COCO_CLIENT.pipHeight.get();
        if (guiW <= 0 || guiH <= 0) {
            return;
        }

        int pxW;
        int pxH;
        if (irisShaderpackEnabled) {
            // Iris sizes many shader uniforms and render targets from Minecraft.mainRenderTarget.
            // When we temporarily make the PIP target the main target, keep the same pixel size as
            // the real main framebuffer so Iris does not resize its internal pipeline every PIP pass.
            pxW = Math.max(1, mc.getWindow().getWidth());
            pxH = Math.max(1, mc.getWindow().getHeight());
        } else {
            // Vanilla/non-shader rendering can use the actual GUI size for a smaller offscreen target.
            double scale = mc.getWindow().getGuiScale();
            pxW = Math.max(1, (int) Math.round(guiW * scale));
            pxH = Math.max(1, (int) Math.round(guiH * scale));
        }

        if (pipTarget != null
                && pipTargetGuiW == guiW
                && pipTargetGuiH == guiH
                && pipTargetPixelW == pxW
                && pipTargetPixelH == pxH) {
            return;
        }

        pipTargetGuiW = guiW;
        pipTargetGuiH = guiH;
        pipTargetPixelW = pxW;
        pipTargetPixelH = pxH;

        if (pipTarget != null) {
            pipTarget.destroyBuffers();
            pipTarget = null;
        }

        pipTarget = new TextureTarget(pxW, pxH, true, Minecraft.ON_OSX);
        pipTarget.setClearColor(0.0F, 0.0F, 0.0F, 1.0F);
        pipTarget.clear(Minecraft.ON_OSX);
    }

    /**
     * 确保 PIP 专用的 LevelRenderer 已创建。
     * 使用独立的 LevelRenderer 实例可以完全避免与主渲染器的状态污染。
     */
    private static void ensurePipLevelRendererCreated(Minecraft mc) {
        if (pipLevelRenderer != null) {
            return;
        }

        try {
            // 创建一个小型的 RenderBuffers 实例（2个缓冲区，而不是 CPU 核心数）
            // 这样可以减少内存占用，因为 PIP 渲染的区块数量通常较少
            pipRenderBuffers = new RenderBuffers(2);

            // 创建独立的 LevelRenderer 实例
            // 重用 Minecraft 的 EntityRenderDispatcher 和 BlockEntityRenderDispatcher（它们是无状态的）
            pipLevelRenderer = new LevelRenderer(
                    mc,
                    mc.getEntityRenderDispatcher(),
                    mc.getBlockEntityRenderDispatcher(),
                    pipRenderBuffers);

            // 设置当前世界，这会触发 SectionRenderDispatcher 的创建
            pipLevelRenderer.setLevel(mc.level);

        } catch (Throwable e) {
            // 如果创建失败，清理并记录错误
            disposePipLevelRenderer();
            e.printStackTrace();
        }
    }

    /**
     * 清理 PIP 专用的 LevelRenderer 和相关资源。
     * 应该在世界卸载或 PIP 功能禁用时调用。
     */
    public static void disposePipLevelRenderer() {
        if (pipLevelRenderer != null) {
            try {
                // 先设置 level 为 null，这会清理 ViewArea 和 SectionRenderDispatcher
                pipLevelRenderer.setLevel(null);
                // 关闭 LevelRenderer（清理 PostChain 效果等）
                pipLevelRenderer.close();
            } catch (Throwable e) {
                e.printStackTrace();
            } finally {
                pipLevelRenderer = null;
            }
        }

        // RenderBuffers 没有显式的 close 方法，但设为 null 让 GC 回收
        pipRenderBuffers = null;
    }

    /**
     * 当世界改变时，需要更新 PIP LevelRenderer 的世界引用。
     * 应该在世界切换事件中调用。
     */
    public static void onLevelChanged(Minecraft mc) {
        if (pipLevelRenderer != null && mc.level != null) {
            try {
                pipLevelRenderer.setLevel(mc.level);
            } catch (Throwable e) {
                e.printStackTrace();
                // 如果设置失败，重新创建
                disposePipLevelRenderer();
            }
        }
    }

    public static void traceSodiumWorldSetup(String point, Object renderer, Camera camera, Object viewport) {
        if (!isRenderingPip || pipTarget == null || !IRIS_DIAGNOSTICS) {
            return;
        }

        irisSodiumWorldTraceCount++;
        if (irisSodiumWorldTraceCount > 24 && (irisSodiumWorldTraceCount % 1200) != 0) {
            return;
        }

        ManosabaMagic.LOGGER.info(
                "[CocoPIP/Iris] sodiumWorldSetup count={} point={} renderer={} visibleChunks={} chunks={} camera={} viewportObj={} gl={} viewport={} pipeline={} refSodium=javap:net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer.setupTerrain:308-418",
                irisSodiumWorldTraceCount,
                point,
                objectSummary(renderer),
                invokeNoArgIfPresent(renderer, "getVisibleChunkCount"),
                invokeNoArgIfPresent(renderer, "getChunksDebugString"),
                camera == null ? "null" : "{pos=" + vecSummary(camera.getPosition()) + ",yaw=" + camera.getYRot() + ",pitch=" + camera.getXRot() + "}",
                objectSummary(viewport),
                framebufferSummary(),
                viewportSummary(),
                irisPipelineSummary());
    }

    public static void traceSodiumWorldDrawLayer(String point, Object renderer, Object renderType,
            Object matrices, double x, double y, double z) {
        if (!isRenderingPip || pipTarget == null || !IRIS_DIAGNOSTICS) {
            return;
        }

        irisSodiumWorldTraceCount++;
        if (irisSodiumWorldTraceCount > 24 && (irisSodiumWorldTraceCount % 1200) != 0) {
            return;
        }

        ManosabaMagic.LOGGER.info(
                "[CocoPIP/Iris] sodiumWorldDrawLayer count={} point={} renderer={} visibleChunks={} chunks={} layer={} xyz=({}, {}, {}) matrices={} gl={} viewport={} currentSample={} pipSample={} refSodium=javap:net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer.drawChunkLayer:0-65",
                irisSodiumWorldTraceCount,
                point,
                objectSummary(renderer),
                invokeNoArgIfPresent(renderer, "getVisibleChunkCount"),
                invokeNoArgIfPresent(renderer, "getChunksDebugString"),
                renderType,
                x,
                y,
                z,
                objectSummary(matrices),
                framebufferSummary(),
                viewportSummary(),
                sampleCurrentDrawFramebuffer(),
                samplePipTargetPixels());
    }

    public static void traceSodiumDefaultChunkRender(String point, Object renderer, Object pass, Object renderLists,
            Object camera, Object matrices) {
        if (!isRenderingPip || pipTarget == null || !IRIS_DIAGNOSTICS) {
            return;
        }

        irisSodiumChunkRenderTraceCount++;
        if (irisSodiumChunkRenderTraceCount > 24 && (irisSodiumChunkRenderTraceCount % 1200) != 0) {
            return;
        }

        ManosabaMagic.LOGGER.info(
                "[CocoPIP/Iris] sodiumDefaultChunkRender count={} point={} renderer={} pass={} renderLists={} camera={} matrices={} activeProgram={} gl={} viewport={} currentSample={} pipSample={} refSodium=javap:net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer.render:0-223",
                irisSodiumChunkRenderTraceCount,
                point,
                objectSummary(renderer),
                pass,
                objectSummary(renderLists),
                objectSummary(camera) + cameraTransformFields(camera),
                objectSummary(matrices) + matrixDiagnostics(matrices),
                activeProgramSummary(renderer),
                framebufferSummary(),
                viewportSummary(),
                sampleCurrentDrawFramebuffer(),
                samplePipTargetPixels());
    }

    public static void traceTerrainLayer(String point, Object renderType) {
        if (!isRenderingPip || pipTarget == null || !IRIS_DIAGNOSTICS) {
            return;
        }

        irisTerrainLayerTraceCount++;
        if (irisTerrainLayerTraceCount > 24 && (irisTerrainLayerTraceCount % 1200) != 0) {
            return;
        }

        ManosabaMagic.LOGGER.info(
                "[CocoPIP/Iris] terrainLayerTrace count={} point={} layer={} current={} viewport={} currentSample={} pipSample={} refMc=reference/minecraft/client/renderer/LevelRenderer.java:1280",
                irisTerrainLayerTraceCount,
                point,
                renderType,
                framebufferSummary(),
                viewportSummary(),
                sampleCurrentDrawFramebuffer(),
                samplePipTargetPixels());
    }

    private static void makePipTargetOpaque() {
        if (pipTarget == null) {
            return;
        }

        try {
            pipTarget.bindWrite(false);
            RenderSystem.colorMask(false, false, false, true);
            RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 1.0F);
            RenderSystem.clear(GL11C.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        } finally {
            RenderSystem.colorMask(true, true, true, true);
        }
    }

    private static boolean isIrisShaderpackEnabled() {
        try {
            Class<?> irisApiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object irisApi = irisApiClass.getMethod("getInstance").invoke(null);
            Object inUse = irisApiClass.getMethod("isShaderPackInUse").invoke(irisApi);
            return inUse instanceof Boolean b && b;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void logIrisDiagnostic(String point, int traceId, Minecraft mc, RenderTarget oldTarget,
            Player target, String ref) {
        if (traceId > 12 && (traceId % 60) != 0) {
            return;
        }

        ManosabaMagic.LOGGER.info(
                "[CocoPIP/Iris] trace={} point={} target={} camera={} mainNow={} oldMain={} pip={} gl={} viewport={} projection={} pipeline={} {}",
                traceId,
                point,
                target.getGameProfile().getName(),
                cameraSummary(),
                renderTargetSummary(mc.getMainRenderTarget()),
                renderTargetSummary(oldTarget),
                renderTargetSummary(pipTarget),
                framebufferSummary(),
                viewportSummary(),
                matrixSummary(RenderSystem.getProjectionMatrix()),
                irisPipelineSummary(),
                ref);
    }

    private static String renderTargetSummary(RenderTarget target) {
        if (target == null) {
            return "null";
        }

        return target.getClass().getSimpleName()
                + "@" + Integer.toHexString(System.identityHashCode(target))
                + "{size=" + target.width + "x" + target.height
                + ",view=" + target.viewWidth + "x" + target.viewHeight
                + ",fbo=" + safeIntField(target, "frameBufferId")
                + ",color=" + safeColorTextureId(target)
                + ",depth=" + safeDepthTextureId(target)
                + "}";
    }

    private static String framebufferSummary() {
        try {
            return "{fb=" + GlStateManager._getInteger(GL30C.GL_FRAMEBUFFER_BINDING)
                    + ",draw=" + GlStateManager._getInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING)
                    + ",read=" + GlStateManager._getInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING)
                    + ",depthMask=" + depthMask()
                    + ",depthFunc=" + glEnumName(GlStateManager._getInteger(GL11C.GL_DEPTH_FUNC))
                    + ",clearDepth=" + clearDepth()
                    + "}";
        } catch (Throwable t) {
            return "{unavailable=" + t.getClass().getSimpleName() + "}";
        }
    }

    private static PipRenderState snapshotRenderState() {
        return new PipRenderState(
                depthMask(),
                GlStateManager._getInteger(GL11C.GL_DEPTH_FUNC),
                clearDepth());
    }

    private static void restoreRenderState(PipRenderState state) {
        if (state == null) {
            return;
        }
        try {
            RenderSystem.depthMask(state.depthMask());
            RenderSystem.depthFunc(state.depthFunc());
            RenderSystem.clearDepth(state.clearDepth());
        } catch (Throwable ignored) {
        }
    }

    private static boolean depthMask() {
        return GlStateManager._getInteger(GL11C.GL_DEPTH_WRITEMASK) != 0;
    }

    private static double clearDepth() {
        java.nio.DoubleBuffer buffer = BufferUtils.createDoubleBuffer(1);
        GL11C.glGetDoublev(GL11C.GL_DEPTH_CLEAR_VALUE, buffer);
        return buffer.get(0);
    }

    private static String samplePipTargetPixels() {
        if (pipTarget == null) {
            return "null";
        }

        int previousRead = 0;
        try {
            previousRead = GlStateManager._getInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
            int fbo = safeIntField(pipTarget, "frameBufferId");
            GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, fbo);
            return "{center=" + sampleReadPixel(pipTarget.width / 2, pipTarget.height / 2)
                    + ",quarter=" + sampleReadPixel(pipTarget.width / 4, pipTarget.height / 4)
                    + ",nearOrigin=" + sampleReadPixel(Math.max(0, pipTarget.width / 8), Math.max(0, pipTarget.height / 8))
                    + "}";
        } catch (Throwable t) {
            return "{unavailable=" + t.getClass().getSimpleName() + "}";
        } finally {
            try {
                GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, previousRead);
            } catch (Throwable ignored) {
            }
        }
    }

    private static String sampleCurrentDrawFramebuffer() {
        int previousRead = 0;
        int previousReadBuffer = 0;
        try {
            previousRead = GlStateManager._getInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
            previousReadBuffer = GlStateManager._getInteger(GL11C.GL_READ_BUFFER);
            int draw = GlStateManager._getInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
            GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, draw);
            int[] viewport = new int[4];
            GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
            int centerX = Math.max(0, viewport[0] + viewport[2] / 2);
            int centerY = Math.max(0, viewport[1] + viewport[3] / 2);
            int quarterX = Math.max(0, viewport[0] + viewport[2] / 4);
            int quarterY = Math.max(0, viewport[1] + viewport[3] / 4);
            int threeQuarterX = Math.max(0, viewport[0] + (viewport[2] * 3) / 4);
            int threeQuarterY = Math.max(0, viewport[1] + (viewport[3] * 3) / 4);
            int nearBottomX = Math.max(0, viewport[0] + viewport[2] / 2);
            int nearBottomY = Math.max(0, viewport[1] + viewport[3] / 8);
            int nearTopX = Math.max(0, viewport[0] + viewport[2] / 2);
            int nearTopY = Math.max(0, viewport[1] + (viewport[3] * 7) / 8);
            return "{draw=" + draw
                    + ",program=" + GlStateManager._getInteger(GL20C.GL_CURRENT_PROGRAM)
                    + ",drawBuffers=" + drawBuffersSummary()
                    + ",center=" + sampleReadPixel(centerX, centerY)
                    + ",quarter=" + sampleReadPixel(quarterX, quarterY)
                    + ",threeQuarter=" + sampleReadPixel(threeQuarterX, threeQuarterY)
                    + ",nearBottom=" + sampleReadPixel(nearBottomX, nearBottomY)
                    + ",nearTop=" + sampleReadPixel(nearTopX, nearTopY)
                    + ",attachments=" + sampleColorAttachments(centerX, centerY)
                    + ",depth=" + sampleReadDepth(centerX, centerY)
                    + "}";
        } catch (Throwable t) {
            return "{unavailable=" + t.getClass().getSimpleName() + "}";
        } finally {
            try {
                GL11C.glReadBuffer(previousReadBuffer);
                GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, previousRead);
            } catch (Throwable ignored) {
            }
        }
    }

    private static String sampleReadPixel(int x, int y) {
        java.nio.ByteBuffer buffer = BufferUtils.createByteBuffer(4);
        GL11C.glReadPixels(x, y, 1, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buffer);
        return "("
                + (buffer.get(0) & 0xFF) + ","
                + (buffer.get(1) & 0xFF) + ","
                + (buffer.get(2) & 0xFF) + ","
                + (buffer.get(3) & 0xFF) + ")";
    }

    private static String sampleReadDepth(int x, int y) {
        java.nio.FloatBuffer buffer = BufferUtils.createFloatBuffer(1);
        GL11C.glReadPixels(x, y, 1, 1, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, buffer);
        return Float.toString(buffer.get(0));
    }

    private static String sampleColorAttachments(int x, int y) {
        StringBuilder builder = new StringBuilder("{");
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                builder.append(",");
            }
            try {
                int attachment = GL30C.GL_COLOR_ATTACHMENT0 + i;
                int type = GL30C.glGetFramebufferAttachmentParameteri(
                        GL30C.GL_READ_FRAMEBUFFER,
                        attachment,
                        GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
                if (type == GL11C.GL_NONE) {
                    builder.append("c").append(i).append("=unbound");
                } else {
                    GL11C.glReadBuffer(attachment);
                    builder.append("c").append(i).append("=").append(sampleReadPixel(x, y));
                }
            } catch (Throwable t) {
                builder.append("c").append(i).append("=").append(t.getClass().getSimpleName());
            }
        }
        builder.append("}");
        return builder.toString();
    }

    private static String drawBuffersSummary() {
        StringBuilder builder = new StringBuilder("{");
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                builder.append(",");
            }
            builder.append("b").append(i).append("=")
                    .append(glEnumName(GlStateManager._getInteger(GL20C.GL_DRAW_BUFFER0 + i)));
        }
        builder.append("}");
        return builder.toString();
    }

    private static String glEnumName(int value) {
        if (value == GL11C.GL_NONE) {
            return "NONE";
        }
        if (value >= GL30C.GL_COLOR_ATTACHMENT0 && value <= GL30C.GL_COLOR_ATTACHMENT15) {
            return "COLOR_ATTACHMENT" + (value - GL30C.GL_COLOR_ATTACHMENT0);
        }
        return Integer.toString(value);
    }

    private static String viewportSummary() {
        try {
            int[] viewport = new int[4];
            GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
            return "{x=" + viewport[0] + ",y=" + viewport[1] + ",w=" + viewport[2] + ",h=" + viewport[3] + "}";
        } catch (Throwable t) {
            return "{unavailable=" + t.getClass().getSimpleName() + "}";
        }
    }

    private static String irisPipelineSummary() {
        try {
            Class<?> irisClass = Class.forName("net.irisshaders.iris.Iris");
            Object manager = irisClass.getMethod("getPipelineManager").invoke(null);
            Object pipeline = manager.getClass().getMethod("getPipelineNullable").invoke(manager);
            if (pipeline == null) {
                return "null";
            }

            return pipeline.getClass().getName()
                    + "@" + Integer.toHexString(System.identityHashCode(pipeline))
                    + "{phase=" + invokeNoArg(pipeline, "getPhase")
                    + ",override=" + invokeNoArgIfPresent(pipeline, "shouldOverrideShaders")
                    + ",isRenderingWorld=" + fieldValueIfPresent(pipeline, "isRenderingWorld")
                    + ",isMainBound=" + fieldValueIfPresent(pipeline, "isMainBound")
                    + ",isBeforeTranslucent=" + fieldValueIfPresent(pipeline, "isBeforeTranslucent")
                    + ",renderTargets=" + irisRenderTargetsSummary(pipeline)
                    + "}";
        } catch (Throwable t) {
            return "unavailable:" + t.getClass().getSimpleName();
        }
    }

    private static String irisRenderTargetsSummary(Object pipeline) {
        try {
            Field field = findField(pipeline.getClass(), "renderTargets");
            if (field == null) {
                return "absent";
            }
            field.setAccessible(true);
            Object renderTargets = field.get(pipeline);
            if (renderTargets == null) {
                return "null";
            }
            return renderTargets.getClass().getSimpleName()
                    + "@" + Integer.toHexString(System.identityHashCode(renderTargets))
                    + "{cachedSize=" + fieldValueIfPresent(renderTargets, "cachedWidth")
                    + "x" + fieldValueIfPresent(renderTargets, "cachedHeight")
                    + ",depthTexture=" + fieldValueIfPresent(renderTargets, "currentDepthTexture")
                    + ",depthVersion=" + fieldValueIfPresent(renderTargets, "cachedDepthBufferVersion")
                    + ",fullClearRequired=" + fieldValueIfPresent(renderTargets, "fullClearRequired")
                    + "}";
        } catch (Throwable t) {
            return "unavailable:" + t.getClass().getSimpleName();
        }
    }

    private static Object invokeNoArg(Object target, String methodName) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName);
        method.setAccessible(true);
        return method.invoke(target);
    }

    private static Object invokeNoArgIfPresent(Object target, String methodName) {
        try {
            return invokeNoArg(target, methodName);
        } catch (Throwable t) {
            return "absent:" + t.getClass().getSimpleName();
        }
    }

    private static Object fieldValueIfPresent(Object target, String fieldName) {
        try {
            Field field = findField(target.getClass(), fieldName);
            if (field == null) {
                return "absent";
            }
            field.setAccessible(true);
            return field.get(target);
        } catch (Throwable t) {
            return "unavailable:" + t.getClass().getSimpleName();
        }
    }

    private static Field findField(Class<?> type, String fieldName) {
        Class<?> cursor = type;
        while (cursor != null) {
            try {
                return cursor.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                cursor = cursor.getSuperclass();
            }
        }
        return null;
    }

    private static int safeIntField(Object target, String fieldName) {
        Object value = fieldValueIfPresent(target, fieldName);
        return value instanceof Number number ? number.intValue() : -1;
    }

    private static int safeColorTextureId(RenderTarget target) {
        try {
            return target.getColorTextureId();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int safeDepthTextureId(RenderTarget target) {
        try {
            return target.getDepthTextureId();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static String vecSummary(Vec3 vec) {
        return "(" + vec.x + "," + vec.y + "," + vec.z + ")";
    }

    private static String cameraSummary() {
        Camera camera = activePipCamera == null ? pipCamera : activePipCamera;
        return "{pos=" + vecSummary(camera.getPosition())
                + ",yaw=" + camera.getYRot()
                + ",pitch=" + camera.getXRot()
                + ",look=" + camera.getLookVector()
                + "}";
    }

    private record CameraSnapshot(boolean initialized, Object level, Entity entity, Vec3 position, float xRot,
            float yRot, float roll, boolean detached, float eyeHeight, float eyeHeightOld, float partialTickTime) {
    }

    private record PipRenderState(boolean depthMask, int depthFunc, double clearDepth) {
    }

    private static CameraSnapshot snapshotCamera(Camera camera) {
        return new CameraSnapshot(
                booleanField(camera, "initialized"),
                fieldValueRaw(camera, "level"),
                fieldValueRaw(camera, "entity") instanceof Entity entity ? entity : null,
                camera.getPosition(),
                camera.getXRot(),
                camera.getYRot(),
                camera.getRoll(),
                booleanField(camera, "detached"),
                floatField(camera, "eyeHeight"),
                floatField(camera, "eyeHeightOld"),
                camera.getPartialTickTime());
    }

    private static void restoreCamera(Camera camera, CameraSnapshot snapshot) {
        setFieldRaw(camera, "level", snapshot.level());
        setFieldRaw(camera, "entity", snapshot.entity());
        setFieldRaw(camera, "detached", snapshot.detached());
        setFieldRaw(camera, "eyeHeight", snapshot.eyeHeight());
        setFieldRaw(camera, "eyeHeightOld", snapshot.eyeHeightOld());
        setFieldRaw(camera, "partialTickTime", snapshot.partialTickTime());
        setCameraPosition(camera, snapshot.position());
        setCameraRotation(camera, snapshot.yRot(), snapshot.xRot(), snapshot.roll());
        setFieldRaw(camera, "initialized", snapshot.initialized());
    }

    private static void setCameraPosition(Camera camera, Vec3 pos) {
        try {
            Method method = Camera.class.getDeclaredMethod("setPosition", Vec3.class);
            method.setAccessible(true);
            method.invoke(camera, pos);
        } catch (Throwable t) {
            throw new IllegalStateException("Unable to set camera position for Coco PIP", t);
        }
    }

    private static void setCameraRotation(Camera camera, float yaw, float pitch, float roll) {
        try {
            Method method = Camera.class.getDeclaredMethod("setRotation", float.class, float.class, float.class);
            method.setAccessible(true);
            method.invoke(camera, yaw, pitch, roll);
        } catch (Throwable t) {
            throw new IllegalStateException("Unable to set camera rotation for Coco PIP", t);
        }
    }

    private static Object fieldValueRaw(Object target, String fieldName) {
        try {
            Field field = findField(target.getClass(), fieldName);
            if (field == null) {
                return null;
            }
            field.setAccessible(true);
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean booleanField(Object target, String fieldName) {
        Object value = fieldValueRaw(target, fieldName);
        return value instanceof Boolean b && b;
    }

    private static float floatField(Object target, String fieldName) {
        Object value = fieldValueRaw(target, fieldName);
        return value instanceof Number n ? n.floatValue() : 0.0F;
    }

    private static void setFieldRaw(Object target, String fieldName, Object value) {
        try {
            Field field = findField(target.getClass(), fieldName);
            if (field == null) {
                return;
            }
            field.setAccessible(true);
            field.set(target, value);
        } catch (Throwable ignored) {
        }
    }

    private static String matrixSummary(Matrix4f matrix) {
        return "{m00=" + matrix.m00() + ",m11=" + matrix.m11() + ",m22=" + matrix.m22() + ",m33=" + matrix.m33() + "}";
    }

    private static String matrixDiagnostics(Object matrices) {
        if (matrices == null) {
            return "";
        }
        try {
            Object projectionObject = invokeNoArg(matrices, "projection");
            Object modelViewObject = invokeNoArg(matrices, "modelView");
            if (!(projectionObject instanceof Matrix4fc projection) || !(modelViewObject instanceof Matrix4fc modelView)) {
                return "{projection=" + objectSummary(projectionObject) + ",modelView=" + objectSummary(modelViewObject) + "}";
            }

            Camera camera = activePipCamera == null ? pipCamera : activePipCamera;
            Vec3 camPos = camera.getPosition();
            Vec3 look = new Vec3(camera.getLookVector());
            Vec3 lookPoint = camPos.add(look.scale(8.0D));
            Vec3 belowPoint = new Vec3(camPos.x, camPos.y - 6.0D, camPos.z);
            Vec3 targetFeet = camera.getEntity() == null ? belowPoint : camera.getEntity().position();
            Vec3 targetCenter = targetFeet.add(0.0D, 0.5D, 0.0D);

            return "{projection=" + matrixSummary(projection)
                    + ",modelView=" + matrixSummary(modelView)
                    + ",clipLook8=" + clipSummary(projection, modelView, lookPoint, camPos)
                    + ",clipBelow6=" + clipSummary(projection, modelView, belowPoint, camPos)
                    + ",clipTargetCenter=" + clipSummary(projection, modelView, targetCenter, camPos)
                    + "}";
        } catch (Throwable t) {
            return "{matrixDiagUnavailable=" + t.getClass().getSimpleName() + "}";
        }
    }

    private static String matrixSummary(Matrix4fc matrix) {
        return "{m00=" + matrix.m00() + ",m11=" + matrix.m11() + ",m22=" + matrix.m22() + ",m33=" + matrix.m33() + "}";
    }

    private static String clipSummary(Matrix4fc projection, Matrix4fc modelView, Vec3 worldPoint, Vec3 camPos) {
        Vector4f clip = new Vector4f(
                (float) (worldPoint.x - camPos.x),
                (float) (worldPoint.y - camPos.y),
                (float) (worldPoint.z - camPos.z),
                1.0F);
        modelView.transform(clip);
        projection.transform(clip);
        float w = clip.w();
        if (Math.abs(w) < 1.0E-6F) {
            return "{world=" + vecSummary(worldPoint) + ",clip=(" + clip.x() + "," + clip.y() + "," + clip.z() + "," + w + "),ndc=inf}";
        }
        float ndcX = clip.x() / w;
        float ndcY = clip.y() / w;
        float ndcZ = clip.z() / w;
        return "{world=" + vecSummary(worldPoint)
                + ",ndc=(" + ndcX + "," + ndcY + "," + ndcZ + ")"
                + ",inside=" + (ndcX >= -1.0F && ndcX <= 1.0F && ndcY >= -1.0F && ndcY <= 1.0F && ndcZ >= -1.0F && ndcZ <= 1.0F)
                + "}";
    }

    private static String rendererSummary(LevelRenderer renderer) {
        if (renderer == null) {
            return "null";
        }
        return renderer.getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(renderer));
    }

    private static String objectSummary(Object object) {
        if (object == null) {
            return "null";
        }
        return object.getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(object));
    }

    private static String activeProgramSummary(Object renderer) {
        Object program = fieldValueRaw(renderer, "activeProgram");
        if (program == null) {
            return "null";
        }
        Object shaderInterface = invokeNoArgIfPresent(program, "getInterface");
        return objectSummary(program)
                + "{interface=" + objectSummary(shaderInterface)
                + ",pipeline=" + irisPipelineSummary()
                + "}";
    }

    private static String cameraTransformFields(Object camera) {
        if (camera == null) {
            return "";
        }
        String className = camera.getClass().getName();
        if (!className.equals("net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform")) {
            return "";
        }
        return "{int=(" + fieldValueIfPresent(camera, "intX")
                + "," + fieldValueIfPresent(camera, "intY")
                + "," + fieldValueIfPresent(camera, "intZ")
                + "),frac=(" + fieldValueIfPresent(camera, "fracX")
                + "," + fieldValueIfPresent(camera, "fracY")
                + "," + fieldValueIfPresent(camera, "fracZ")
                + ")}";
    }
}
