package com.rubbishpicker.manosabamagic.alisa;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuration for Alisa's fire abilities.
 */
public final class AlisaConfig {
    private AlisaConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".alisa.";
    private static final int STAGE_COUNT = 6;

    public static class Server {
        public final ModConfigSpec.DoubleValue igniteRange;
        public final ModConfigSpec.IntValue igniteSeconds;
        public final ModConfigSpec.IntValue igniteCooldownTicks;

        public final ModConfigSpec.IntValue blastChargeTicks;
        public final ModConfigSpec.IntValue blastUnlockStage;
        public final ModConfigSpec.DoubleValue blastRange;
        public final ModConfigSpec.DoubleValue blastStrength;
        public final ModConfigSpec.DoubleValue blastExplosionRangeMul;
        public final ModConfigSpec.DoubleValue blastDamage;
        public final ModConfigSpec.DoubleValue blastRadius;
        public final ModConfigSpec.DoubleValue blastFlameRadius;
        public final ModConfigSpec.IntValue blastFireSeconds;
        public final ModConfigSpec.IntValue blastCooldownTicks;
        public final ModConfigSpec.BooleanValue blastBreakBlocks;
        private final ModConfigSpec.DoubleValue[] stageRangeMul = new ModConfigSpec.DoubleValue[STAGE_COUNT];
        private final ModConfigSpec.DoubleValue[] stageChargeMul = new ModConfigSpec.DoubleValue[STAGE_COUNT];
        private final ModConfigSpec.DoubleValue[] stageBlastFlameRangeMul = new ModConfigSpec.DoubleValue[STAGE_COUNT];
        private final ModConfigSpec.DoubleValue[] stageBlastExplosionRangeMul = new ModConfigSpec.DoubleValue[STAGE_COUNT];
        private final ModConfigSpec.DoubleValue[] stageDamageMul = new ModConfigSpec.DoubleValue[STAGE_COUNT];
        private final ModConfigSpec.DoubleValue[] stageCooldownMul = new ModConfigSpec.DoubleValue[STAGE_COUNT];
        private final ModConfigSpec.DoubleValue[] stageLowHpBonusMax = new ModConfigSpec.DoubleValue[STAGE_COUNT];
        private final ModConfigSpec.IntValue[] stageNoHurtGraceTicks = new ModConfigSpec.IntValue[STAGE_COUNT];
        private final ModConfigSpec.IntValue[] stageNoHurtFadeTicks = new ModConfigSpec.IntValue[STAGE_COUNT];
        private final ModConfigSpec.DoubleValue[] stageNoHurtMinMul = new ModConfigSpec.DoubleValue[STAGE_COUNT];

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("alisa");

            igniteRange = builder
                    .comment("点火的最远施法距离（格）")
                    .translation(I18N_PREFIX + "igniteRange")
                    .defineInRange("igniteRange", 6.0D, 1.0D, 24.0D);

            igniteSeconds = builder
                    .comment("点火命中后目标燃烧秒数")
                    .translation(I18N_PREFIX + "igniteSeconds")
                    .defineInRange("igniteSeconds", 4, 1, 30);

            igniteCooldownTicks = builder
                    .comment("点火冷却（tick）")
                    .translation(I18N_PREFIX + "igniteCooldownTicks")
                    .defineInRange("igniteCooldownTicks", 20, 0, 20 * 30);

            blastChargeTicks = builder
                    .comment("爆燃判定所需长按时长（tick）")
                    .translation(I18N_PREFIX + "blastChargeTicks")
                    .defineInRange("blastChargeTicks", 24, 5, 20 * 10);

            blastUnlockStage = builder
                    .comment("解锁爆燃所需最低魔女化阶段（0-5）")
                    .translation(I18N_PREFIX + "blastUnlockStage")
                    .defineInRange("blastUnlockStage", 2, 0, 5);

            blastRange = builder
                    .comment("爆燃最远施法距离（格）")
                    .translation(I18N_PREFIX + "blastRange")
                    .defineInRange("blastRange", 18.0D, 2.0D, 64.0D);

            blastStrength = builder
                    .comment("爆炸强度（视觉与冲击）")
                    .translation(I18N_PREFIX + "blastStrength")
                    .defineInRange("blastStrength", 2.5D, 0.2D, 12.0D);

