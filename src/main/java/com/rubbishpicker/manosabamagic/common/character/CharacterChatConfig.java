package com.rubbishpicker.manosabamagic.common.character;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class CharacterChatConfig {
    private CharacterChatConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".chat.";

    public static class Server {
        public final ModConfigSpec.BooleanValue distanceChatEnabled;
        public final ModConfigSpec.DoubleValue clearDistance;
        public final ModConfigSpec.DoubleValue maxDistance;
        public final ModConfigSpec.DoubleValue maxGarbleChance;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("distance_chat");

            distanceChatEnabled = builder
                    .translation(I18N_PREFIX + "distanceChatEnabled")
                    .define("distanceChatEnabled", true);

            clearDistance = builder
                    .translation(I18N_PREFIX + "clearDistance")
                    .defineInRange("clearDistance", 20.0D, 0.0D, 256.0D);

            maxDistance = builder
                    .translation(I18N_PREFIX + "maxDistance")
                    .defineInRange("maxDistance", 56.0D, 1.0D, 512.0D);

            maxGarbleChance = builder
                    .translation(I18N_PREFIX + "maxGarbleChance")
                    .defineInRange("maxGarbleChance", 0.95D, 0.0D, 1.0D);

            builder.pop();
        }
    }
}
