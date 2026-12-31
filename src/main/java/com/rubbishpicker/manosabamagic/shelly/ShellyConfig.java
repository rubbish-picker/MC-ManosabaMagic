package com.rubbishpicker.manosabamagic.shelly;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuration for Shelly character features.
 * Includes damage multiplier, explosion settings, and collision detection
 * parameters.
 */
public final class ShellyConfig {
        private ShellyConfig() {
        }

        private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".shelly.";

        // Server-side configuration
        public static class Server {
                public final ModConfigSpec.DoubleValue meleeDamageMultiplier;
                public final ModConfigSpec.DoubleValue meleeExplosionStrength;
                public final ModConfigSpec.IntValue dashDurationTicks;
                public final ModConfigSpec.DoubleValue dashSpeed;
                public final ModConfigSpec.DoubleValue dashUpwardBias;
                public final ModConfigSpec.DoubleValue dashGroundCarryBoost;
                public final ModConfigSpec.IntValue dashCooldownTicks;
                public final ModConfigSpec.IntValue shockwaveCooldownTicks;
                public final ModConfigSpec.DoubleValue superJumpMinHorizontalSpeed;
                public final ModConfigSpec.DoubleValue superJumpMinUpwardSpeed;
                public final ModConfigSpec.DoubleValue superJumpHorizontalBoost;
                public final ModConfigSpec.DoubleValue superJumpVerticalBoost;
                public final ModConfigSpec.DoubleValue superJumpRefundSlideDistance;
                public final ModConfigSpec.IntValue superJumpRefundWindowTicks;
                public final ModConfigSpec.DoubleValue wallJumpSpeed;
                public final ModConfigSpec.IntValue shockwaveChargeTicks;
                public final ModConfigSpec.DoubleValue shockwaveMaxDistance;
                public final ModConfigSpec.DoubleValue shockwaveStepDistance;
                public final ModConfigSpec.DoubleValue shockwaveTravelSpeed;
                public final ModConfigSpec.DoubleValue shockwaveRadius;
                public final ModConfigSpec.DoubleValue shockwaveBlockBreakRadius;
                public final ModConfigSpec.DoubleValue shockwaveExplosionRadius;
                public final ModConfigSpec.DoubleValue shockwaveExplosionMaxDamage;
                public final ModConfigSpec.DoubleValue shockwaveExplosionKnockback;
                public final ModConfigSpec.DoubleValue shockwaveExplosionVerticalKnockback;
                public final ModConfigSpec.DoubleValue collisionExplosionStrength;
                public final ModConfigSpec.DoubleValue collisionExplosionRange;
                public final ModConfigSpec.DoubleValue collisionExplosionMaxDamage;
                public final ModConfigSpec.DoubleValue collisionExplosionSelfDamage;
                public final ModConfigSpec.IntValue collisionTriggerWindowTicks;
                public final ModConfigSpec.IntValue carriedStructureMaxBlocks;
                public final ModConfigSpec.DoubleValue carriedStructureReach;
                public final ModConfigSpec.DoubleValue carriedStructureHoldDistance;
                public final ModConfigSpec.DoubleValue carriedStructurePullStrength;
                public final ModConfigSpec.DoubleValue carriedStructureMaxSpeed;