            blastExplosionRangeMul = builder
                    .comment("爆炸范围倍率（影响爆炸冲击半径）")
                    .translation(I18N_PREFIX + "blastExplosionRangeMul")
                    .defineInRange("blastExplosionRangeMul", 1.00D, 0.10D, 5.00D);

            blastDamage = builder
                    .comment("爆燃中心最大伤害")
                    .translation(I18N_PREFIX + "blastDamage")
                    .defineInRange("blastDamage", 10.0D, 0.0D, 100.0D);

            blastRadius = builder
                    .comment("爆燃伤害半径（格）")
                    .translation(I18N_PREFIX + "blastRadius")
                    .defineInRange("blastRadius", 4.5D, 1.0D, 20.0D);

            blastFlameRadius = builder
                    .comment("爆燃点火范围半径（格）")
                    .translation(I18N_PREFIX + "blastFlameRadius")
                    .defineInRange("blastFlameRadius", 4.5D, 0.0D, 24.0D);

            blastFireSeconds = builder
                    .comment("爆燃附加点燃秒数")
                    .translation(I18N_PREFIX + "blastFireSeconds")
                    .defineInRange("blastFireSeconds", 6, 0, 30);

            blastCooldownTicks = builder
                    .comment("爆燃冷却（tick）")
                    .translation(I18N_PREFIX + "blastCooldownTicks")
                    .defineInRange("blastCooldownTicks", 20 * 5, 0, 20 * 60);

            blastBreakBlocks = builder
                    .comment("爆燃是否可破坏方块")
                    .translation(I18N_PREFIX + "blastBreakBlocks")
                    .define("blastBreakBlocks", true);

            final double[] defaultRangeMul = { 0.85D, 0.95D, 1.00D, 1.10D, 1.20D, 1.35D };
            final double[] defaultChargeMul = { 1.20D, 1.10D, 1.00D, 0.90D, 0.80D, 0.70D };
            final double[] defaultBlastFlameRangeMul = { 0.90D, 0.95D, 1.00D, 1.10D, 1.20D, 1.35D };
            final double[] defaultBlastExplosionRangeMul = { 0.90D, 0.95D, 1.00D, 1.10D, 1.20D, 1.35D };
            final double[] defaultDamageMul = { 0.75D, 0.90D, 1.00D, 1.20D, 1.45D, 1.80D };
            final double[] defaultCooldownMul = { 1.25D, 1.10D, 1.00D, 0.90D, 0.80D, 0.70D };
            final double[] defaultLowHpBonusMax = { 0.10D, 0.18D, 0.30D, 0.45D, 0.65D, 0.90D };
            final int[] defaultNoHurtGraceTicks = { 20 * 16, 20 * 14, 20 * 12, 20 * 10, 20 * 8, 20 * 6 };
            final int[] defaultNoHurtFadeTicks = { 20 * 20, 20 * 18, 20 * 16, 20 * 14, 20 * 12, 20 * 10 };
            final double[] defaultNoHurtMinMul = { 0.65D, 0.68D, 0.70D, 0.72D, 0.75D, 0.78D };

