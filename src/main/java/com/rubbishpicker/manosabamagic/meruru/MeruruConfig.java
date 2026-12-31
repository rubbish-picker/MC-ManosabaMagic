package com.rubbishpicker.manosabamagic.meruru;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class MeruruConfig {
        private MeruruConfig() {
        }

        private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".meruru.";

        public static class Server {
                public final ModConfigSpec.DoubleValue singleHealAmount;
                public final ModConfigSpec.DoubleValue singleRange;
                public final ModConfigSpec.IntValue singleCooldownTicks;
                public final ModConfigSpec.DoubleValue aoeHealAmount;
                public final ModConfigSpec.DoubleValue aoeRadius;
                public final ModConfigSpec.IntValue aoeCooldownTicks;
                public final ModConfigSpec.IntValue aoeMaxDurationTicks;
                public final ModConfigSpec.IntValue aoeHealIntervalTicks;
                public final ModConfigSpec.IntValue aoeRingCycleTicks;
                public final ModConfigSpec.DoubleValue aoeRingVisualScale;

                public Server(ModConfigSpec.Builder builder) {
                        builder.translation(I18N_PREFIX + "section").push("meruru");

                        singleHealAmount = builder
                                        .translation(I18N_PREFIX + "singleHealAmount")
                                        .defineInRange("singleHealAmount", 6.0D, 0.0D, 40.0D);

                        singleRange = builder
                                        .translation(I18N_PREFIX + "singleRange")
                                        .defineInRange("singleRange", 6.0D, 1.0D, 32.0D);

                        singleCooldownTicks = builder
                                        .translation(I18N_PREFIX + "singleCooldownTicks")
                                        .defineInRange("singleCooldownTicks", 20 * 2, 0, 20 * 60);

                        aoeHealAmount = builder
                                        .translation(I18N_PREFIX + "aoeHealAmount")
                                        .defineInRange("aoeHealAmount", 1.0D, 0.0D, 20.0D);

                        aoeRadius = builder
                                        .translation(I18N_PREFIX + "aoeRadius")
                                        .defineInRange("aoeRadius", 6.0D, 1.0D, 24.0D);

                        aoeCooldownTicks = builder
                                        .translation(I18N_PREFIX + "aoeCooldownTicks")
                                        .defineInRange("aoeCooldownTicks", 20 * 6, 0, 20 * 60);

                        aoeMaxDurationTicks = builder
                                        .translation(I18N_PREFIX + "aoeMaxDurationTicks")
                                        .defineInRange("aoeMaxDurationTicks", 20 * 6, 1, 20 * 60);

                        aoeHealIntervalTicks = builder
                                        .translation(I18N_PREFIX + "aoeHealIntervalTicks")
                                        .defineInRange("aoeHealIntervalTicks", 5, 1, 40);

                        aoeRingCycleTicks = builder
                                        .translation(I18N_PREFIX + "aoeRingCycleTicks")
                                        .defineInRange("aoeRingCycleTicks", 20, 5, 120);

                        aoeRingVisualScale = builder
                                        .translation(I18N_PREFIX + "aoeRingVisualScale")
                                        .defineInRange("aoeRingVisualScale", 0.7D, 0.2D, 1.0D);

                        builder.pop();
                }
        }
}
