package com.rubbishpicker.manosabamagic.mago.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.mago.client.MagoClientState;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoMarkPayload;
import com.rubbishpicker.manosabamagic.mago.type.MagoMarkAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public class MagoRadialSoundScreen extends Screen {
    private static final int WHEEL_SLOT_COUNT = 6;
    private final List<String> favoriteSoundIds = new ArrayList<>();
    private final List<String> wheelSlots = new ArrayList<>();
    private int hoveredIndex = -1;
    private boolean finalized = false;
    private static final ResourceLocation MAGO_WHEEL_TEXTURE = ResourceLocation
            .fromNamespaceAndPath(ManosabaMagic.MODID, "texture/mago/mago_wheel.png");

    public MagoRadialSoundScreen(List<String> favoriteSoundIds) {
        super(Component.literal("Mago Wheel"));
        this.favoriteSoundIds.addAll(favoriteSoundIds);
        rebuildWheelSlots();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x55_00_00_00);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.hoveredIndex = computeHoveredIndex(mouseX, mouseY);
        renderWheel(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    public void onWheelReleased() {
        if (finalized) {
            return;
        }
        finalized = true;
        finalizeSelection();
    }

    private void finalizeSelection() {
        if (hoveredIndex >= 0 && hoveredIndex < wheelSlots.size()) {
            String soundId = wheelSlots.get(hoveredIndex);
            if (soundId != null && !soundId.isBlank()) {
                PacketDistributor.sendToServer(
                        new MagoMarkPayload(MagoMarkAction.SET_SELECTED, soundId));
            }
        }
        this.onClose();
    }

    private void renderWheel(GuiGraphics graphics) {
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int outerRadius = Math.min(this.width, this.height) / 4 + 26;
        int innerRadius = Math.max(36, outerRadius / 3);

        graphics.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        int wheelDiameter = outerRadius * 2;
        drawTexturedQuad(graphics,
                MAGO_WHEEL_TEXTURE,
                centerX - outerRadius,
                centerY - outerRadius,
                wheelDiameter,
                wheelDiameter);

        int n = WHEEL_SLOT_COUNT;
        String selectedSoundId = MagoClientState.getSelectedSoundId();
        if (n > 0) {
            for (int i = 0; i < n; i++) {
                boolean hovered = (i == hoveredIndex);
                String slotSoundId = wheelSlots.get(i);
                boolean emptySlot = slotSoundId == null;
                boolean selected = !emptySlot && slotSoundId.equals(selectedSoundId);
                int base;
                int outline;
                if (emptySlot) {
                    base = hovered ? 0x33_BB_9E_EF : 0x12_00_00_00;
                    outline = 0x36_D8_C8_FF;
                } else if (selected) {
                    base = hovered ? 0xAA_C8_AA_FF : 0x88_9A_7E_EF;
                    outline = 0xEE_F5_E7_FF;
                } else {
                    base = hovered ? 0x88_AA_7C_FF : 0x22_00_00_00;
                    outline = hovered ? 0xCC_FF_FF_FF : 0x66_D8_C8_FF;
                }
                double start = (Math.PI * 2.0) * ((double) i / (double) n) - (Math.PI / 2.0);
                double end = (Math.PI * 2.0) * ((double) (i + 1) / (double) n) - (Math.PI / 2.0);
                fillAnnularSector(graphics, centerX, centerY, innerRadius, outerRadius, start, end, base);
                strokeAnnularSector(graphics, centerX, centerY, innerRadius, outerRadius, start, end, outline);
            }
        }

        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (n > 0) {
            for (int i = 0; i < n; i++) {
                double start = (Math.PI * 2.0) * ((double) i / (double) n) - (Math.PI / 2.0);
                double end = (Math.PI * 2.0) * ((double) (i + 1) / (double) n) - (Math.PI / 2.0);
                double mid = (start + end) / 2.0;
                int r = (innerRadius + outerRadius) / 2;
                int tx = (int) Math.round(centerX + Math.cos(mid) * r);
                int ty = (int) Math.round(centerY + Math.sin(mid) * r);
                String id = wheelSlots.get(i);
                if (id == null) {
                    continue;
                }
                String label = shortLabel(id);
                int w = this.font.width(label);
                graphics.drawString(this.font, label, tx - (w / 2), ty - (this.font.lineHeight / 2),
                        i == hoveredIndex ? 0xFF_FF_FF_FF : 0xCC_FF_FF_FF, true);
            }
        } else {
            Component none = Component.literal("(no favorites)");
            int w = this.font.width(none);
            graphics.drawString(this.font, none, centerX - (w / 2), centerY - 4, 0xCC_FF_FF_FF, true);
        }
    }

    private int computeHoveredIndex(int mouseX, int mouseY) {
        int n = WHEEL_SLOT_COUNT;
        if (n <= 0) {
            return -1;
        }

        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int outerRadius = Math.min(this.width, this.height) / 4 + 26;
        int innerRadius = Math.max(36, outerRadius / 3);

        double dx = mouseX - centerX;
        double dy = mouseY - centerY;
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < innerRadius || dist > outerRadius) {
            return -1;
        }

        double angle = Math.atan2(dy, dx);
        double normalized = angle + (Math.PI / 2.0);
        if (normalized < 0.0) {
            normalized += Math.PI * 2.0;
        }
        int idx = (int) Math.floor((normalized / (Math.PI * 2.0)) * (double) n);
        if (idx < 0) {
            return 0;
        }
        if (idx >= n) {
            return n - 1;
        }
        return idx;
    }

    private static String shortLabel(String soundId) {
        String displayName = MagoSoundPanelScreen.resolveDisplayName(soundId);
        return displayName.length() <= 16 ? displayName : displayName.substring(0, 16) + "...";
    }

    private void rebuildWheelSlots() {
        wheelSlots.clear();
        for (int i = 0; i < WHEEL_SLOT_COUNT; i++) {
            wheelSlots.add(i < favoriteSoundIds.size() ? favoriteSoundIds.get(i) : null);
        }
    }

    private void fillAnnularSector(GuiGraphics graphics, int cx, int cy, int innerR, int outerR, double start,
            double end, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        int steps = Math.max(10, (int) Math.ceil(Math.abs(end - start) * (double) outerR / 10.0));
        var mat = graphics.pose().last().pose();

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP,
                DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double ang = start + (end - start) * t;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            bb.addVertex(mat, (float) cx + cos * (float) outerR, (float) cy + sin * (float) outerR, 0.0F)
                    .setColor(r, g, b, a);
            bb.addVertex(mat, (float) cx + cos * (float) innerR, (float) cy + sin * (float) innerR, 0.0F)
                    .setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void strokeAnnularSector(GuiGraphics graphics, int cx, int cy, int innerR, int outerR, double start,
            double end, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int steps = Math.max(14, (int) Math.ceil(Math.abs(end - start) * (double) outerR / 8.0));
        var mat = graphics.pose().last().pose();

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < steps; i++) {
            double t0 = (double) i / (double) steps;
            double t1 = (double) (i + 1) / (double) steps;
            double a0 = start + (end - start) * t0;
            double a1 = start + (end - start) * t1;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            bb.addVertex(mat, (float) cx + c0 * (float) outerR, (float) cy + s0 * (float) outerR, 0.0F)
                    .setColor(r, g, b, a);
            bb.addVertex(mat, (float) cx + c1 * (float) outerR, (float) cy + s1 * (float) outerR, 0.0F)
                    .setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void drawTexturedQuad(GuiGraphics graphics, ResourceLocation texture, int x, int y, int w, int h) {
        graphics.flush();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        var mat = graphics.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.addVertex(mat, (float) x, (float) (y + h), 0.0F).setUv(0.0F, 1.0F);
        bb.addVertex(mat, (float) (x + w), (float) (y + h), 0.0F).setUv(1.0F, 1.0F);
        bb.addVertex(mat, (float) (x + w), (float) y, 0.0F).setUv(1.0F, 0.0F);
        bb.addVertex(mat, (float) x, (float) y, 0.0F).setUv(0.0F, 0.0F);
        BufferUploader.drawWithShader(bb.buildOrThrow());

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }
}
