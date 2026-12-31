package com.rubbishpicker.manosabamagic.milia;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class MiliaConfig {
    private MiliaConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".milia.";

    public static class Server {
        public final ModConfigSpec.IntValue swapCooldownTicks;
        public final ModConfigSpec.IntValue consentTimeoutTicks;
        public final ModConfigSpec.EnumValue<SwapMode> swapMode;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("milia");

            swapMode = builder
                    .translation(I18N_PREFIX + "swapMode")
                    .defineEnum("swapMode", SwapMode.RP);

            swapCooldownTicks = builder
                    .translation(I18N_PREFIX + "swapCooldownTicks")
                    .defineInRange("swapCooldownTicks", 20 * 6, 0, 20 * 60);

            consentTimeoutTicks = builder
                    .translation(I18N_PREFIX + "consentTimeoutTicks")
                    .defineInRange("consentTimeoutTicks", 20 * 10, 20, 20 * 60);

            builder.pop();
        }
    }

    public enum SwapMode {
        RP,
        GP
    }
}
