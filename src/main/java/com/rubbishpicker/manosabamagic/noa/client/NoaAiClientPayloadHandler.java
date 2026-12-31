package com.rubbishpicker.manosabamagic.noa.client;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.noa.client.gui.NoaAiPromptScreen;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaAiGenerateResultPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
public final class NoaAiClientPayloadHandler {
    private NoaAiClientPayloadHandler() {
    }

    public static void handleGenerateResultOnMain(final NoaAiGenerateResultPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            NoaAiClientState.setGenerating(false);
            Minecraft mc = Minecraft.getInstance();
            if (payload == null || !payload.ok()) {
                String msg = payload == null ? "Noa AI generation failed"
                        : (payload.message() == null || payload.message().isBlank() ? "Noa AI generation failed"
                                : payload.message());
                NoaAiClientState.setLastMessage(msg);
                if (mc.gui != null) {
                    mc.gui.setOverlayMessage(Component.literal(msg), false);
                }
                return;
            }

            byte[] imageBytes = payload.imageBytes();
            if (imageBytes == null || imageBytes.length == 0) {
                NoaAiClientState.setLastMessage("Noa AI returned empty image");
                return;
            }

            Path out = saveGeneratedImage(imageBytes);
            if (out == null) {
                NoaAiClientState.setLastMessage("Failed to save generated image");
                return;
            }
            NoaAiClientState.setLastMessage(Component.translatable("manosabamagic.gui.noa_ai_generated_saved",
                    out.getFileName().toString()).getString());

            Screen target = mc.screen;
            if (target instanceof NoaAiPromptScreen) {
                Screen returnScreen = NoaAiClientState.getReturnScreen();
                if (returnScreen != null) {
                    mc.setScreen(returnScreen);
                    target = returnScreen;
                }
            }

            if (target != null && isImmersivePaintingScreen(target)) {
                if (invokeLoadImage(target, out.toAbsolutePath().toString())) {
                    if (mc.gui != null) {
                        mc.gui.setOverlayMessage(
                                Component.translatable("manosabamagic.gui.noa_ai_generated_loaded"), false);
                    }
                } else if (mc.gui != null) {
                    mc.gui.setOverlayMessage(
                            Component.translatable("manosabamagic.gui.noa_ai_generated_saved_not_loaded"), false);
                }
            } else if (mc.gui != null) {
                mc.gui.setOverlayMessage(
                        Component.translatable("manosabamagic.gui.noa_ai_generated_saved_not_loaded"), false);
            }
        });
    }

    private static Path saveGeneratedImage(byte[] bytes) {
        try {
            Path dir = Path.of("config", ManosabaMagic.MODID, "noa_ai_cache");
            Files.createDirectories(dir);
            String fileName = "generated_" + System.currentTimeMillis() + ".png";
            Path out = dir.resolve(fileName);
            Files.write(out, bytes);
            return out;
        } catch (Exception ex) {
            ManosabaMagic.LOGGER.warn("Failed writing NOA generated image", ex);
            return null;
        }
    }

    private static boolean invokeLoadImage(Screen screen, String path) {
        try {
            Method method = screen.getClass().getDeclaredMethod("loadImage", String.class);
            method.setAccessible(true);
            method.invoke(screen, path);
            return true;
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed invoking ImmersivePaintingScreen#loadImage(String)", t);
            return false;
        }
    }

    private static boolean isImmersivePaintingScreen(Screen screen) {
        return screen.getClass().getName().equals("net.conczin.immersive_paintings.client.gui.ImmersivePaintingScreen");
    }
}
