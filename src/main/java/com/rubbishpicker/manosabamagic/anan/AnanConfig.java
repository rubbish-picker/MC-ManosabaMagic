package com.rubbishpicker.manosabamagic.anan;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuration for Anan's V1 chat-triggered mind control.
 */
public final class AnanConfig {
    private AnanConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".anan.";

    public static class Server {
        public final ModConfigSpec.DoubleValue aoeRadius;
        public final ModConfigSpec.IntValue fieldDurationTicks;
        public final ModConfigSpec.IntValue castCooldownTicks;
        public final ModConfigSpec.BooleanValue affectSelf;
        public final ModConfigSpec.IntValue disruptSlownessAmplifier;
        public final ModConfigSpec.IntValue disruptNauseaAmplifier;

        public final ModConfigSpec.BooleanValue requirePrefix;
        public final ModConfigSpec.ConfigValue<String> triggerPrefix;
        public final ModConfigSpec.BooleanValue pythonResolverEnabled;
        public final ModConfigSpec.ConfigValue<String> pythonExecutable;
        public final ModConfigSpec.IntValue pythonResolverTimeoutMs;
        public final ModConfigSpec.DoubleValue pythonVectorConfidenceThreshold;
        public final ModConfigSpec.DoubleValue pythonLlmConfidenceThreshold;
        public final ModConfigSpec.DoubleValue pythonLlmCacheConfidenceThreshold;
        public final ModConfigSpec.ConfigValue<String> pythonApiKey;
        public final ModConfigSpec.ConfigValue<String> pythonEmbeddingApiKey;
        public final ModConfigSpec.ConfigValue<String> pythonModel;
        public final ModConfigSpec.ConfigValue<String> pythonBaseUrl;
        public final ModConfigSpec.ConfigValue<String> pythonEmbeddingProvider;
        public final ModConfigSpec.ConfigValue<String> pythonEmbeddingModel;
        public final ModConfigSpec.ConfigValue<String> pythonEmbeddingBaseUrl;
        public final ModConfigSpec.ConfigValue<String> pythonLocalEmbeddingModel;
        public final ModConfigSpec.ConfigValue<String> pythonLocalEmbeddingDevice;
        public final ModConfigSpec.IntValue pythonLlmTimeoutSec;
        public final ModConfigSpec.DoubleValue pythonLlmTemperature;
        public final ModConfigSpec.BooleanValue pythonRequireFunctionArgs;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("anan");

            aoeRadius = builder
                    .translation(I18N_PREFIX + "aoeRadius")
                    .defineInRange("aoeRadius", 8.0D, 1.0D, 64.0D);

            fieldDurationTicks = builder
                    .translation(I18N_PREFIX + "fieldDurationTicks")
                    .defineInRange("fieldDurationTicks", 20 * 10, 1, 20 * 60);

            castCooldownTicks = builder
                    .translation(I18N_PREFIX + "castCooldownTicks")
                    .defineInRange("castCooldownTicks", 20 * 4, 0, 20 * 60);

            affectSelf = builder
                    .translation(I18N_PREFIX + "affectSelf")
                    .define("affectSelf", true);

            disruptSlownessAmplifier = builder
                    .translation(I18N_PREFIX + "disruptSlownessAmplifier")
                    .defineInRange("disruptSlownessAmplifier", 2, 0, 4);

            disruptNauseaAmplifier = builder
                    .translation(I18N_PREFIX + "disruptNauseaAmplifier")
                    .defineInRange("disruptNauseaAmplifier", 1, 0, 2);

            requirePrefix = builder
                    .translation(I18N_PREFIX + "requirePrefix")
                    .define("requirePrefix", true);

            triggerPrefix = builder
                    .translation(I18N_PREFIX + "triggerPrefix")
                    .define("triggerPrefix", "!");

            pythonResolverEnabled = builder
                    .translation(I18N_PREFIX + "pythonResolverEnabled")
                    .define("pythonResolverEnabled", true);

            pythonExecutable = builder
                    .translation(I18N_PREFIX + "pythonExecutable")
                    .define("pythonExecutable", "python");

            pythonResolverTimeoutMs = builder
                    .translation(I18N_PREFIX + "pythonResolverTimeoutMs")
                    .defineInRange("pythonResolverTimeoutMs", 10_000, 100, 10_000);

            pythonVectorConfidenceThreshold = builder
                    .translation(I18N_PREFIX + "pythonVectorConfidenceThreshold")
                    .defineInRange("pythonVectorConfidenceThreshold", 0.90D, 0.0D, 1.0D);

            pythonLlmConfidenceThreshold = builder
                    .translation(I18N_PREFIX + "pythonLlmConfidenceThreshold")
                    .defineInRange("pythonLlmConfidenceThreshold", 0.50D, 0.0D, 1.0D);

            pythonLlmCacheConfidenceThreshold = builder
                    .translation(I18N_PREFIX + "pythonLlmCacheConfidenceThreshold")
                    .defineInRange("pythonLlmCacheConfidenceThreshold", 0.70D, 0.0D, 1.0D);

            pythonApiKey = builder
                    .translation(I18N_PREFIX + "pythonApiKey")
                    .define("pythonApiKey", "");

            pythonEmbeddingApiKey = builder
                    .translation(I18N_PREFIX + "pythonEmbeddingApiKey")
                    .define("pythonEmbeddingApiKey", "");

            pythonModel = builder
                    .translation(I18N_PREFIX + "pythonModel")
                    .define("pythonModel", "deepseek-chat");

            pythonBaseUrl = builder
                    .translation(I18N_PREFIX + "pythonBaseUrl")
                    .define("pythonBaseUrl", "https://api.deepseek.com/v1/chat/completions");

            pythonEmbeddingProvider = builder
                    .translation(I18N_PREFIX + "pythonEmbeddingProvider")
                    .define("pythonEmbeddingProvider", "auto");

            pythonEmbeddingModel = builder
                    .translation(I18N_PREFIX + "pythonEmbeddingModel")
                    .define("pythonEmbeddingModel", "openai/text-embedding-3-small");

            pythonEmbeddingBaseUrl = builder
                    .translation(I18N_PREFIX + "pythonEmbeddingBaseUrl")
                    .define("pythonEmbeddingBaseUrl", "https://openrouter.ai/api/v1/embeddings");

            pythonLocalEmbeddingModel = builder
                    .translation(I18N_PREFIX + "pythonLocalEmbeddingModel")
                    .define("pythonLocalEmbeddingModel", "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2");

            pythonLocalEmbeddingDevice = builder
                    .translation(I18N_PREFIX + "pythonLocalEmbeddingDevice")
                    .define("pythonLocalEmbeddingDevice", "cuda");

            pythonLlmTimeoutSec = builder
                    .translation(I18N_PREFIX + "pythonLlmTimeoutSec")
                    .defineInRange("pythonLlmTimeoutSec", 8, 1, 60);

            pythonLlmTemperature = builder
                    .translation(I18N_PREFIX + "pythonLlmTemperature")
                    .defineInRange("pythonLlmTemperature", 0.2D, 0.0D, 2.0D);

            pythonRequireFunctionArgs = builder
                    .translation(I18N_PREFIX + "pythonRequireFunctionArgs")
                    .define("pythonRequireFunctionArgs", false);

            builder.pop();
        }
    }
}
