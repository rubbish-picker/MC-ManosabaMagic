package com.rubbishpicker.manosabamagic.noa;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuration for Noa character features.
 * Includes painting classification and liquid carry settings.
 */
public final class NoaConfig {
    private NoaConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".noa.";

    // Server-side configuration
    public static class Server {
        public final ModConfigSpec.BooleanValue cocoPaintingClassifierEnabled;
        public final ModConfigSpec.DoubleValue cocoTargetThreshold;
        public final ModConfigSpec.BooleanValue noaAiEnabled;
        public final ModConfigSpec.ConfigValue<String> noaAiPythonExecutable;
        public final ModConfigSpec.IntValue noaAiTimeoutMs;
        public final ModConfigSpec.ConfigValue<String> noaAiApiKey;
        public final ModConfigSpec.ConfigValue<String> noaAiModel;
        public final ModConfigSpec.ConfigValue<String> noaAiBaseUrl;
        public final ModConfigSpec.ConfigValue<String> noaAiImageSize;
        public final ModConfigSpec.ConfigValue<String> noaAiResponseFormat;
        public final ModConfigSpec.IntValue noaAiPromptMaxChars;
        public final ModConfigSpec.IntValue paintingHallucinationDurationTicks;
        public final ModConfigSpec.DoubleValue paintingHallucinationReach;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("noa");

            cocoPaintingClassifierEnabled = builder
                    .comment("启用 Immersive Paintings 图片分类：识别'COCO 画像'并将看到它的玩家计入 COCO PIP 观察者")
                    .translation(I18N_PREFIX + "cocoPaintingClassifierEnabled")
                    .define("cocoPaintingClassifierEnabled", true);

            cocoTargetThreshold = builder
                    .comment("目标类别（coco）的最小置信度阈值，低于该值视为'非目标'")
                    .translation(I18N_PREFIX + "cocoTargetThreshold")
                    .defineInRange("cocoTargetThreshold", 0.65D, 0.01D, 0.999D);

            noaAiEnabled = builder
                    .comment("启用 NOA AI 绘画（服务端调用 Python 侧车）")
                    .translation(I18N_PREFIX + "noaAiEnabled")
                    .define("noaAiEnabled", true);

            noaAiPythonExecutable = builder
                    .comment("NOA AI 侧车 Python 可执行路径")
                    .translation(I18N_PREFIX + "noaAiPythonExecutable")
                    .define("noaAiPythonExecutable", "python");

            noaAiTimeoutMs = builder
                    .comment("NOA AI 单次生成超时（毫秒）")
                    .translation(I18N_PREFIX + "noaAiTimeoutMs")
                    .defineInRange("noaAiTimeoutMs", 30_000, 1_000, 120_000);

            noaAiApiKey = builder
                    .comment("NOA AI API Key（仅服务端使用）")
                    .translation(I18N_PREFIX + "noaAiApiKey")
                    .define("noaAiApiKey", "");

            noaAiModel = builder
                    .comment("NOA AI 图像模型名")
                    .translation(I18N_PREFIX + "noaAiModel")
                    .define("noaAiModel", "google/gemini-2.5-flash-image-preview");

            noaAiBaseUrl = builder
                    .comment("NOA AI OpenAI 兼容图像接口地址")
                    .translation(I18N_PREFIX + "noaAiBaseUrl")
                    .define("noaAiBaseUrl", "https://openrouter.ai/api/v1/chat/completions");

            noaAiImageSize = builder
                    .comment("NOA AI 图像尺寸（例如 512x512）")
                    .translation(I18N_PREFIX + "noaAiImageSize")
                    .define("noaAiImageSize", "512x512");

            noaAiResponseFormat = builder
                    .comment("NOA AI 图像输出格式（png/jpeg/webp）")
                    .translation(I18N_PREFIX + "noaAiResponseFormat")
                    .define("noaAiResponseFormat", "png");

            noaAiPromptMaxChars = builder
                    .comment("NOA AI 提示词最大字符数")
                    .translation(I18N_PREFIX + "noaAiPromptMaxChars")
                    .defineInRange("noaAiPromptMaxChars", 400, 1, 4_000);

            paintingHallucinationDurationTicks = builder
                    .comment("魔女化 NOA 画作幻觉持续时间")
                    .translation(I18N_PREFIX + "paintingHallucinationDurationTicks")
                    .defineInRange("paintingHallucinationDurationTicks", 20 * 8, 20, 20 * 60);

            paintingHallucinationReach = builder
                    .comment("魔女化 NOA 画作幻觉准星目标距离")
                    .translation(I18N_PREFIX + "paintingHallucinationReach")
                    .defineInRange("paintingHallucinationReach", 16.0D, 1.0D, 64.0D);

            builder.pop();
        }
    }
}
