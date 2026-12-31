package com.rubbishpicker.manosabamagic.coco;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuration for Coco character features.
 * Includes sight scanning (server-side) and PIP rendering (client-side) settings.
 */
public final class CocoConfig {
    private CocoConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".coco.";

    // Server-side configuration
    public static class Server {
        public final ModConfigSpec.IntValue scanIntervalTicks;
        public final ModConfigSpec.DoubleValue range;
        public final ModConfigSpec.DoubleValue fovDegrees;
        public final ModConfigSpec.BooleanValue includeSpectatorAsWatcher;
        public final ModConfigSpec.BooleanValue requireLineOfSight;
        public final ModConfigSpec.IntValue maxWatchersPerCoco;
        public final ModConfigSpec.IntValue timelineDiffRadius;
        public final ModConfigSpec.IntValue timelineDiffMaxEntries;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("coco");

            scanIntervalTicks = builder
                    .comment("多久扫描一次'谁正在看 COCO 玩家'（单位：tick）")
                    .translation(I18N_PREFIX + "scanIntervalTicks")
                    .defineInRange("scanIntervalTicks", 20, 1, 20 * 60);

            range = builder
                    .comment("Seen(B->A) 判定的最大距离")
                    .translation(I18N_PREFIX + "range")
                    .defineInRange("range", 64.0D, 1.0D, 512.0D);

            fovDegrees = builder
                    .comment("Seen(B->A) 判定使用的水平视野角度（度）")
                    .translation(I18N_PREFIX + "fovDegrees")
                    .defineInRange("fovDegrees", 90.0D, 1.0D, 360.0D);

            includeSpectatorAsWatcher = builder
                    .comment("旁观者模式玩家是否也算作观察者 B")
                    .translation(I18N_PREFIX + "includeSpectatorAsWatcher")
                    .define("includeSpectatorAsWatcher", false);

            requireLineOfSight = builder
                    .comment("是否要求视线无遮挡（方块遮挡会导致 Seen 判定失败）")
                    .translation(I18N_PREFIX + "requireLineOfSight")
                    .define("requireLineOfSight", true);

            maxWatchersPerCoco = builder
                    .comment("每个 COCO 玩家同步到客户端的观察者数量上限（防御性限制）")
                    .translation(I18N_PREFIX + "maxWatchersPerCoco")
                    .defineInRange("maxWatchersPerCoco", 64, 0, 512);

            timelineDiffRadius = builder
                    .comment("魔女化 COCO 查看时间线方块差异时，以玩家为中心同步的半径")
                    .translation(I18N_PREFIX + "timelineDiffRadius")
                    .defineInRange("timelineDiffRadius", 32, 1, 256);

            timelineDiffMaxEntries = builder
                    .comment("魔女化 COCO 单次时间线方块差异最多同步的方块数")
                    .translation(I18N_PREFIX + "timelineDiffMaxEntries")
                    .defineInRange("timelineDiffMaxEntries", 256, 1, 4096);

            builder.pop();
        }
    }

    // Client-side configuration
    public static class Client {
        public final ModConfigSpec.IntValue pipWidth;
        public final ModConfigSpec.IntValue pipHeight;
        public final ModConfigSpec.EnumValue<PipAnchor> pipAnchor;
        public final ModConfigSpec.IntValue pipOffsetX;
        public final ModConfigSpec.IntValue pipOffsetY;
        public final ModConfigSpec.BooleanValue pipAvoidEyeIcon;
        public final ModConfigSpec.DoubleValue pipCameraHeight;
        public final ModConfigSpec.DoubleValue pipCameraPitch;
        public final ModConfigSpec.DoubleValue pipCameraFov;
        public final ModConfigSpec.DoubleValue pipBrightness;
        public final ModConfigSpec.BooleanValue closePipIfTargetNotWatching;

        public Client(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("coco");

            pipWidth = builder
                    .comment("小窗宽度（像素）")
                    .translation(I18N_PREFIX + "pipWidth")
                    .defineInRange("pipWidth", 160, 64, 1024);

            pipHeight = builder
                    .comment("小窗高度（像素）")
                    .translation(I18N_PREFIX + "pipHeight")
                    .defineInRange("pipHeight", 96, 64, 1024);

            pipAnchor = builder
                    .comment("小窗在屏幕上的锚点位置")
                    .translation(I18N_PREFIX + "pipAnchor")
                    .defineEnum("pipAnchor", PipAnchor.TOP_RIGHT);

            pipOffsetX = builder
                    .comment("小窗 X 偏移（像素，正数=向右）")
                    .translation(I18N_PREFIX + "pipOffsetX")
                    .defineInRange("pipOffsetX", -6, -4096, 4096);

            pipOffsetY = builder
                    .comment("小窗 Y 偏移（像素，正数=向下）")
                    .translation(I18N_PREFIX + "pipOffsetY")
                    .defineInRange("pipOffsetY", 6, -4096, 4096);

            pipAvoidEyeIcon = builder
                    .comment("若锚点在右上角附近，自动下移以避免遮挡眼睛图标")
                    .translation(I18N_PREFIX + "pipAvoidEyeIcon")
                    .define("pipAvoidEyeIcon", true);

            pipCameraHeight = builder
                    .comment("俯视相机离目标的高度（方块）")
                    .translation(I18N_PREFIX + "pipCameraHeight")
                    .defineInRange("pipCameraHeight", 4.0D, 0.5D, 256.0D);

            pipCameraPitch = builder
                    .comment("俯视相机俯仰角（度，90=正下）")
                    .translation(I18N_PREFIX + "pipCameraPitch")
                    .defineInRange("pipCameraPitch", 90.0D, 20.0D, 90.0D);

            pipCameraFov = builder
                    .comment("小窗相机 FOV（度）")
                    .translation(I18N_PREFIX + "pipCameraFov")
                    .defineInRange("pipCameraFov", 90.0D, 20.0D, 140.0D);

            pipBrightness = builder
                    .comment("GUI 上绘制小窗时的亮度倍率（类似伽马补偿）")
                    .translation(I18N_PREFIX + "pipBrightness")
                    .defineInRange("pipBrightness", 1.25D, 0.2D, 3.0D);

            closePipIfTargetNotWatching = builder
                    .comment("若选中的目标不再观看，则关闭小窗")
                    .translation(I18N_PREFIX + "closePipIfTargetNotWatching")
                    .define("closePipIfTargetNotWatching", true);

            builder.pop();
        }
    }

    public enum PipAnchor {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }
}
