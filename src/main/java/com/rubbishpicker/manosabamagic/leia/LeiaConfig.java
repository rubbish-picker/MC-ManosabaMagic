package com.rubbishpicker.manosabamagic.leia;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuration for Leia's gaze guidance abilities.
 */
public final class LeiaConfig {
    private LeiaConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".leia.";

    public static class Server {
        public final ModConfigSpec.IntValue longPressThresholdTicks;
        public final ModConfigSpec.DoubleValue singleRange;
        public final ModConfigSpec.IntValue singleDurationTicks;
        public final ModConfigSpec.DoubleValue singlePullStrength;

        public final ModConfigSpec.DoubleValue aoeRadius;
        public final ModConfigSpec.DoubleValue aoePullStrength;

        public final ModConfigSpec.IntValue singleCooldownTicks;
        public final ModConfigSpec.IntValue aoeCooldownTicks;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("leia");

            longPressThresholdTicks = builder
                    .comment("长按判定阈值（tick）")
                    .translation(I18N_PREFIX + "longPressThresholdTicks")
                    .defineInRange("longPressThresholdTicks", 20, 5, 20 * 5);

            singleRange = builder
                    .comment("短按单体施法距离")
                    .translation(I18N_PREFIX + "singleRange")
                    .defineInRange("singleRange", 12.0D, 2.0D, 64.0D);

            singleDurationTicks = builder
                    .comment("短按单体持续时间（tick）")
                    .translation(I18N_PREFIX + "singleDurationTicks")
                    .defineInRange("singleDurationTicks", 100, 5, 20 * 20);

            singlePullStrength = builder
                    .comment("短按镜头牵引强度（0~1）")
                    .translation(I18N_PREFIX + "singlePullStrength")
                    .defineInRange("singlePullStrength", 0.45D, 0.01D, 1.0D);

            aoeRadius = builder
                    .comment("长按群体半径")
                    .translation(I18N_PREFIX + "aoeRadius")
                    .defineInRange("aoeRadius", 10.0D, 2.0D, 64.0D);

            aoePullStrength = builder
                    .comment("长按镜头牵引强度（0~1）")
                    .translation(I18N_PREFIX + "aoePullStrength")
                    .defineInRange("aoePullStrength", 0.22D, 0.01D, 1.0D);

            singleCooldownTicks = builder
                    .comment("短按冷却（tick）")
                    .translation(I18N_PREFIX + "singleCooldownTicks")
                    .defineInRange("singleCooldownTicks", 20 * 4, 0, 20 * 60);

            aoeCooldownTicks = builder
                    .comment("长按冷却（tick）")
                    .translation(I18N_PREFIX + "aoeCooldownTicks")
                    .defineInRange("aoeCooldownTicks", 20 * 12, 0, 20 * 60);

            builder.pop();
        }
    }
}
