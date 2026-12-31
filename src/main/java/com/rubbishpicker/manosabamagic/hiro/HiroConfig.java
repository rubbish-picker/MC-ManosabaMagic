package com.rubbishpicker.manosabamagic.hiro;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class HiroConfig {
    private HiroConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".hiro.";

    public static class Server {
        public final ModConfigSpec.IntValue rewindWitchFactorDelta;
        public final ModConfigSpec.IntValue suicideRewindWitchFactorDelta;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "server.section").push("hiro");

            rewindWitchFactorDelta = builder
                    .translation(I18N_PREFIX + "rewindWitchFactorDelta")
                    .defineInRange("rewindWitchFactorDelta", 5, 0, 100);

            suicideRewindWitchFactorDelta = builder
                    .translation(I18N_PREFIX + "suicideRewindWitchFactorDelta")
                    .defineInRange("suicideRewindWitchFactorDelta", 15, 0, 100);

            builder.pop();
        }
    }

    public static class Client {
        public final ModConfigSpec.BooleanValue mockTimelineMode;
        public final ModConfigSpec.IntValue graphWidth;
        public final ModConfigSpec.IntValue graphHeight;
        public final ModConfigSpec.IntValue graphLeftPadding;
        public final ModConfigSpec.IntValue graphRightPadding;
        public final ModConfigSpec.IntValue rowToplineGap;
        public final ModConfigSpec.IntValue rowShellPaddingTop;
        public final ModConfigSpec.IntValue rowShellPaddingBottom;
        public final ModConfigSpec.IntValue rowShellPaddingLeft;
        public final ModConfigSpec.IntValue rowShellPaddingRight;
        public final ModConfigSpec.IntValue nodeRadius;
        public final ModConfigSpec.IntValue nodeInnerRadius;
        public final ModConfigSpec.IntValue nodeCenterYOffset;

        public Client(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "client.section").push("hiroClient");

            mockTimelineMode = builder
                    .translation(I18N_PREFIX + "mockTimelineMode")
                    .define("mockTimelineMode", false);

            graphWidth = builder
                    .translation(I18N_PREFIX + "graphWidth")
                    .defineInRange("graphWidth", 124, 48, 320);

            graphHeight = builder
                    .translation(I18N_PREFIX + "graphHeight")
                    .defineInRange("graphHeight", 30, 18, 120);

            graphLeftPadding = builder
                    .translation(I18N_PREFIX + "graphLeftPadding")
                    .defineInRange("graphLeftPadding", 72, 0, 240);

            graphRightPadding = builder
                    .translation(I18N_PREFIX + "graphRightPadding")
                    .defineInRange("graphRightPadding", 10, 0, 120);

            rowToplineGap = builder
                    .translation(I18N_PREFIX + "rowToplineGap")
                    .defineInRange("rowToplineGap", 6, 0, 48);

            rowShellPaddingTop = builder
                    .translation(I18N_PREFIX + "rowShellPaddingTop")
                    .defineInRange("rowShellPaddingTop", 4, 0, 32);

            rowShellPaddingBottom = builder
                    .translation(I18N_PREFIX + "rowShellPaddingBottom")
                    .defineInRange("rowShellPaddingBottom", 4, 0, 32);

            rowShellPaddingLeft = builder
                    .translation(I18N_PREFIX + "rowShellPaddingLeft")
                    .defineInRange("rowShellPaddingLeft", 4, 0, 64);

            rowShellPaddingRight = builder
                    .translation(I18N_PREFIX + "rowShellPaddingRight")
                    .defineInRange("rowShellPaddingRight", 8, 0, 64);

            nodeRadius = builder
                    .translation(I18N_PREFIX + "nodeRadius")
                    .defineInRange("nodeRadius", 7, 2, 24);

            nodeInnerRadius = builder
                    .translation(I18N_PREFIX + "nodeInnerRadius")
                    .defineInRange("nodeInnerRadius", 4, 1, 24);

            nodeCenterYOffset = builder
                    .translation(I18N_PREFIX + "nodeCenterYOffset")
                    .defineInRange("nodeCenterYOffset", -1, -32, 32);

            builder.pop();
        }
    }
}
