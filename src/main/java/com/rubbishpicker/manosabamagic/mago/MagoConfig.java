package com.rubbishpicker.manosabamagic.mago;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class MagoConfig {
    private MagoConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".mago.";

    public static class Server {
        public final ModConfigSpec.IntValue heardListMaxSize;
        public final ModConfigSpec.DoubleValue castRadius;
        public final ModConfigSpec.DoubleValue blockAuraRadius;
        public final ModConfigSpec.IntValue castCooldownTicks;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("mago");

            heardListMaxSize = builder
                    .translation(I18N_PREFIX + "heardListMaxSize")
                    .defineInRange("heardListMaxSize", 800, 100, 5000);

            castRadius = builder
                    .translation(I18N_PREFIX + "castRadius")
                    .defineInRange("castRadius", 12.0D, 2.0D, 64.0D);

            castCooldownTicks = builder
                    .translation(I18N_PREFIX + "castCooldownTicks")
                    .defineInRange("castCooldownTicks", 20 * 3, 0, 20 * 60);

            blockAuraRadius = builder
                    .translation(I18N_PREFIX + "blockAuraRadius")
                    .defineInRange("blockAuraRadius", 12.0D, 2.0D, 64.0D);

            builder.pop();
        }
    }

    public static class Client {
        public final ModConfigSpec.BooleanValue showLayoutEditorButton;

        public Client(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "client.section").push("magoClient");

            showLayoutEditorButton = builder
                    .translation(I18N_PREFIX + "showLayoutEditorButton")
                    .define("showLayoutEditorButton", true);

            builder.pop();
        }
    }
}