                public Server(ModConfigSpec.Builder builder) {
                        builder.translation(I18N_PREFIX + "section").push("shelly");

                        meleeDamageMultiplier = builder
                                        .comment("近战攻击伤害倍数（技能开启时）")
                                        .translation(I18N_PREFIX + "meleeDamageMultiplier")
                                        .defineInRange("meleeDamageMultiplier", 10.0D, 1.0D, 100.0D);

                        meleeExplosionStrength = builder
                                        .comment("近战攻击爆炸强度（仅视觉效果，不破坏方块）")
                                        .translation(I18N_PREFIX + "meleeExplosionStrength")
                                        .defineInRange("meleeExplosionStrength", 2.0D, 0.5D, 10.0D);

                        dashDurationTicks = builder
                                        .comment("移动模式冲刺持续时间（tick）")
                                        .translation(I18N_PREFIX + "dashDurationTicks")
                                        .defineInRange("dashDurationTicks", 3, 1, 20);

                        dashSpeed = builder
                                        .comment("移动模式冲刺速度（方块/tick）")
                                        .translation(I18N_PREFIX + "dashSpeed")
                                        .defineInRange("dashSpeed", 1.8D, 0.2D, 4.0D);

                        dashUpwardBias = builder
                                        .comment("冲刺方向的向上修正，用于把略微向下的视角修正为更接近平冲")
                                        .translation(I18N_PREFIX + "dashUpwardBias")
                                        .defineInRange("dashUpwardBias", 0.12D, 0.0D, 1.0D);

                        dashGroundCarryBoost = builder
                                        .comment("向下冲刺落地时的水平速度倍率")
                                        .translation(I18N_PREFIX + "dashGroundCarryBoost")
                                        .defineInRange("dashGroundCarryBoost", 1.2D, 1.0D, 3.0D);

                        dashCooldownTicks = builder
                                        .comment("移动模式冲刺冷却（tick）")
                                        .translation(I18N_PREFIX + "dashCooldownTicks")
                                        .defineInRange("dashCooldownTicks", 12, 0, 20 * 10);

                        shockwaveCooldownTicks = builder
                                        .comment("冲击波冷却（tick）")
                                        .translation(I18N_PREFIX + "shockwaveCooldownTicks")
                                        .defineInRange("shockwaveCooldownTicks", 20 * 5, 0, 20 * 60);

                        superJumpMinHorizontalSpeed = builder
                                        .comment("触发超级跳所需的最小水平速度（方块/tick）")
                                        .translation(I18N_PREFIX + "superJumpMinHorizontalSpeed")
                                        .defineInRange("superJumpMinHorizontalSpeed", 0.72D, 0.1D, 4.0D);

                        superJumpMinUpwardSpeed = builder
                                        .comment("触发超级跳所需的最小向上速度（方块/tick）")
                                        .translation(I18N_PREFIX + "superJumpMinUpwardSpeed")
                                        .defineInRange("superJumpMinUpwardSpeed", 0.26D, 0.0D, 2.0D);

                        superJumpHorizontalBoost = builder
                                        .comment("超级跳额外提供的水平速度")
                                        .translation(I18N_PREFIX + "superJumpHorizontalBoost")
                                        .defineInRange("superJumpHorizontalBoost", 0.42D, 0.0D, 3.0D);

                        superJumpVerticalBoost = builder
                                        .comment("超级跳额外提供的垂直速度")
                                        .translation(I18N_PREFIX + "superJumpVerticalBoost")
                                        .defineInRange("superJumpVerticalBoost", 0.56D, 0.0D, 2.0D);

                        superJumpRefundSlideDistance = builder
                                        .comment("超级跳返还冲刺所需的最短平台滑行距离（方块）")
                                        .translation(I18N_PREFIX + "superJumpRefundSlideDistance")
                                        .defineInRange("superJumpRefundSlideDistance", 0.9D, 0.1D, 8.0D);

                        superJumpRefundWindowTicks = builder
                                        .comment("冲刺结束后仍可返还冲刺的时间窗口（tick）")
                                        .translation(I18N_PREFIX + "superJumpRefundWindowTicks")
                                        .defineInRange("superJumpRefundWindowTicks", 8, 0, 40);

                        wallJumpSpeed = builder
                                        .comment("冲刺贴墙跳的发射速度")
                                        .translation(I18N_PREFIX + "wallJumpSpeed")
                                        .defineInRange("wallJumpSpeed", 1.22D, 0.2D, 4.0D);

                        shockwaveChargeTicks = builder
                                        .comment("冲击波蓄力时间（tick，20 tick = 1秒）")
                                        .translation(I18N_PREFIX + "shockwaveChargeTicks")
                                        .defineInRange("shockwaveChargeTicks", 24, 5, 20 * 10);

                        shockwaveMaxDistance = builder
                                        .comment("冲击波最大飞行距离（方块）")
                                        .translation(I18N_PREFIX + "shockwaveMaxDistance")
                                        .defineInRange("shockwaveMaxDistance", 24.0D, 4.0D, 128.0D);

                        shockwaveStepDistance = builder
                                        .comment("冲击波前进步长，越小越精细但越耗性能")
                                        .translation(I18N_PREFIX + "shockwaveStepDistance")
                                        .defineInRange("shockwaveStepDistance", 0.75D, 0.2D, 4.0D);

                        shockwaveTravelSpeed = builder
                                        .comment("冲击波飞行速度（方块/tick，越大越快；会同时影响视觉到达和实际爆炸时机）")
                                        .translation(I18N_PREFIX + "shockwaveTravelSpeed")
                                        .defineInRange("shockwaveTravelSpeed", 2.4D, 0.1D, 10.0D);

                        shockwaveRadius = builder
                                        .comment("冲击波实体命中半径（方块）")
                                        .translation(I18N_PREFIX + "shockwaveRadius")
                                        .defineInRange("shockwaveRadius", 1.1D, 0.2D, 6.0D);

                        shockwaveBlockBreakRadius = builder
                                        .comment("冲击波沿途破坏方块半径（方块）")
                                        .translation(I18N_PREFIX + "shockwaveBlockBreakRadius")
                                        .defineInRange("shockwaveBlockBreakRadius", 1.3D, 0.2D, 6.0D);

                        shockwaveExplosionRadius = builder
                                        .comment("冲击波命中后的爆炸伤害半径（方块）")
                                        .translation(I18N_PREFIX + "shockwaveExplosionRadius")
                                        .defineInRange("shockwaveExplosionRadius", 4.0D, 1.0D, 16.0D);

                        shockwaveExplosionMaxDamage = builder
                                        .comment("冲击波命中后的爆炸最大伤害")
                                        .translation(I18N_PREFIX + "shockwaveExplosionMaxDamage")
                                        .defineInRange("shockwaveExplosionMaxDamage", 24.0D, 1.0D, 100.0D);

                        shockwaveExplosionKnockback = builder
                                        .comment("冲击波命中后的水平击飞强度")
                                        .translation(I18N_PREFIX + "shockwaveExplosionKnockback")
                                        .defineInRange("shockwaveExplosionKnockback", 3.0D, 0.1D, 10.0D);

                        shockwaveExplosionVerticalKnockback = builder
                                        .comment("冲击波命中后的垂直击飞强度")
                                        .translation(I18N_PREFIX + "shockwaveExplosionVerticalKnockback")
                                        .defineInRange("shockwaveExplosionVerticalKnockback", 0.9D, 0.0D, 5.0D);

                        collisionExplosionStrength = builder
                                        .comment("冲撞爆炸强度（破坏方块）")
                                        .translation(I18N_PREFIX + "collisionExplosionStrength")
                                        .defineInRange("collisionExplosionStrength", 3.0D, 1.0D, 10.0D);

                        collisionExplosionRange = builder
                                        .comment("冲撞爆炸伤害范围（方块）")
                                        .translation(I18N_PREFIX + "collisionExplosionRange")
                                        .defineInRange("collisionExplosionRange", 5.0D, 1.0D, 20.0D);

                        collisionExplosionMaxDamage = builder
                                        .comment("冲撞爆炸对其他玩家的最大伤害（中心点）")
                                        .translation(I18N_PREFIX + "collisionExplosionMaxDamage")
                                        .defineInRange("collisionExplosionMaxDamage", 20.0D, 1.0D, 100.0D);

                        collisionExplosionSelfDamage = builder
                                        .comment("冲撞爆炸对 Shelly 自身的伤害")
                                        .translation(I18N_PREFIX + "collisionExplosionSelfDamage")
                                        .defineInRange("collisionExplosionSelfDamage", 4.0D, 0.0D, 20.0D);

                        collisionTriggerWindowTicks = builder
                                        .comment("撞墙后可以触发爆炸的时间窗口（tick，20 tick = 1秒）")
                                        .translation(I18N_PREFIX + "collisionTriggerWindowTicks")
                                        .defineInRange("collisionTriggerWindowTicks", 20, 5, 100);

                        carriedStructureMaxBlocks = builder
                                        .comment("Shelly 可搬运结构的最大方块数")
                                        .translation(I18N_PREFIX + "carriedStructureMaxBlocks")
                                        .defineInRange("carriedStructureMaxBlocks", 96, 1, 4096);

                        carriedStructureReach = builder
                                        .comment("Shelly 搬运结构的准星识别距离")
                                        .translation(I18N_PREFIX + "carriedStructureReach")
                                        .defineInRange("carriedStructureReach", 8.0D, 1.0D, 64.0D);

                        carriedStructureHoldDistance = builder
                                        .comment("Shelly 搬运结构时目标中心距离玩家眼睛的距离")
                                        .translation(I18N_PREFIX + "carriedStructureHoldDistance")
                                        .defineInRange("carriedStructureHoldDistance", 4.0D, 1.0D, 32.0D);

                        carriedStructurePullStrength = builder
                                        .comment("Shelly 搬运结构牵引强度；越大越贴近准星但越硬")
                                        .translation(I18N_PREFIX + "carriedStructurePullStrength")
                                        .defineInRange("carriedStructurePullStrength", 0.12D, 0.01D, 1.0D);

                        carriedStructureMaxSpeed = builder
                                        .comment("Shelly 搬运结构最大移动速度（方块/tick）")
                                        .translation(I18N_PREFIX + "carriedStructureMaxSpeed")
                                        .defineInRange("carriedStructureMaxSpeed", 0.65D, 0.05D, 4.0D);

                        builder.pop();
                }
        }
}
