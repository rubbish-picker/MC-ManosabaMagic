package com.rubbishpicker.manosabamagic.noa.mixin;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.utils.LocalImagePicker;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.noa.client.NoaAiClientState;
import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import com.rubbishpicker.manosabamagic.noa.client.gui.NoaAiPromptScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

@Pseudo
@Mixin(targets = "net.conczin.immersive_paintings.client.gui.ImmersivePaintingScreen")
public abstract class ImmersivePaintingLocalImageMixin extends Screen {

    protected ImmersivePaintingLocalImageMixin(Component title) {
        super(title);
    }

    @Shadow
    public abstract void setError(Component text);

    @Inject(method = "rebuild", at = @At("TAIL"))
    private void manosabamagic$addLocalImageButton(CallbackInfo ci) {
        if (!manosabamagic$isNewPage()) {
            return;
        }
        // 未同步时默认显示（避免误判导致有权限的人看不到按钮）
        if (GenericClientState.isKnownTag("noa") && !GenericClientState.hasTag("noa")) {
            return;
        }

        int x = width / 2 + 55;
        int y = height / 2 - 15;

        addRenderableWidget(Button.builder(
                Component.translatable("manosabamagic.gui.load_local_image"),
                btn -> manosabamagic$openPickerAsync())
                .bounds(x, y, 110, 20)
                .build());

        addRenderableWidget(Button.builder(
                Component.translatable("manosabamagic.gui.noa_ai_generate"),
                btn -> {
                    NoaAiClientState.setReturnScreen(this);
                    Minecraft.getInstance().setScreen(new NoaAiPromptScreen(this));
                })
                .bounds(x, y + 22, 110, 20)
                .build());
    }

    @Inject(method = "onFilesDrop", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$blockFileDropIfNoTag(java.util.List<java.nio.file.Path> paths, CallbackInfo ci) {
        if (paths == null || paths.isEmpty()) {
            return;
        }
        if (GenericClientState.isKnownTag("noa") && !GenericClientState.hasTag("noa")) {
            setError(Component.translatable("manosabamagic.gui.local_image_denied",
                    GenericRegistryTag.getTagName("noa")));
            ci.cancel();
        }
    }

    @Inject(method = "loadImage(Ljava/lang/String;Lnet/minecraft/resources/ResourceLocation;)Ljava/awt/image/BufferedImage;", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$blockLocalPathLoadIfNoTag(
            String path,
            ResourceLocation identifier,
            CallbackInfoReturnable<BufferedImage> cir) {
        if (path == null || path.isBlank()) {
            return;
        }

        if (!manosabamagic$isLocalPath(path)) {
            return;
        }

        if (!GenericClientState.isKnownTag("noa") || GenericClientState.hasTag("noa")) {
            return;
        }

        setError(Component.translatable("manosabamagic.gui.local_image_denied", GenericRegistryTag.getTagName("noa")));
        cir.setReturnValue(null);
    }

    private void manosabamagic$openPickerAsync() {
        Thread thread = new Thread(() -> {
            try {
                ManosabaMagic.LOGGER.debug("NOA local image picker open requested");
                File candidate = LocalImagePicker.pickImageFile().orElse(null);
                if (candidate == null) {
                    ManosabaMagic.LOGGER.debug("NOA local image picker canceled/no file selected");
                    return;
                }

                String path = candidate.getAbsolutePath();
                ManosabaMagic.LOGGER.debug("NOA local image picker selected file: {}", path);
                Minecraft.getInstance().execute(() -> manosabamagic$invokeLoadImage(path));
            } catch (Throwable t) {
                ManosabaMagic.LOGGER.warn("Failed opening local image picker", t);
                Minecraft.getInstance().execute(() -> setError(
                        Component.translatable("manosabamagic.gui.local_image_picker_failed")));
            }
        }, "manosabamagic-noa-local-image-picker");
        thread.setDaemon(true);
        thread.start();
    }

    private void manosabamagic$invokeLoadImage(String path) {
        if (GenericClientState.isKnownTag("noa") && !GenericClientState.hasTag("noa")) {
            setError(Component.translatable("manosabamagic.gui.local_image_denied",
                    GenericRegistryTag.getTagName("noa")));
            return;
        }

        try {
            Method method = this.getClass().getDeclaredMethod("loadImage", String.class);
            method.setAccessible(true);
            method.invoke(this, path);
            ManosabaMagic.LOGGER.debug("Invoked ImmersivePaintingScreen#loadImage with local file");
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed invoking ImmersivePaintingScreen#loadImage(String)", t);
            setError(Component.translatable("manosabamagic.gui.local_image_picker_failed"));
        }
    }

    private boolean manosabamagic$isNewPage() {
        try {
            Field field = this.getClass().getDeclaredField("page");
            field.setAccessible(true);
            Object pageValue = field.get(this);
            return pageValue != null && "NEW".equals(String.valueOf(pageValue).toUpperCase(Locale.ROOT));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean manosabamagic$isLocalPath(String path) {
        try {
            java.net.URI uri = new java.net.URI(path);
            String scheme = uri.getScheme();
            if (scheme == null || scheme.isBlank()) {
                return true;
            }
            if (scheme.equalsIgnoreCase("file")) {
                return true;
            }
            // Treat Windows drive letter paths like "C:\..." as local
            if (scheme.length() == 1 && path.length() > 1 && path.charAt(1) == ':') {
                return true;
            }
            return false;
        } catch (Exception e) {
            return true;
        }
    }
}
