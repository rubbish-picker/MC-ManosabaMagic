package com.rubbishpicker.manosabamagic.common.witchfactor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.anan.spell.AnanPythonJsonBridge;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.character.CharacterRoleDisplayService;
import com.rubbishpicker.manosabamagic.common.witchfactor.network.payload.WitchFactorDeltaHintPayload;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class WitchFactorRpChatService {
    private static final Gson GSON = new Gson();
    private static final String REVIEW_SCHEMA_VERSION = "rp_witch_review_v2";
    private static final List<ChatRecord> CHAT_LOG = new ArrayList<>();
    private static final Map<UUID, Long> NEXT_RETRY_TICK = new HashMap<>();
    private static final Set<UUID> SETTLING_LISTENERS = new HashSet<>();
    private static final Map<RegisterService.CharacterTag, String> ROLE_CONTEXT = createRoleContext();
    private static final ExecutorService REVIEW_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-rp-witchfactor");
        t.setDaemon(true);
        return t;
    });
    private static long nextMessageId = 1L;

    private WitchFactorRpChatService() {
    }

    public static void recordChat(ServerPlayer speaker, RegisterService.CharacterTag speakerTag, String rawText,
            CharacterRoleDisplayService.DistanceChatDelivery delivery) {
        if (speaker == null || rawText == null || rawText.isBlank() || delivery == null || delivery.heard().isEmpty()) {
            return;
        }
        MinecraftServer server = speaker.getServer();
        if (server == null) {
            return;
        }

        Map<UUID, HeardSnapshot> heardBy = new HashMap<>();
        for (CharacterRoleDisplayService.HeardChat heard : delivery.heard()) {
            ServerPlayer listener = heard.listener();
            if (listener == null || listener.isRemoved()) {
                continue;
            }
            heardBy.put(listener.getUUID(), new HeardSnapshot(listener.getUUID(), listener.getGameProfile().getName(),
                    RegisterService.CharacterTag.fromPlayer(listener), heard.text()));
        }
        if (heardBy.isEmpty()) {
            return;
        }

        ChatRecord record = new ChatRecord(
                nextMessageId++,
                Instant.now().toString(),
                speaker.serverLevel().getGameTime(),
                speaker.getUUID(),
                speaker.getGameProfile().getName(),
                speakerTag,
                rawText,
                speaker.serverLevel().dimension().location().toString(),
                speaker.position(),
                heardBy,
                new HashSet<>());
        CHAT_LOG.add(record);
        appendJsonLine(chatLogPath(), record.toJson());

        if (!Config.WITCH_SERVER.rpChatSettlementEnabled.get()) {
            return;
        }
        for (UUID listenerId : heardBy.keySet()) {
            maybeScheduleSettlement(server, listenerId, false);
        }
    }

    public static String describeDebugStatus() {
        int unsettled = 0;
        for (ChatRecord record : CHAT_LOG) {
            for (UUID listenerId : record.heardBy().keySet()) {
                if (!record.settledFor().contains(listenerId)) {
                    unsettled++;
                }
            }
        }
        return "rp_chat_messages=" + CHAT_LOG.size()
                + " unsettled_listener_messages=" + unsettled
                + " settling_listeners=" + SETTLING_LISTENERS.size()
                + " retry_listeners=" + NEXT_RETRY_TICK.size()
                + " chat_log=" + chatLogPath()
                + " request_log=" + requestLogPath()
                + " error_log=" + errorLogPath()
                + " settlement_log=" + settlementLogPath();
    }

    public static boolean requestImmediateSettlement(ServerPlayer listener) {
        if (listener == null || listener.getServer() == null) {
            return false;
        }
        if (unsettledFor(listener.getUUID()).isEmpty()) {
            return false;
        }
        maybeScheduleSettlement(listener.getServer(), listener.getUUID(), true);
        return true;
    }

    public static void clearForAutomation() {
        CHAT_LOG.clear();
        NEXT_RETRY_TICK.clear();
        SETTLING_LISTENERS.clear();
        nextMessageId = 1L;
    }

    public static int unsettledCountForAutomation(UUID listenerId) {
        return unsettledFor(listenerId).size();
    }

    public static ProbeSettlementResult applySyntheticReviewForAutomation(ServerPlayer listener, int delta,
            double confidence) {
        if (listener == null || listener.getServer() == null) {
            return new ProbeSettlementResult(0, 0, false, 0);
        }
        List<ChatRecord> unsettled = unsettledFor(listener.getUUID());
        if (unsettled.isEmpty()) {
            int score = WitchFactorScoreboard.getScore(listener);
            return new ProbeSettlementResult(score, score, false, 0);
        }
        SettlementRequest request = buildRequest(listener, unsettled);
        int before = WitchFactorScoreboard.getScore(listener);
        double threshold = Mth.clamp(Config.WITCH_SERVER.rpChatConfidenceThreshold.get(), 0.0D, 1.0D);
        int appliedDelta = confidence >= threshold ? clampDelta(delta) : 0;
        if (appliedDelta != 0) {
            WitchFactorScoreboard.addScore(listener, appliedDelta);
        }
        markSettled(listener.getUUID(), request.settlementIds());
        int after = WitchFactorScoreboard.getScore(listener);
        return new ProbeSettlementResult(before, after, after != before, unsettledCountForAutomation(listener.getUUID()));
    }

    public static ProbePayloadShape payloadShapeForAutomation(ServerPlayer listener) {
        if (listener == null || listener.getServer() == null) {
            return new ProbePayloadShape(0, 0, 0, 0, false, false, false, false, false);
        }
        List<ChatRecord> unsettled = unsettledFor(listener.getUUID());
        if (unsettled.isEmpty()) {
            return new ProbePayloadShape(0, 0, 0, 0, false, false, false, false, false);
        }
        SettlementRequest request = buildRequest(listener, unsettled);
        JsonObject payload = buildPythonPayload(request);
        String reviewId = "automation-review-id";
        JsonObject requestLog = reviewRequestLogJson(request, payload, reviewId);
        JsonObject settlementLog = settlementLogJson(request,
                new SettlementResponse(0, 0.75D, "probe", List.of(), request.settlementIds()),
                0, 10, 10, 0.68D, reviewId);
        JsonObject errorLog = reviewErrorLogJson(request, reviewId, "probe_error", "probe", "");
        return new ProbePayloadShape(
                arraySize(payload.get("context_messages")),
                arraySize(payload.get("new_messages_to_settle")),
                arraySize(payload.get("context_only_messages")),
                arraySize(payload.get("settlement_message_ids")),
                hasStructuredSceneFields(payload.get("context_messages")),
                hasConversationTranscript(payload.get("conversation_transcript_for_model")),
                hasSafeReviewRequestLog(requestLog),
                hasCorrelatedReviewDiagnostics(requestLog, settlementLog),
                hasCorrelatedReviewDiagnostics(requestLog, errorLog));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!Config.WITCH_SERVER.rpChatSettlementEnabled.get() || CHAT_LOG.isEmpty()) {
            return;
        }
        long now = event.getServer().overworld().getGameTime();
        Set<UUID> listeners = collectListenersWithUnsettledMessages();
        for (UUID listenerId : listeners) {
            long retryAt = NEXT_RETRY_TICK.getOrDefault(listenerId, 0L);
            if (now >= retryAt) {
                maybeScheduleSettlement(event.getServer(), listenerId, true);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        SETTLING_LISTENERS.clear();
        NEXT_RETRY_TICK.clear();
    }

    private static void maybeScheduleSettlement(MinecraftServer server, UUID listenerId, boolean retry) {
        if (server == null || listenerId == null || SETTLING_LISTENERS.contains(listenerId)) {
            return;
        }
        ServerPlayer listener = server.getPlayerList().getPlayer(listenerId);
        if (listener == null || listener.isRemoved()) {
            return;
        }

        List<ChatRecord> unsettled = unsettledFor(listenerId);
        int batchSize = Math.max(1, Config.WITCH_SERVER.rpChatBatchSize.get());
        if (!retry && unsettled.size() < batchSize) {
            return;
        }
        if (retry && unsettled.isEmpty()) {
            return;
        }

        SettlementRequest request = buildRequest(listener, unsettled);
        SETTLING_LISTENERS.add(listenerId);
        REVIEW_EXECUTOR.submit(() -> {
            ReviewAttempt attempt = invokeReview(request);
            server.execute(() -> {
                try {
                    applyReview(server, listenerId, request, attempt);
                } finally {
                    SETTLING_LISTENERS.remove(listenerId);
                }
            });
        });
    }

    private static SettlementRequest buildRequest(ServerPlayer listener, List<ChatRecord> unsettled) {
        UUID listenerId = listener.getUUID();
        int contextLimit = Math.max(10, Config.WITCH_SERVER.rpChatContextMessages.get());
        List<ChatRecord> heard = CHAT_LOG.stream()
                .filter(record -> record.heardBy().containsKey(listenerId))
                .sorted(Comparator.comparingLong(ChatRecord::id).reversed())
                .limit(contextLimit)
                .sorted(Comparator.comparingLong(ChatRecord::id))
                .toList();
        List<Long> settlementIds = unsettled.stream().map(ChatRecord::id).toList();
        RegisterService.CharacterTag listenerTag = RegisterService.CharacterTag.fromPlayer(listener);
        return new SettlementRequest(
                listenerId,
                listener.getGameProfile().getName(),
                listenerTag,
                WitchFactorScoreboard.getScore(listener),
                WitchFactorScoreboard.getStage(listener),
                ROLE_CONTEXT.getOrDefault(listenerTag, ROLE_CONTEXT.get(RegisterService.CharacterTag.NONE)),
                heard,
                settlementIds);
    }

    private static ReviewAttempt invokeReview(SettlementRequest request) {
        String reviewId = UUID.randomUUID().toString();
        JsonObject payload = buildPythonPayload(request);
        logReviewRequest(request, payload, reviewId);
        Optional<String> output = AnanPythonJsonBridge.request(GSON.toJson(payload),
                Config.ANAN_SERVER.pythonResolverTimeoutMs.get());
        if (output.isEmpty()) {
            logReviewError(request, reviewId, "empty_response", "Python sidecar returned no review response", "");
            return new ReviewAttempt(reviewId, Optional.empty());
        }
        try {
            JsonObject response = GSON.fromJson(output.get(), JsonObject.class);
            if (response == null || !response.has("ok") || !response.get("ok").getAsBoolean()) {
                String message = response != null && response.has("message") ? response.get("message").getAsString()
                        : "no response message";
                ManosabaMagic.LOGGER.warn("[RpWitch] LLM review rejected listener={} message={}",
                        request.listenerName(), message);
                logReviewError(request, reviewId, "review_rejected", message, output.get());
                return new ReviewAttempt(reviewId, Optional.empty());
            }
            return new ReviewAttempt(reviewId, Optional.of(SettlementResponse.fromJson(response)));
        } catch (Exception ex) {
            ManosabaMagic.LOGGER.warn("[RpWitch] LLM review parse failed listener={} raw={}",
                    request.listenerName(), output.get(), ex);
            logReviewError(request, reviewId, "parse_failed", ex.getMessage(), output.get());
            return new ReviewAttempt(reviewId, Optional.empty());
        }
    }

    private static JsonObject buildPythonPayload(SettlementRequest request) {
        JsonObject payload = new JsonObject();
        payload.addProperty("witch_factor_review", true);
        payload.addProperty("review_schema_version", REVIEW_SCHEMA_VERSION);
        payload.addProperty("llm_api_key", Config.ANAN_SERVER.pythonApiKey.get());
        payload.addProperty("llm_model", Config.ANAN_SERVER.pythonModel.get());
        payload.addProperty("llm_base_url", Config.ANAN_SERVER.pythonBaseUrl.get());
        payload.addProperty("llm_timeout_sec", Config.ANAN_SERVER.pythonLlmTimeoutSec.get());
        payload.addProperty("llm_temperature", Config.ANAN_SERVER.pythonLlmTemperature.get());
        payload.addProperty("confidence_threshold", Config.WITCH_SERVER.rpChatConfidenceThreshold.get());

        JsonObject listener = new JsonObject();
        listener.addProperty("uuid", request.listenerId().toString());
        listener.addProperty("name", request.listenerName());
        listener.addProperty("role", request.listenerTag().getTagName());
        listener.addProperty("witch_score", request.currentScore());
        listener.addProperty("witch_stage", request.currentStage());
        listener.addProperty("profile_summary", request.roleContext());
        payload.add("listener", listener);

        JsonObject reviewScope = new JsonObject();
        reviewScope.addProperty("target", "listener_only");
        reviewScope.addProperty("context_policy",
                "Only new_messages_to_settle may change this listener's witch factor; context_only_messages are history.");
        reviewScope.addProperty("distance_chat", "Every message shown here is one this listener actually heard.");
        reviewScope.addProperty("ooc_policy",
                "Judge IC/RP versus OOC from conversational intent; writing-board markers such as 【】 are not automatic OOC.");
        payload.add("review_scope", reviewScope);

        JsonArray context = new JsonArray();
        JsonArray newMessages = new JsonArray();
        JsonArray contextOnly = new JsonArray();
        JsonArray newTranscript = new JsonArray();
        JsonArray contextTranscript = new JsonArray();
        for (ChatRecord record : request.contextRecords()) {
            HeardSnapshot heard = record.heardBy().get(request.listenerId());
            if (heard == null) {
                continue;
            }
            boolean toSettle = request.settlementIds().contains(record.id());
            JsonObject item = recordToPayloadJson(record, heard, toSettle);
            context.add(item);
            String transcriptLine = recordToTranscriptLine(record, heard, toSettle);
            if (toSettle) {
                newMessages.add(item);
                newTranscript.add(transcriptLine);
            } else {
                contextOnly.add(item);
                contextTranscript.add(transcriptLine);
            }
        }
        payload.add("context_messages", context);
        payload.add("new_messages_to_settle", newMessages);
        payload.add("context_only_messages", contextOnly);
        JsonObject transcript = new JsonObject();
        transcript.addProperty("order", "chronological");
        transcript.addProperty("listener_scope", "only messages this listener heard");
        transcript.add("history_context", contextTranscript);
        transcript.add("new_settlement", newTranscript);
        payload.add("conversation_transcript_for_model", transcript);

        JsonArray ids = new JsonArray();
        request.settlementIds().forEach(ids::add);
        payload.add("settlement_message_ids", ids);
        return payload;
    }

    private static JsonObject recordToPayloadJson(ChatRecord record, HeardSnapshot heard, boolean toSettle) {
        JsonObject item = new JsonObject();
        item.addProperty("id", record.id());
        item.addProperty("timestamp", record.time());
        item.addProperty("game_time", record.gameTime());
        item.addProperty("dimension", record.dimension());
        item.addProperty("speaker_uuid", record.speakerId().toString());
        item.addProperty("speaker_name", record.speakerName());
        item.addProperty("speaker_role", record.speakerTag().getTagName());
        item.addProperty("text_heard_by_listener", heard.text());
        item.addProperty("raw_text", record.rawText());
        item.addProperty("to_settle", toSettle);
        JsonObject position = new JsonObject();
        position.addProperty("x", record.pos().x);
        position.addProperty("y", record.pos().y);
        position.addProperty("z", record.pos().z);
        item.add("speaker_pos", position);
        return item;
    }

    private static String recordToTranscriptLine(ChatRecord record, HeardSnapshot heard, boolean toSettle) {
        String phase = toSettle ? "settle" : "context";
        return "[" + phase + " id=" + record.id()
                + " t=" + record.gameTime()
                + " speaker=" + record.speakerName()
                + "/" + record.speakerTag().getTagName()
                + "] " + heard.text();
    }

    private static void applyReview(MinecraftServer server, UUID listenerId, SettlementRequest request,
            ReviewAttempt attempt) {
        Optional<SettlementResponse> responseOpt = attempt.response();
        if (responseOpt.isEmpty()) {
            scheduleRetry(server, listenerId, attempt.reviewId());
            return;
        }
        ServerPlayer listener = server.getPlayerList().getPlayer(listenerId);
        if (listener == null || listener.isRemoved()) {
            markSettled(listenerId, request.settlementIds());
            return;
        }

        SettlementResponse response = responseOpt.get();
        double threshold = Mth.clamp(Config.WITCH_SERVER.rpChatConfidenceThreshold.get(), 0.0D, 1.0D);
        int delta = response.confidence() >= threshold ? clampDelta(response.delta()) : 0;
        int before = WitchFactorScoreboard.getScore(listener);
        int after = before;
        if (delta != 0) {
            after = WitchFactorScoreboard.addScore(listener, delta);
            PacketDistributor.sendToPlayer(listener,
                    new WitchFactorDeltaHintPayload(delta > 0 ? 1 : -1,
                            Config.WITCH_SERVER.rpChatArrowDurationTicks.get()));
        }
        markSettled(listenerId, request.settlementIds());
        NEXT_RETRY_TICK.remove(listenerId);
        logSettlement(request, response, delta, before, after, threshold, attempt.reviewId());
    }

    private static int clampDelta(int delta) {
        if (delta > 0) {
            return Mth.clamp(delta, 0, Config.WITCH_SERVER.rpChatMaxIncreaseDelta.get());
        }
        if (delta < 0) {
            return Mth.clamp(delta, -Config.WITCH_SERVER.rpChatMaxDecreaseDelta.get(), 0);
        }
        return 0;
    }

    private static void markSettled(UUID listenerId, List<Long> messageIds) {
        Set<Long> ids = new HashSet<>(messageIds);
        for (ChatRecord record : CHAT_LOG) {
            if (ids.contains(record.id())) {
                record.settledFor().add(listenerId);
            }
        }
    }

    private static void scheduleRetry(MinecraftServer server, UUID listenerId, String reviewId) {
        long now = server.overworld().getGameTime();
        long retryAt = now + Math.max(20, Config.WITCH_SERVER.rpChatRetryIntervalTicks.get());
        NEXT_RETRY_TICK.put(listenerId, retryAt);
        ManosabaMagic.LOGGER.warn("[RpWitch] review pending listener={} reviewId={} retryAt={}",
                listenerId, reviewId, retryAt);
    }

    private static void logSettlement(SettlementRequest request, SettlementResponse response, int appliedDelta,
            int before, int after, double threshold, String reviewId) {
        appendJsonLine(settlementLogPath(), settlementLogJson(request, response, appliedDelta, before, after,
                threshold, reviewId));
        ManosabaMagic.LOGGER.info(
                "[RpWitch] listener={} role={} reviewId={} delta={} requested={} confidence={} score={}->{} reason={} messages={}",
                request.listenerName(), request.listenerTag().getTagName(), reviewId, appliedDelta, response.delta(),
                String.format("%.3f", response.confidence()), before, after, abbreviate(response.reason()),
                request.settlementIds());
    }

    private static JsonObject settlementLogJson(SettlementRequest request, SettlementResponse response, int appliedDelta,
            int before, int after, double threshold, String reviewId) {
        JsonObject line = new JsonObject();
        line.addProperty("type", "rp_witch_settlement");
        line.addProperty("review_schema_version", REVIEW_SCHEMA_VERSION);
        line.addProperty("review_request_id", reviewId);
        line.addProperty("time", Instant.now().toString());
        line.addProperty("listener_uuid", request.listenerId().toString());
        line.addProperty("listener_name", request.listenerName());
        line.addProperty("listener_role", request.listenerTag().getTagName());
        line.addProperty("requested_delta", response.delta());
        line.addProperty("applied_delta", appliedDelta);
        line.addProperty("confidence", response.confidence());
        line.addProperty("threshold", threshold);
        line.addProperty("score_before", before);
        line.addProperty("score_after", after);
        line.addProperty("reason", response.reason());
        JsonArray ids = new JsonArray();
        request.settlementIds().forEach(ids::add);
        line.add("settlement_message_ids", ids);
        JsonArray evidence = new JsonArray();
        response.evidenceMessageIds().forEach(evidence::add);
        line.add("evidence_message_ids", evidence);
        JsonArray tags = new JsonArray();
        response.matchedTraumaTags().forEach(tags::add);
        line.add("matched_trauma_tags", tags);
        return line;
    }

    private static void logReviewRequest(SettlementRequest request, JsonObject payload, String reviewId) {
        appendJsonLine(requestLogPath(), reviewRequestLogJson(request, payload, reviewId));
    }

    private static void logReviewError(SettlementRequest request, String reviewId, String errorType, String message,
            String rawResponse) {
        appendJsonLine(errorLogPath(), reviewErrorLogJson(request, reviewId, errorType, message, rawResponse));
    }

    private static JsonObject reviewRequestLogJson(SettlementRequest request, JsonObject payload, String reviewId) {
        JsonObject line = new JsonObject();
        line.addProperty("type", "rp_witch_review_request");
        line.addProperty("review_schema_version", REVIEW_SCHEMA_VERSION);
        line.addProperty("review_request_id", reviewId);
        line.addProperty("time", Instant.now().toString());
        line.addProperty("listener_uuid", request.listenerId().toString());
        line.addProperty("listener_name", request.listenerName());
        line.addProperty("listener_role", request.listenerTag().getTagName());
        JsonArray ids = new JsonArray();
        request.settlementIds().forEach(ids::add);
        line.add("settlement_message_ids", ids);
        JsonObject safePayload = payload.deepCopy();
        safePayload.remove("llm_api_key");
        line.add("payload", safePayload);
        return line;
    }

    private static JsonObject reviewErrorLogJson(SettlementRequest request, String reviewId, String errorType,
            String message, String rawResponse) {
        JsonObject line = new JsonObject();
        line.addProperty("type", "rp_witch_review_error");
        line.addProperty("review_schema_version", REVIEW_SCHEMA_VERSION);
        line.addProperty("review_request_id", reviewId);
        line.addProperty("time", Instant.now().toString());
        line.addProperty("listener_uuid", request.listenerId().toString());
        line.addProperty("listener_name", request.listenerName());
        line.addProperty("listener_role", request.listenerTag().getTagName());
        line.addProperty("error_type", errorType);
        line.addProperty("message", message == null ? "" : message);
        if (rawResponse != null && !rawResponse.isBlank()) {
            line.addProperty("raw_response", abbreviate(rawResponse, 2000));
        }
        JsonArray ids = new JsonArray();
        request.settlementIds().forEach(ids::add);
        line.add("settlement_message_ids", ids);
        return line;
    }

    private static List<ChatRecord> unsettledFor(UUID listenerId) {
        return CHAT_LOG.stream()
                .filter(record -> record.heardBy().containsKey(listenerId))
                .filter(record -> !record.settledFor().contains(listenerId))
                .sorted(Comparator.comparingLong(ChatRecord::id))
                .toList();
    }

    private static Set<UUID> collectListenersWithUnsettledMessages() {
        Set<UUID> out = new HashSet<>();
        for (ChatRecord record : CHAT_LOG) {
            for (UUID listenerId : record.heardBy().keySet()) {
                if (!record.settledFor().contains(listenerId)) {
                    out.add(listenerId);
                }
            }
        }
        return out;
    }

    private static Path logDir() {
        return FMLPaths.GAMEDIR.get().resolve("manosabamagic-rp");
    }

    private static Path chatLogPath() {
        return logDir().resolve("rp-chat-log.jsonl");
    }

    private static Path requestLogPath() {
        return logDir().resolve("rp-witch-review-requests.jsonl");
    }

    private static Path errorLogPath() {
        return logDir().resolve("rp-witch-review-errors.jsonl");
    }

    private static Path settlementLogPath() {
        return logDir().resolve("rp-witch-settlements.jsonl");
    }

    private static void appendJsonLine(Path path, JsonObject json) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(json) + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            ManosabaMagic.LOGGER.warn("[RpWitch] failed to append log: {}", path, ex);
        }
    }

    private static String abbreviate(String text) {
        return abbreviate(text, 160);
    }

    private static String abbreviate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, Math.max(0, maxLength - 3)) + "...";
    }

    private static int arraySize(JsonElement element) {
        return element != null && element.isJsonArray() ? element.getAsJsonArray().size() : 0;
    }

    private static boolean hasStructuredSceneFields(JsonElement element) {
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().isEmpty()) {
            return false;
        }
        JsonElement first = element.getAsJsonArray().get(0);
        if (first == null || !first.isJsonObject()) {
            return false;
        }
        JsonObject item = first.getAsJsonObject();
        return item.has("timestamp") && item.has("dimension") && item.has("speaker_pos")
                && item.has("text_heard_by_listener") && item.has("to_settle");
    }

    private static boolean hasConversationTranscript(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return false;
        }
        JsonObject transcript = element.getAsJsonObject();
        return arraySize(transcript.get("history_context")) > 0
                && arraySize(transcript.get("new_settlement")) > 0;
    }

    private static boolean hasSafeReviewRequestLog(JsonObject line) {
        if (line == null || !line.has("payload") || !line.get("payload").isJsonObject()) {
            return false;
        }
        JsonObject payload = line.getAsJsonObject("payload");
        return "rp_witch_review_request".equals(line.has("type") ? line.get("type").getAsString() : "")
                && line.has("review_request_id")
                && !payload.has("llm_api_key")
                && line.has("settlement_message_ids")
                && payload.has("listener")
                && hasConversationTranscript(payload.get("conversation_transcript_for_model"));
    }

    private static boolean hasCorrelatedReviewDiagnostics(JsonObject requestLog, JsonObject pairedLog) {
        if (requestLog == null || pairedLog == null
                || !requestLog.has("review_request_id") || !pairedLog.has("review_request_id")) {
            return false;
        }
        return requestLog.get("review_request_id").getAsString()
                .equals(pairedLog.get("review_request_id").getAsString())
                && "rp_witch_review_request".equals(requestLog.has("type") ? requestLog.get("type").getAsString() : "")
                && (isReviewSettlementLog(pairedLog) || isReviewErrorLog(pairedLog));
    }

    private static boolean isReviewSettlementLog(JsonObject log) {
        return "rp_witch_settlement".equals(log.has("type") ? log.get("type").getAsString() : "");
    }

    private static boolean isReviewErrorLog(JsonObject log) {
        return "rp_witch_review_error".equals(log.has("type") ? log.get("type").getAsString() : "")
                && log.has("error_type")
                && log.has("settlement_message_ids");
    }

    private static Map<RegisterService.CharacterTag, String> createRoleContext() {
        EnumMap<RegisterService.CharacterTag, String> map = new EnumMap<>(RegisterService.CharacterTag.class);
        map.put(RegisterService.CharacterTag.EMA,
                "樱羽艾玛：害怕孤独和被排除，创伤是朋友被逼至自杀而自己只是旁观者；被厌恶、被孤立、目睹欺凌/死亡会升高，真诚接纳和不让她独自承受才可能小幅降低。");
        map.put(RegisterService.CharacterTag.HIRO,
                "二阶堂希罗：以正确/正义为核心，创伤是朋友月代雪自杀；自杀、错误的正义、被迫面对救赎式极端选择会升高，承认误会与温和承担责任才可能小幅降低。");
        map.put(RegisterService.CharacterTag.MERURU,
                "冰上梅露露：过度忧虑自责，创伤是被大魔女抛弃；被指出抛弃、失败试验品、管理者罪责会升高，被坚定陪伴和宽恕才可能小幅降低。");
        map.put(RegisterService.CharacterTag.HANNA,
                "远野汉娜：贫困出身却扮演大小姐，创伤是被抛下和妹妹死亡的自责；离弃、贫穷羞辱、负面预言会升高，不会抛弃她的明确承诺才可能小幅降低。");
        map.put(RegisterService.CharacterTag.SHELLY,
                "橘雪莉：快乐侦探外壳下在意自己无法从心底爱人；单纯虐待话题不一定触发，逼她承认真正冷漠或失去重要关系会升高，理解她真实情感才可能小幅降低。");
        map.put(RegisterService.CharacterTag.ANAN,
                "夏目安安：回避交流，创伤是因洗脑魔法让父母成为人偶而获得幸福的代价；亲密、幸福、声音/言语失控、被爱带来的恐惧会升高，尊重距离与非强迫陪伴才可能小幅降低。");
        map.put(RegisterService.CharacterTag.LEIA,
                "莲见蕾雅：渴望被注视与认可，创伤是母亲无法看向自己；被无视、否定舞台存在、失去注视会升高，真正看见她本人而非表演才可能小幅降低。");
        map.put(RegisterService.CharacterTag.COCO,
                "泽渡可可：网络主播，创伤是捉迷藏式躲藏中目睹家人被杀，只剩祖父作为推；躲藏、被追赶、家人死亡和推被否定会升高，确认安全和与推的联系才可能小幅降低。");
        map.put(RegisterService.CharacterTag.MILIA,
                "佐伯米莉亚：温柔照顾人的辣妹，创伤是裸体照片泄露与被朋友背叛；暴露、隐私、身体羞辱、背叛会升高，尊重同意和安全边界才可能小幅降低。");
        map.put(RegisterService.CharacterTag.MAGO,
                "宝生玛格：欺诈享乐且病态期冀爱，创伤集中在“我爱你”和被爱相关言行；直接表达爱、家庭暴力记忆会升高，降低判定极严格，普通愉快互动不降低。");
        map.put(RegisterService.CharacterTag.NOA,
                "城崎诺亚：街头艺术家，创伤是自己真正拙劣的画被看见；揭露失败作品、否定真实自我会升高，接纳真正的画与弱小才可能小幅降低。");
        map.put(RegisterService.CharacterTag.NANOKA,
                "黑部奈叶香：为救姐姐复仇，创伤是被保护和有人在眼前代替自己牺牲；牺牲、保护她、姐姐残骸会升高，尊重她能自己行动并共同承担才可能小幅降低。");
        map.put(RegisterService.CharacterTag.ALISA,
                "紫藤亚里沙：粗暴外壳下渴望被接纳，创伤是受到原谅导致更深自责；被原谅、过去罪责、家人仍爱她会升高，接纳但不轻易赦免才可能小幅降低。");
        map.put(RegisterService.CharacterTag.NONE,
                "未登记角色：缺少角色资料，不应轻易改变魔女化；除非上下文明确显示强烈创伤或安抚，否则 delta 为 0。");
        return map;
    }

    private record HeardSnapshot(UUID listenerId, String listenerName, RegisterService.CharacterTag listenerTag,
            String text) {
    }

    private record ChatRecord(long id, String time, long gameTime, UUID speakerId, String speakerName,
            RegisterService.CharacterTag speakerTag, String rawText, String dimension, Vec3 pos,
            Map<UUID, HeardSnapshot> heardBy, Set<UUID> settledFor) {
        private JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("type", "rp_chat");
            json.addProperty("id", id);
            json.addProperty("time", time);
            json.addProperty("game_time", gameTime);
            json.addProperty("speaker_uuid", speakerId.toString());
            json.addProperty("speaker_name", speakerName);
            json.addProperty("speaker_role", speakerTag.getTagName());
            json.addProperty("raw_text", rawText);
            json.addProperty("dimension", dimension);
            JsonObject position = new JsonObject();
            position.addProperty("x", pos.x);
            position.addProperty("y", pos.y);
            position.addProperty("z", pos.z);
            json.add("pos", position);
            JsonArray listeners = new JsonArray();
            heardBy.values().forEach(heard -> {
                JsonObject item = new JsonObject();
                item.addProperty("uuid", heard.listenerId().toString());
                item.addProperty("name", heard.listenerName());
                item.addProperty("role", heard.listenerTag().getTagName());
                item.addProperty("text_heard", heard.text());
                listeners.add(item);
            });
            json.add("heard_by", listeners);
            return json;
        }
    }

    private record SettlementRequest(UUID listenerId, String listenerName, RegisterService.CharacterTag listenerTag,
            int currentScore, int currentStage, String roleContext, List<ChatRecord> contextRecords,
            List<Long> settlementIds) {
    }

    private record SettlementResponse(int delta, double confidence, String reason, List<String> matchedTraumaTags,
            List<Long> evidenceMessageIds) {
        private static SettlementResponse fromJson(JsonObject json) {
            return new SettlementResponse(
                    json.has("delta") ? json.get("delta").getAsInt() : 0,
                    json.has("confidence") ? json.get("confidence").getAsDouble() : 0.0D,
                    json.has("reason") ? json.get("reason").getAsString() : "",
                    readStringList(json.get("matched_trauma_tags")),
                    readLongList(json.get("evidence_message_ids")));
        }
    }

    private record ReviewAttempt(String reviewId, Optional<SettlementResponse> response) {
    }

    public record ProbeSettlementResult(int beforeScore, int afterScore, boolean changed, int remainingUnsettled) {
    }

    public record ProbePayloadShape(int contextMessages, int newMessages, int contextOnlyMessages,
            int settlementMessageIds, boolean hasStructuredSceneFields, boolean hasConversationTranscript,
            boolean hasSafeReviewRequestLog, boolean hasCorrelatedReviewDiagnostics,
            boolean hasCorrelatedReviewErrorDiagnostics) {
    }

    private static List<String> readStringList(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item != null && item.isJsonPrimitive()) {
                out.add(item.getAsString());
            }
        }
        return out;
    }

    private static List<Long> readLongList(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        List<Long> out = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item != null && item.isJsonPrimitive()) {
                try {
                    out.add(item.getAsLong());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return out;
    }
}
