package com.rubbishpicker.manosabamagic.noa.client.gui;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.utils.LocalImagePicker;
import com.rubbishpicker.manosabamagic.noa.client.NoaAiClientState;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaAiGenerateRequestPayload;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class NoaAiPromptScreen extends Screen {
    private static final int MAX_REFERENCE_IMAGES = 4;
    private static final int MAX_REFERENCE_BYTES = 8 * 1024 * 1024;

    private final Screen returnScreen;
    private EditBox promptInput;
    private Button generateButton;
    private Button cancelButton;
    private Button attachButton;
    private Button clearAllButton;
    private final List<Button> removeButtons = new ArrayList<>();
    private final List<AttachedImage> attachedImages = new ArrayList<>();
    private int promptWidth;
    private int previewStartX;
    private int previewY;
    private int previewSlotSize;
    private int removeButtonY;
    private int titleY;
    private int messageY;
    private int selectedCountY;

    public NoaAiPromptScreen(Screen returnScreen) {
        super(Component.translatable("manosabamagic.gui.noa_ai_prompt_title"));
        this.returnScreen = returnScreen;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        this.promptWidth = Math.max(180, Math.min(300, this.width - 20));
        int contentTop = Math.max(8, (this.height - 164) / 2);
        this.titleY = contentTop;
        int promptY = contentTop + 16;
        int actionY = promptY + 24;
        this.messageY = actionY + 24;
        this.selectedCountY = this.messageY + 12;
        computePreviewLayout(contentTop);

        this.promptInput = new EditBox(this.font, centerX - (promptWidth / 2), promptY, promptWidth, 20,
                Component.translatable("manosabamagic.gui.noa_ai_prompt_hint"));
        this.promptInput.setMaxLength(400);
        this.promptInput.setHint(Component.translatable("manosabamagic.gui.noa_ai_prompt_hint"));
        this.addRenderableWidget(this.promptInput);

        int actionGap = 4;
        int actionWidth = Math.max(56, (promptWidth - actionGap * 2) / 3);
        int actionStartX = centerX - (promptWidth / 2);
        this.generateButton = this.addRenderableWidget(Button.builder(
                Component.translatable("manosabamagic.gui.noa_ai_generate"),
                btn -> submitPrompt()).bounds(actionStartX, actionY, actionWidth, 20).build());

        this.attachButton = this.addRenderableWidget(Button.builder(
                Component.translatable("manosabamagic.gui.noa_ai_attach_image"),
                btn -> chooseReferenceImage()).bounds(actionStartX + actionWidth + actionGap, actionY, actionWidth, 20)
                .build());

        this.clearAllButton = this.addRenderableWidget(Button.builder(
                Component.translatable("manosabamagic.gui.noa_ai_clear_all"),
                btn -> clearAllAttachedImages())
                .bounds(actionStartX + (actionWidth + actionGap) * 2, actionY, actionWidth, 20).build());

        this.cancelButton = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.back"),
                btn -> onClose()).bounds(8, 8, 80, 20).build());

        for (int i = 0; i < MAX_REFERENCE_IMAGES; i++) {
            final int slot = i;
            Button removeBtn = this.addRenderableWidget(Button.builder(
                    Component.translatable("manosabamagic.gui.noa_ai_remove_ref"),
                    btn -> removeAttachedImage(slot)).bounds(
                            getPreviewSlotX(slot),
                            removeButtonY,
                            previewSlotSize,
                            20)
                    .build());
            this.removeButtons.add(removeBtn);
        }

        updateButtons();
    }

    @Override
    public void tick() {
        super.tick();
        updateButtons();
    }

    private void submitPrompt() {
        if (NoaAiClientState.isGenerating()) {
            return;
        }
        String prompt = this.promptInput == null ? "" : this.promptInput.getValue().trim();
        if (prompt.isEmpty()) {
            NoaAiClientState.setLastMessage(
                    Component.translatable("manosabamagic.gui.noa_ai_error_prompt_empty").getString());
            return;
        }

        List<String> mimeTypes = new ArrayList<>(attachedImages.size());
        List<byte[]> bytesList = new ArrayList<>(attachedImages.size());
        for (AttachedImage attached : attachedImages) {
            mimeTypes.add(attached.mimeType);
            bytesList.add(attached.bytes);
        }

        NoaAiClientState.setGenerating(true);
        NoaAiClientState.setLastMessage(Component.translatable("manosabamagic.gui.noa_ai_generating").getString());
        PacketDistributor.sendToServer(new NoaAiGenerateRequestPayload(prompt, mimeTypes, bytesList));
        updateButtons();
    }

    private void chooseReferenceImage() {
        Thread thread = new Thread(() -> {
            try {
                ManosabaMagic.LOGGER.debug("NOA AI reference picker open requested (multi=true)");
                List<File> selected = LocalImagePicker.pickImageFiles(true);
                if (selected.isEmpty()) {
                    ManosabaMagic.LOGGER.debug("NOA AI reference picker canceled/no files selected");
                    return;
                }
                ManosabaMagic.LOGGER.debug("NOA AI reference picker selectedCount={}", selected.size());
                List<PreparedImage> prepared = new ArrayList<>();
                for (File candidate : selected) {
                    if (prepared.size() >= MAX_REFERENCE_IMAGES) {
                        break;
                    }
                    byte[] bytes = Files.readAllBytes(candidate.toPath());
                    if (bytes.length == 0 || bytes.length > MAX_REFERENCE_BYTES) {
                        ManosabaMagic.LOGGER.warn("NOA AI reference skipped (size invalid): {} bytes={}",
                                candidate.getAbsolutePath(), bytes.length);
                        continue;
                    }
                    prepared.add(new PreparedImage(bytes, detectMimeType(candidate.getName()), candidate.getName()));
                    ManosabaMagic.LOGGER.debug("NOA AI reference prepared: {}", candidate.getAbsolutePath());
                }

                Minecraft.getInstance().execute(() -> {
                    int added = 0;
                    for (PreparedImage p : prepared) {
                        if (attachedImages.size() >= MAX_REFERENCE_IMAGES) {
                            break;
                        }
                        AttachedImage attached = createAttachedImage(p);
                        if (attached != null) {
                            attachedImages.add(attached);
                            added++;
                        }
                    }

                    if (added > 0) {
                        ManosabaMagic.LOGGER.debug("NOA AI references added: now={} added={}", attachedImages.size(),
                                added);
                        NoaAiClientState.setLastMessage(Component
                                .translatable("manosabamagic.gui.noa_ai_attach_ok_multi", attachedImages.size())
                                .getString());
                    } else {
                        ManosabaMagic.LOGGER.warn("NOA AI reference add failed: no valid images");
                        NoaAiClientState.setLastMessage(
                                Component.translatable("manosabamagic.gui.noa_ai_attach_failed").getString());
                    }
                    updateButtons();
                });
            } catch (Throwable t) {
                ManosabaMagic.LOGGER.warn("NOA AI reference picker failed", t);
                Minecraft.getInstance().execute(() -> NoaAiClientState
                        .setLastMessage(Component.translatable("manosabamagic.gui.noa_ai_attach_failed").getString()));
            }
        }, "manosabamagic-noa-ai-image-picker");
        thread.setDaemon(true);
        thread.start();
    }

    private AttachedImage createAttachedImage(PreparedImage prepared) {
        try {
            NativeImage nativeImage = NativeImage.read(new ByteArrayInputStream(prepared.bytes));
            ResourceLocation textureId = ResourceLocation.fromNamespaceAndPath(
                    ManosabaMagic.MODID,
                    "noa_ai_preview_" + System.nanoTime());
            Minecraft.getInstance().getTextureManager().register(textureId, new DynamicTexture(nativeImage));
            return new AttachedImage(prepared.bytes, prepared.mimeType, prepared.name, textureId);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void removeAttachedImage(int index) {
        if (index < 0 || index >= attachedImages.size()) {
            return;
        }
        AttachedImage removed = attachedImages.remove(index);
        releaseTexture(removed.textureId);
        ManosabaMagic.LOGGER.debug("NOA AI reference removed: name={} remain={}", removed.name, attachedImages.size());
        NoaAiClientState.setLastMessage(Component.translatable("manosabamagic.gui.noa_ai_remove_ok").getString());
        updateButtons();
    }

    private void clearAllAttachedImages() {
        for (AttachedImage attached : attachedImages) {
            releaseTexture(attached.textureId);
        }
        if (!attachedImages.isEmpty()) {
            ManosabaMagic.LOGGER.debug("NOA AI references cleared: previousCount={}", attachedImages.size());
        }
        attachedImages.clear();
        NoaAiClientState.setLastMessage(Component.translatable("manosabamagic.gui.noa_ai_clear_ok").getString());
        updateButtons();
    }

    private static void releaseTexture(ResourceLocation textureId) {
        if (textureId == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }
        mc.getTextureManager().release(textureId);
    }

    private void updateButtons() {
        boolean generating = NoaAiClientState.isGenerating();
        int maxButtons = Math.min(MAX_REFERENCE_IMAGES, removeButtons.size());
        for (int i = 0; i < maxButtons; i++) {
            Button b = removeButtons.get(i);
            b.setX(getPreviewSlotX(i));
            b.setY(removeButtonY);
        }
        if (this.generateButton != null) {
            this.generateButton.active = !generating;
        }
        if (this.cancelButton != null) {
            this.cancelButton.active = !generating;
        }
        if (this.attachButton != null) {
            this.attachButton.active = !generating && this.attachedImages.size() < MAX_REFERENCE_IMAGES;
        }
        if (this.clearAllButton != null) {
            this.clearAllButton.active = !generating && !this.attachedImages.isEmpty();
        }
        if (this.promptInput != null) {
            this.promptInput.setEditable(!generating);
        }
        for (int i = 0; i < maxButtons; i++) {
            Button b = removeButtons.get(i);
            b.active = !generating && i < attachedImages.size();
            b.visible = i < attachedImages.size();
        }
    }

    private static String detectMimeType(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int centerX = this.width / 2;
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("manosabamagic.gui.noa_ai_prompt_title"),
                centerX,
                titleY,
                0xFFFFFF);

        String message = NoaAiClientState.getLastMessage();
        if (message != null && !message.isBlank()) {
            guiGraphics.drawCenteredString(this.font, message, centerX, messageY, 0xA0A0A0);
        }

        guiGraphics.drawCenteredString(this.font,
                Component.translatable("manosabamagic.gui.noa_ai_attach_selected_multi", attachedImages.size()),
                centerX,
                selectedCountY,
                0x70C0FF);

        for (int i = 0; i < attachedImages.size(); i++) {
            AttachedImage attached = attachedImages.get(i);
            int x = getPreviewSlotX(i);
            int y = previewY;
            guiGraphics.fill(x - 1, y - 1, x + previewSlotSize + 1, y + previewSlotSize + 1, 0xFF2A2A2A);
            guiGraphics.blit(attached.textureId, x, y, 0, 0, previewSlotSize, previewSlotSize, 64, 64);
        }
    }

    private void computePreviewLayout(int contentTop) {
        int slotGap = 4;
        int availableWidth = Math.max(0, this.width - 16);
        int maxSlotWidth = (availableWidth - slotGap * (MAX_REFERENCE_IMAGES - 1)) / MAX_REFERENCE_IMAGES;
        this.previewSlotSize = Mth.clamp(maxSlotWidth, 32, 72);
        int rowWidth = previewSlotSize * MAX_REFERENCE_IMAGES + slotGap * (MAX_REFERENCE_IMAGES - 1);
        this.previewStartX = (this.width - rowWidth) / 2;
        this.previewY = contentTop + 60;
        this.removeButtonY = previewY + previewSlotSize + 4;
    }

    private int getPreviewSlotX(int index) {
        return previewStartX + index * (previewSlotSize + 4);
    }

    @Override
    public void onClose() {
        clearAllAttachedImages();
        Minecraft.getInstance().setScreen(this.returnScreen);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !NoaAiClientState.isGenerating();
    }

    private record PreparedImage(byte[] bytes, String mimeType, String name) {
    }

    private record AttachedImage(byte[] bytes, String mimeType, String name, ResourceLocation textureId) {
    }
}
