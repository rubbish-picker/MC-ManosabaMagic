package com.rubbishpicker.manosabamagic.anan;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.anan.spell.AnanSpellPlan;
import com.rubbishpicker.manosabamagic.anan.spell.AnanSpellRequest;
import com.rubbishpicker.manosabamagic.anan.spell.AnanSpellResolver;
import com.rubbishpicker.manosabamagic.anan.spell.AnanSpellResolverPipeline;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * V1 entrypoint: chat message triggers Anan's area spell.
 */
public final class AnanChatTriggerService {
    private AnanChatTriggerService() {
    }

    private static final AnanSpellResolverPipeline RESOLVER_PIPELINE = new AnanSpellResolverPipeline();
    private static final ExecutorService RESOLVE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-anan-resolve");
        t.setDaemon(true);
        return t;
    });

    /**
     * Extension point for future LLM + tool_call + cache + RAG resolvers.
     * Resolvers are inserted before the V1 keyword fallback.
     */
    public static void registerResolver(AnanSpellResolver resolver) {
        RESOLVER_PIPELINE.registerResolverBeforeKeyword(resolver);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onServerChat(ServerChatEvent event) {
        ServerPlayer caster = event.getPlayer();
        if (caster == null) {
            return;
        }
        if (!GenericRegistryTag.hasTag(caster, "anan")) {
            return;
        }

        String rawText = event.getRawText();
        if (rawText == null || rawText.isBlank()) {
            return;
        }
        if (containsWritingBoardMarker(rawText)) {
            ManosabaMagic.LOGGER.debug("Anan spell ignored: player={} reason=writing_board_marker chars={}",
                    caster.getGameProfile().getName(), rawText.length());
            return;
        }

        UUID casterId = caster.getUUID();
        String playerName = caster.getGameProfile().getName();
        long gameTime = caster.level().getGameTime();
        var server = caster.getServer();
        if (server == null) {
            return;
        }

        AnanSpellRequest request = new AnanSpellRequest(caster, rawText, gameTime);
        Optional<AnanSpellPlan> localPlanOpt;
        try {
            localPlanOpt = RESOLVER_PIPELINE.resolveLocalRule(request);
        } catch (Exception ex) {
            ManosabaMagic.LOGGER.warn("Anan local spell resolve failed: player={} text={}", playerName, rawText, ex);
            localPlanOpt = Optional.empty();
        }

        if (localPlanOpt.isPresent()) {
            handleResolvedPlan(server, casterId, playerName, rawText, localPlanOpt);
            return;
        }

        RESOLVE_EXECUTOR.submit(() -> {
            Optional<AnanSpellPlan> planOpt;
            try {
                planOpt = RESOLVER_PIPELINE.resolveRemoteFallback(request);
            } catch (Exception ex) {
                ManosabaMagic.LOGGER.warn("Anan spell resolve failed: player={} text={}", playerName, rawText, ex);
                return;
            }

            server.execute(() -> handleResolvedPlan(server, casterId, playerName, rawText, planOpt));
        });
    }

    private static void handleResolvedPlan(net.minecraft.server.MinecraftServer server, UUID casterId,
            String playerName, String rawText,
            Optional<AnanSpellPlan> planOpt) {
        ServerPlayer caster = server.getPlayerList().getPlayer(casterId);
        if (caster == null || caster.isRemoved() || caster.isDeadOrDying()) {
            return;
        }
        if (!GenericRegistryTag.hasTag(caster, "anan")) {
            return;
        }
        if (planOpt.isEmpty()) {
            ManosabaMagic.LOGGER.debug("Anan spell ignored: player={} reason=no_resolver_match chars={}",
                    playerName, rawText.length());
            return;
        }

        AnanSpellPlan plan = planOpt.get();
        String invokeMode = resolveInvokeMode(plan.source());
        String callSummary = formatFunctionCalls(plan);
        if (AnanMindControlService.tryActivate(caster, plan)) {
            caster.displayClientMessage(Component.literal("§b安安技能已触发"), true);
            ManosabaMagic.LOGGER.info(
                    "Anan spell cast: player={} mode={} source={} confidence={} calls={}",
                    playerName, invokeMode, plan.source(), plan.confidence(), abbreviateLogValue(callSummary));
        } else {
            caster.displayClientMessage(Component.literal("§7安安技能未生效"), true);
            ManosabaMagic.LOGGER.info(
                    "Anan spell rejected: player={} mode={} source={} confidence={} calls={}",
                    playerName, invokeMode, plan.source(), plan.confidence(), abbreviateLogValue(callSummary));
        }
    }

    private static String resolveInvokeMode(String source) {
        if (source == null || source.isBlank()) {
            return "unknown";
        }
        if (source.startsWith("keyword:") || source.startsWith("prefix:")) {
            return "rule";
        }
        if (source.contains("vector_local")) {
            return "emb local";
        }
        if (source.contains("vector_remote")) {
            return "emb remote";
        }
        if (source.contains("vector_cache")) {
            return "emb cache";
        }
        if (source.contains("llm")) {
            return "llm";
        }
        return "unknown";
    }

    private static String formatFunctionCalls(AnanSpellPlan plan) {
        return plan.functionCalls().stream()
                .map(call -> call.name() + formatArgs(call.args()))
                .collect(Collectors.joining("; "));
    }

    private static String formatArgs(Map<String, String> args) {
        if (args == null || args.isEmpty()) {
            return "()";
        }
        String joined = args.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining(","));
        return "(" + joined + ")";
    }

    private static String abbreviateLogValue(String value) {
        if (value == null || value.length() <= 160) {
            return value;
        }
        return value.substring(0, 157) + "...";
    }

    static boolean shouldResolveChatForAutomation(String rawText) {
        return rawText != null && !rawText.isBlank() && !containsWritingBoardMarker(rawText);
    }

    private static boolean containsWritingBoardMarker(String rawText) {
        if (rawText == null) {
            return false;
        }
        int open = rawText.indexOf('【');
        if (open < 0) {
            return false;
        }
        return rawText.indexOf('】', open + 1) >= 0;
    }
}
