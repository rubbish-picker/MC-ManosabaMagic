package com.rubbishpicker.manosabamagic.anan.spell;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionBridge;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionCall;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionDefinition;

import java.util.List;
import java.util.Optional;

/**
 * Invokes Python sidecar for vector match + LLM fallback.
 */
final class AnanPythonResolver implements AnanSpellResolver {
    private static final Gson GSON = new Gson();

    private record PythonRequest(
            String text,
            @SerializedName("available_functions") List<AnanFunctionDefinition> availableFunctions,
            @SerializedName("vector_conf_threshold") double vectorConfThreshold,
            @SerializedName("llm_conf_threshold") double llmConfThreshold,
            @SerializedName("llm_cache_conf_threshold") double llmCacheConfThreshold,
            @SerializedName("llm_api_key") String llmApiKey,
            @SerializedName("embedding_api_key") String embeddingApiKey,
            @SerializedName("llm_model") String llmModel,
            @SerializedName("llm_base_url") String llmBaseUrl,
            @SerializedName("embedding_provider") String embeddingProvider,
            @SerializedName("embedding_model") String embeddingModel,
            @SerializedName("embedding_base_url") String embeddingBaseUrl,
            @SerializedName("local_embedding_model") String localEmbeddingModel,
            @SerializedName("local_embedding_device") String localEmbeddingDevice,
            @SerializedName("llm_timeout_sec") int llmTimeoutSec,
            @SerializedName("llm_temperature") double llmTemperature,
            @SerializedName("require_function_args") boolean requireFunctionArgs) {
    }

    private record PythonFunctionCall(String name, java.util.Map<String, String> args) {
    }

    private record PythonResponse(
            boolean ok,
            String source,
            double confidence,
            @SerializedName("function_calls") List<PythonFunctionCall> functionCalls,
            String message) {
    }

    @Override
    public Optional<AnanSpellPlan> resolve(AnanSpellRequest request, AnanSpellResolverPipeline pipeline) {
        if (!Config.ANAN_SERVER.pythonResolverEnabled.get()) {
            return Optional.empty();
        }

        PythonRequest payload = new PythonRequest(
                request.rawText(),
                AnanFunctionBridge.getAvailableFunctions(),
                Config.ANAN_SERVER.pythonVectorConfidenceThreshold.get(),
                Config.ANAN_SERVER.pythonLlmConfidenceThreshold.get(),
                Config.ANAN_SERVER.pythonLlmCacheConfidenceThreshold.get(),
                Config.ANAN_SERVER.pythonApiKey.get(),
                Config.ANAN_SERVER.pythonEmbeddingApiKey.get(),
                Config.ANAN_SERVER.pythonModel.get(),
                Config.ANAN_SERVER.pythonBaseUrl.get(),
                Config.ANAN_SERVER.pythonEmbeddingProvider.get(),
                Config.ANAN_SERVER.pythonEmbeddingModel.get(),
                Config.ANAN_SERVER.pythonEmbeddingBaseUrl.get(),
                Config.ANAN_SERVER.pythonLocalEmbeddingModel.get(),
                Config.ANAN_SERVER.pythonLocalEmbeddingDevice.get(),
                Config.ANAN_SERVER.pythonLlmTimeoutSec.get(),
                Config.ANAN_SERVER.pythonLlmTemperature.get(),
                Config.ANAN_SERVER.pythonRequireFunctionArgs.get());

        Optional<PythonResponse> responseOpt = invokePython(payload);
        if (responseOpt.isEmpty()) {
            ManosabaMagic.LOGGER.warn("Anan python resolver returned empty response");
            return Optional.empty();
        }

        PythonResponse response = responseOpt.get();
        if (!response.ok()) {
            ManosabaMagic.LOGGER.warn("Anan python resolver not-ok: source={} message={} confidence={}",
                    response.source(), response.message(), response.confidence());
            return Optional.empty();
        }
        if (response.functionCalls() == null || response.functionCalls().isEmpty()) {
            ManosabaMagic.LOGGER.debug("Anan python resolver produced no function calls: source={} message={}",
                    response.source(), response.message());
            return Optional.empty();
        }

        List<AnanFunctionCall> calls = response.functionCalls().stream()
                .map(call -> new AnanFunctionCall(call.name(), call.args() == null ? java.util.Map.of() : call.args()))
                .toList();
        calls = AnanFunctionBridge.sanitizeFunctionCalls(calls);
        if (calls.isEmpty()) {
            ManosabaMagic.LOGGER.warn(
                    "Anan python resolver calls removed after sanitization: source={} message={}",
                    response.source(), response.message());
            return Optional.empty();
        }

        ManosabaMagic.LOGGER.debug("Anan python resolver hit source={} confidence={}", response.source(),
                response.confidence());
        return Optional.of(new AnanSpellPlan(calls, response.confidence(), "python:" + response.source()));
    }

    private Optional<PythonResponse> invokePython(PythonRequest request) {
        String payload = GSON.toJson(request);
        Optional<String> outputOpt = AnanPythonSidecarManager.request(payload,
                Config.ANAN_SERVER.pythonResolverTimeoutMs.get());
        if (outputOpt.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(GSON.fromJson(outputOpt.get(), PythonResponse.class));
    }
}
