package com.rubbishpicker.manosabamagic.noa.network;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.noa.ai.NoaAiPythonSidecarManager;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaAiGenerateRequestPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaAiGenerateResultPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class NoaAiServerPayloadHandler {
    private NoaAiServerPayloadHandler() {
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-noa-ai-generate");
        t.setDaemon(true);
        return t;
    });

    public static void handleGenerateOnMain(final NoaAiGenerateRequestPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!Config.NOA_SERVER.noaAiEnabled.get()) {
                PacketDistributor.sendToPlayer(player,
                        NoaAiGenerateResultPayload.fail("NOA AI is disabled on this server"));
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "noa")) {
                PacketDistributor.sendToPlayer(player,
                        NoaAiGenerateResultPayload.fail("You do not have Noa access"));
                return;
            }

            String prompt = payload.prompt() == null ? "" : payload.prompt().trim();
            if (prompt.isEmpty()) {
                PacketDistributor.sendToPlayer(player, NoaAiGenerateResultPayload.fail("Prompt is empty"));
                return;
            }
            if (prompt.length() > Config.NOA_SERVER.noaAiPromptMaxChars.get()) {
                PacketDistributor.sendToPlayer(player, NoaAiGenerateResultPayload.fail("Prompt is too long"));
                return;
            }

            List<String> imageMimes = payload.imageMimeTypes() == null ? List.of() : payload.imageMimeTypes();
            List<byte[]> imageBytesList = payload.imageBytesList() == null ? List.of() : payload.imageBytesList();
            int pairs = Math.min(imageMimes.size(), imageBytesList.size());
            if (pairs > 4) {
                pairs = 4;
            }
            for (int i = 0; i < pairs; i++) {
                byte[] bytes = imageBytesList.get(i);
                if (bytes != null && bytes.length > 8 * 1024 * 1024) {
                    PacketDistributor.sendToPlayer(player,
                            NoaAiGenerateResultPayload.fail("Reference image is too large"));
                    return;
                }
            }

            final int countFinal = pairs;
            CompletableFuture.supplyAsync(() -> generate(prompt, imageMimes, imageBytesList, countFinal), EXECUTOR)
                    .thenAccept(result -> {
                        if (player.getServer() == null) {
                            return;
                        }
                        player.getServer().execute(() -> PacketDistributor.sendToPlayer(player, result));
                    })
                    .exceptionally(error -> {
                        ManosabaMagic.LOGGER.error("NOA AI generation task failed for player {}",
                                player.getGameProfile().getName(), error);
                        if (player.getServer() != null) {
                            player.getServer().execute(() -> PacketDistributor.sendToPlayer(player,
                                    NoaAiGenerateResultPayload.fail("NOA AI request failed unexpectedly")));
                        }
                        return null;
                    });
        });
    }

    private static NoaAiGenerateResultPayload generate(String prompt, List<String> imageMimes,
            List<byte[]> imageBytesList, int count) {
        String apiKey = Config.NOA_SERVER.noaAiApiKey.get();
        if (apiKey == null || apiKey.isBlank()) {
            return NoaAiGenerateResultPayload.fail("NOA AI API key is not configured");
        }

        java.util.ArrayList<String> dataUrls = new java.util.ArrayList<>(Math.max(0, count));
        for (int i = 0; i < count; i++) {
            byte[] imageBytes = imageBytesList.get(i);
            if (imageBytes == null || imageBytes.length == 0) {
                continue;
            }
            String imageMime = imageMimes.get(i);
            String mime = (imageMime == null || imageMime.isBlank()) ? "image/png" : imageMime;
            dataUrls.add("data:" + mime + ";base64," + Base64.getEncoder().encodeToString(imageBytes));
        }

        NoaAiPythonSidecarManager.NoaImageRequest request = new NoaAiPythonSidecarManager.NoaImageRequest(
                prompt,
                apiKey,
                Config.NOA_SERVER.noaAiModel.get(),
                Config.NOA_SERVER.noaAiBaseUrl.get(),
                Config.NOA_SERVER.noaAiImageSize.get(),
                Config.NOA_SERVER.noaAiResponseFormat.get(),
                dataUrls,
                Config.NOA_SERVER.noaAiTimeoutMs.get());

        Optional<NoaAiPythonSidecarManager.NoaImageResult> resultOpt = NoaAiPythonSidecarManager.request(request,
                Config.NOA_SERVER.noaAiTimeoutMs.get());
        if (resultOpt.isEmpty()) {
            return NoaAiGenerateResultPayload.fail("NOA AI request failed: sidecar unavailable or timeout");
        }

        NoaAiPythonSidecarManager.NoaImageResult result = resultOpt.get();
        if (!result.ok) {
            return NoaAiGenerateResultPayload.fail(
                    result.message == null || result.message.isBlank() ? "NOA AI generation failed" : result.message);
        }
        if (result.image_base64 == null || result.image_base64.isBlank()) {
            return NoaAiGenerateResultPayload.fail("NOA AI returned empty image");
        }

        try {
            byte[] bytes = Base64.getDecoder().decode(result.image_base64);
            if (bytes.length == 0) {
                return NoaAiGenerateResultPayload.fail("NOA AI returned empty binary image");
            }
            ManosabaMagic.LOGGER.debug("NOA AI image generated successfully");
            return new NoaAiGenerateResultPayload(true, "ok", bytes);
        } catch (IllegalArgumentException ex) {
            return NoaAiGenerateResultPayload.fail("NOA AI returned invalid base64 image");
        }
    }
}
