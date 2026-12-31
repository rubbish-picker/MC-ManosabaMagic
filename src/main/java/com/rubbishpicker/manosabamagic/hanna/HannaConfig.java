package com.rubbishpicker.manosabamagic.hanna;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuration for Hanna character features.
 * Includes floating speed, duration, and cooldown parameters.
 */
public final class HannaConfig {
    private HannaConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".hanna.";

    // Server-side configuration
    public static class Server {
        public final ModConfigSpec.DoubleValue floatUpSpeed;
        public final ModConfigSpec.IntValue maxFloatDurationTicks;
        public final ModConfigSpec.DoubleValue horizontalSpeedMultiplier;
        public final ModConfigSpec.IntValue hairBlockBindTicks;
        public final ModConfigSpec.IntValue hairEntityBindTicks;
        public final ModConfigSpec.IntValue hairEntityStillTicks;
        public final ModConfigSpec.DoubleValue hairEntityStillHorizontalTolerance;
        public final ModConfigSpec.IntValue hairBindLookGraceTicks;
        public final ModConfigSpec.IntValue hairBindCostTicks;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("hanna");

            floatUpSpeed = builder
                    .comment("向上漂浮速度（方块/tick）")
                    .translation(I18N_PREFIX + "floatUpSpeed")
                    .defineInRange("floatUpSpeed", 0.15D, 0.01D, 1.0D);

            maxFloatDurationTicks = builder
                    .comment("最大漂浮持续时间（tick，20 tick = 1秒）")
                    .translation(I18N_PREFIX + "maxFloatDurationTicks")
                    .defineInRange("maxFloatDurationTicks", 100, 20, 600);

            horizontalSpeedMultiplier = builder
                    .comment("漂浮时水平移动速度倍数")
                    .translation(I18N_PREFIX + "horizontalSpeedMultiplier")
                    .defineInRange("horizontalSpeedMultiplier", 0.8D, 0.1D, 2.0D);

            hairBlockBindTicks = builder
                    .comment("头发绑定方块耗时（tick，20 tick = 1秒）")
                    .translation(I18N_PREFIX + "hairBlockBindTicks")
                    .defineInRange("hairBlockBindTicks", 20, 1, 20 * 30);

            hairEntityBindTicks = builder
                    .comment("头发绑定实体耗时（tick，20 tick = 1秒）")
                    .translation(I18N_PREFIX + "hairEntityBindTicks")
                    .defineInRange("hairEntityBindTicks", 20 * 5, 1, 20 * 30);

            hairEntityStillTicks = builder
                    .comment("绑定实体开始阶段要求目标基本静止的时长（tick）")
                    .translation(I18N_PREFIX + "hairEntityStillTicks")
                    .defineInRange("hairEntityStillTicks", 20 * 3, 0, 20 * 30);

            hairEntityStillHorizontalTolerance = builder
                    .comment("绑定实体静止阶段允许的水平总位移（格）")
                    .translation(I18N_PREFIX + "hairEntityStillHorizontalTolerance")
                    .defineInRange("hairEntityStillHorizontalTolerance", 0.3D, 0.0D, 4.0D);

            hairBindLookGraceTicks = builder
                    .comment("绑定期间准星离开目标后允许持续的 tick 数")
                    .translation(I18N_PREFIX + "hairBindLookGraceTicks")
                    .defineInRange("hairBindLookGraceTicks", 8, 0, 20 * 5);

            hairBindCostTicks = builder
                    .comment("每次成功绑定消耗的 Hanna 漂浮资源 tick 数")
                    .translation(I18N_PREFIX + "hairBindCostTicks")
                    .defineInRange("hairBindCostTicks", 20, 0, 20 * 30);

            builder.pop();
        }
    }
}