            for (int stage = 0; stage < STAGE_COUNT; stage++) {
                stageRangeMul[stage] = builder
                        .comment("阶段 " + stage + "：施法距离倍率")
                        .translation(I18N_PREFIX + "stage" + stage + ".rangeMul")
                        .defineInRange("stage" + stage + "RangeMul", defaultRangeMul[stage], 0.10D, 4.00D);

                stageChargeMul[stage] = builder
                        .comment("阶段 " + stage + "：蓄力时间倍率")
                        .translation(I18N_PREFIX + "stage" + stage + ".chargeMul")
                        .defineInRange("stage" + stage + "ChargeMul", defaultChargeMul[stage], 0.10D, 4.00D);

                stageDamageMul[stage] = builder
                        .comment("阶段 " + stage + "：技能伤害倍率")
                        .translation(I18N_PREFIX + "stage" + stage + ".damageMul")
                        .defineInRange("stage" + stage + "DamageMul", defaultDamageMul[stage], 0.10D, 6.00D);

                stageBlastFlameRangeMul[stage] = builder
                        .comment("阶段 " + stage + "：爆燃火焰范围倍率")
                        .translation(I18N_PREFIX + "stage" + stage + ".blastFlameRangeMul")
                        .defineInRange(
                                "stage" + stage + "BlastFlameRangeMul",
                                defaultBlastFlameRangeMul[stage],
                                0.10D,
                                4.00D);

                stageBlastExplosionRangeMul[stage] = builder
                        .comment("阶段 " + stage + "：爆炸范围倍率")
                        .translation(I18N_PREFIX + "stage" + stage + ".blastExplosionRangeMul")
                        .defineInRange(
                                "stage" + stage + "BlastExplosionRangeMul",
                                defaultBlastExplosionRangeMul[stage],
                                0.10D,
                                4.00D);

                stageCooldownMul[stage] = builder
                        .comment("阶段 " + stage + "：冷却倍率")
                        .translation(I18N_PREFIX + "stage" + stage + ".cooldownMul")
                        .defineInRange("stage" + stage + "CooldownMul", defaultCooldownMul[stage], 0.10D, 4.00D);

                stageLowHpBonusMax[stage] = builder
                        .comment("阶段 " + stage + "：低血量增伤上限（缺血比例*该值）")
                        .translation(I18N_PREFIX + "stage" + stage + ".lowHpBonusMax")
                        .defineInRange("stage" + stage + "LowHpBonusMax", defaultLowHpBonusMax[stage], 0.00D, 3.00D);

                stageNoHurtGraceTicks[stage] = builder
                        .comment("阶段 " + stage + "：多久未受伤后开始衰减（tick）")
                        .translation(I18N_PREFIX + "stage" + stage + ".noHurtGraceTicks")
                        .defineInRange("stage" + stage + "NoHurtGraceTicks", defaultNoHurtGraceTicks[stage], 0,
                                20 * 60 * 10);

                stageNoHurtFadeTicks[stage] = builder
                        .comment("阶段 " + stage + "：开始衰减后，线性衰减到最低倍率所需时长（tick）")
                        .translation(I18N_PREFIX + "stage" + stage + ".noHurtFadeTicks")
                        .defineInRange("stage" + stage + "NoHurtFadeTicks", defaultNoHurtFadeTicks[stage], 1,
                                20 * 60 * 10);

                stageNoHurtMinMul[stage] = builder
                        .comment("阶段 " + stage + "：久未受伤时最低伤害倍率")
                        .translation(I18N_PREFIX + "stage" + stage + ".noHurtMinMul")
                        .defineInRange("stage" + stage + "NoHurtMinMul", defaultNoHurtMinMul[stage], 0.10D, 1.00D);
            }

            builder.pop();
        }

        public double getStageRangeMul(int stage) {
            return getStageDouble(stageRangeMul, stage);
        }

        public double getStageDamageMul(int stage) {
            return getStageDouble(stageDamageMul, stage);
        }

        public double getStageChargeMul(int stage) {
            return getStageDouble(stageChargeMul, stage);
        }

        public double getStageBlastFlameRangeMul(int stage) {
            return getStageDouble(stageBlastFlameRangeMul, stage);
        }

        public double getStageBlastExplosionRangeMul(int stage) {
            return getStageDouble(stageBlastExplosionRangeMul, stage);
        }

        public double getStageCooldownMul(int stage) {
            return getStageDouble(stageCooldownMul, stage);
        }

        public double getStageLowHpBonusMax(int stage) {
            return getStageDouble(stageLowHpBonusMax, stage);
        }

        public int getStageNoHurtGraceTicks(int stage) {
            return getStageInt(stageNoHurtGraceTicks, stage);
        }

        public int getStageNoHurtFadeTicks(int stage) {
            return getStageInt(stageNoHurtFadeTicks, stage);
        }

        public double getStageNoHurtMinMul(int stage) {
            return getStageDouble(stageNoHurtMinMul, stage);
        }

        private static int clampStage(int stage) {
            if (stage < 0) {
                return 0;
            }
            if (stage >= STAGE_COUNT) {
                return STAGE_COUNT - 1;
            }
            return stage;
        }

        private static double getStageDouble(ModConfigSpec.DoubleValue[] values, int stage) {
            return values[clampStage(stage)].get();
        }

        private static int getStageInt(ModConfigSpec.IntValue[] values, int stage) {
            return values[clampStage(stage)].get();
        }
    }
}
