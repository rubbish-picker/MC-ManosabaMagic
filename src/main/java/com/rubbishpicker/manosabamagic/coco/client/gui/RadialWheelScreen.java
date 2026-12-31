package com.rubbishpicker.manosabamagic.coco.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.coco.client.CocoClientState;
import com.rubbishpicker.manosabamagic.coco.network.payload.SelectTargetPayload;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import com.rubbishpicker.manosabamagic.common.KeyMappings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public class RadialWheelScreen extends Screen {
    private final List<UUID> watcherIds = new ArrayList<>();
    private final List<UUID> wheelIds = new ArrayList<>();
    private int hoveredIndex = -1;
    private boolean finalized = false;

    private static final int MAX_WHEEL_TARGETS = 5;
    private static final int WHEEL_SLOT_COUNT = 6;
    private static final UUID OVERFLOW_SENTINEL = new UUID(0L, 0L);
    private static final ResourceLocation COCO_WHEEL_TEXTURE = ResourceLocation
            .fromNamespaceAndPath(ManosabaMagic.MODID, "texture/coco/coco_wheel.png");

    public RadialWheelScreen() {
        super(Component.literal("COCO"));
        CocoMenuBlurGuard.acquire();
        watcherIds.addAll(CocoClientState.getWatchersView());

        // 尽量按“距离最近优先”排序（也兼容你在 scan 时已排好序的情况：这里是兜底/微调）
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            watcherIds.sort(Comparator.<UUID>comparingDouble(id -> {
                Player p = mc.level.getPlayerByUUID(id);
                if (p == null) {
                    return Double.POSITIVE_INFINITY;
                }
                return mc.player.distanceToSqr(p);
            }).thenComparing(this::resolveName));
        } else {
            watcherIds.sort(Comparator.comparing(this::resolveName));
        }

        rebuildWheelIds();
    }

    @Override
    public void removed() {
        super.removed();
        CocoMenuBlurGuard.release();
    }

    @Override
    protected void init() {
        super.init();

        // 轮盘完全自绘，不使用 Button 组件
        this.clearWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 覆盖默认实现：默认背景 stratum 可能会调用 blurBeforeThisStratum 导致模糊。
        graphics.fill(0, 0, this.width, this.height, 0x66_00_00_00);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.hoveredIndex = computeHoveredIndex(mouseX, mouseY);
        renderWheel(graphics, mouseX, mouseY);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 轮盘本身不需要点击：在松开 V 的瞬间根据鼠标位置决定。
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            closeSelection();
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /**
     * 由外部（ClientTick）在“轮盘键松开”时调用，避免 Screen 打开时 KeyMapping 状态不稳定。
     */
    public void onWheelReleased() {
        if (finalized) {
            return;
        }
        finalized = true;
        finalizeSelectionOnRelease();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void select(UUID id) {
        PacketDistributor.sendToServer(new SelectTargetPayload(Optional.of(id)));
    }

    private void closeSelection() {
        PacketDistributor.sendToServer(new SelectTargetPayload(Optional.empty()));
    }

    private void renderWheel(GuiGraphics graphics, int mouseX, int mouseY) {
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        int outerRadius = getOuterRadius();
        int innerRadius = getInnerRadius();
        int closeRadius = getCloseRadius();

        // 使用 BufferBuilder 画扇形需要先 flush 掉 GUI 的 batch
        graphics.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        int wheelDiameter = outerRadius * 2;
        drawTexturedQuad(graphics,
                COCO_WHEEL_TEXTURE,
                centerX - outerRadius,
                centerY - outerRadius,
                wheelDiameter,
                wheelDiameter);

        int n = WHEEL_SLOT_COUNT;
        if (n > 0) {
            UUID selectedId = CocoClientState.getPipTarget().orElse(null);
            for (int i = 0; i < n; i++) {
                boolean hovered = (i == this.hoveredIndex);

                UUID entry = (i < wheelIds.size()) ? wheelIds.get(i) : null;
                boolean emptySlot = entry == null;
                boolean isOverflow = OVERFLOW_SENTINEL.equals(entry);
                boolean selected = !emptySlot && !isOverflow && entry.equals(selectedId);

                int base;
                int outline;
                if (emptySlot) {
                    base = hovered ? 0x33_FF_AA_66 : 0x12_00_00_00;
                    outline = 0x33_FF_CE_AA;
                } else if (isOverflow) {
                    base = hovered ? 0x66_FF_D3_82 : 0x26_00_00_00;
                    outline = hovered ? 0xCC_FF_FF_FF : 0x55_FF_FF_FF;
                } else {
                    if (selected) {
                        base = hovered ? 0xAA_FF_B56A : 0x88_FF_9E_52;
                        outline = 0xEE_FF_F2_DA;
                    } else {
                        base = hovered ? 0x88_FF_AA_55 : 0x22_00_00_00;
                        outline = hovered ? 0xCC_FF_FF_FF : 0x66_FF_D7_B5;
                    }
                }

                double start = (Math.PI * 2.0) * ((double) i / (double) n) - (Math.PI / 2.0);
                double end = (Math.PI * 2.0) * ((double) (i + 1) / (double) n) - (Math.PI / 2.0);

                fillAnnularSector(graphics, centerX, centerY, innerRadius, outerRadius, start, end, base);
                strokeAnnularSector(graphics, centerX, centerY, innerRadius, outerRadius, start, end, outline);
            }
        }

        // 中心 Close 圆
        boolean closeHovered = isMouseInCircle(mouseX, mouseY, centerX, centerY, closeRadius);
        int closeFill = closeHovered ? 0xCC_CC_55_55 : 0x99_22_22_22;
        int closeRing = closeHovered ? 0xFF_FF_FF_FF : 0x88_FF_FF_FF;
        fillCircle(graphics, centerX, centerY, closeRadius, closeFill);
        strokeCircle(graphics, centerX, centerY, closeRadius, closeRing);

        // 恢复 GUI 常用状态
        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 文本：玩家名/省略号 + 中心提示
        if (n > 0) {
            for (int i = 0; i < n; i++) {
                double start = (Math.PI * 2.0) * ((double) i / (double) n) - (Math.PI / 2.0);
                double end = (Math.PI * 2.0) * ((double) (i + 1) / (double) n) - (Math.PI / 2.0);
                double mid = (start + end) / 2.0;
                int r = (innerRadius + outerRadius) / 2;
                int tx = (int) Math.round(centerX + Math.cos(mid) * r);
                int ty = (int) Math.round(centerY + Math.sin(mid) * r);

                UUID entry = (i < wheelIds.size()) ? wheelIds.get(i) : null;
                if (entry == null) {
                    continue;
                }
                Component label = OVERFLOW_SENTINEL.equals(entry)
                        ? Component.literal("...")
                        : Component.literal(resolveName(entry));
                int w = this.font.width(label);
                int color = (i == this.hoveredIndex) ? 0xFF_EE_FF_FF : 0xEE_FF_FF_FF;
                graphics.drawString(this.font, label, tx - (w / 2), ty - (this.font.lineHeight / 2), color, true);
            }
        } else {
            Component none = Component.literal("(no targets)");
            int w = this.font.width(none);
            graphics.drawString(this.font, none, centerX - (w / 2), centerY - outerRadius - 14, 0xCC_FF_FF_FF, true);
        }

        MutableComponent hint = Component.literal("松开 ");
        if (KeyMappings.USE_MAGIC != null) {
            hint.append(KeyMappings.USE_MAGIC.getTranslatedKeyMessage());
        } else {
            hint.append(Component.literal("V"));
        }
        int cw = this.font.width(hint);
        graphics.drawString(this.font, hint, centerX - (cw / 2), centerY - (this.font.lineHeight / 2),
                0xFF_FF_FF_FF, true);
    }

    private int getOuterRadius() {
        return Math.min(this.width, this.height) / 4 + 36;
    }

    private int getInnerRadius() {
        return Math.max(42, getOuterRadius() / 3);
    }

    private int getCloseRadius() {
        return Math.max(26, getInnerRadius() - 10);
    }

    private int computeHoveredIndex(int mouseX, int mouseY) {
        int n = WHEEL_SLOT_COUNT;
        if (n <= 0) {
            return -1;
        }

        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int outerRadius = getOuterRadius();
        int innerRadius = getInnerRadius();
        int closeRadius = getCloseRadius();

        double dx = (double) mouseX - (double) centerX;
        double dy = (double) mouseY - (double) centerY;
        double dist = Math.sqrt(dx * dx + dy * dy);

        if (dist <= closeRadius || dist < innerRadius || dist > outerRadius) {
            return -1;
        }

        // 以“正上方”为 0 角度，顺时针增加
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

    private void finalizeSelectionOnRelease() {
        Minecraft mc = Minecraft.getInstance();

        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int outerRadius = getOuterRadius();
        int innerRadius = getInnerRadius();
        int closeRadius = getCloseRadius();

        double mouseX = mc.mouseHandler.xpos() * (double) this.width / (double) mc.getWindow().getScreenWidth();
        double mouseY = mc.mouseHandler.ypos() * (double) this.height / (double) mc.getWindow().getScreenHeight();

        double dx = mouseX - centerX;
        double dy = mouseY - centerY;
        double dist = Math.sqrt(dx * dx + dy * dy);

        // 中心/外侧/空白区域：取消
        if (dist <= closeRadius || dist < innerRadius || dist > outerRadius) {
            closeSelection();
            this.onClose();
            return;
        }

        int idx = computeHoveredIndex((int) Math.round(mouseX), (int) Math.round(mouseY));
        if (idx < 0 || idx >= wheelIds.size()) {
            closeSelection();
            this.onClose();
            return;
        }

        UUID entry = wheelIds.get(idx);
        if (OVERFLOW_SENTINEL.equals(entry)) {
            mc.setScreen(new WatcherListScreen(watcherIds));
            return;
        }

        select(entry);
        this.onClose();
    }

    private void rebuildWheelIds() {
        wheelIds.clear();
        int total = watcherIds.size();
        if (total <= MAX_WHEEL_TARGETS) {
            wheelIds.addAll(watcherIds);
            return;
        }

        wheelIds.addAll(watcherIds.subList(0, MAX_WHEEL_TARGETS));
        wheelIds.add(OVERFLOW_SENTINEL);
    }

    private boolean isMouseInCircle(int mouseX, int mouseY, int cx, int cy, int radius) {
        int dx = mouseX - cx;
        int dy = mouseY - cy;
        return (dx * dx + dy * dy) <= (radius * radius);
    }

    private void fillAnnularSector(GuiGraphics graphics, int cx, int cy, int innerR, int outerR, double start,
            double end, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = (argb) & 0xFF;

        int steps = Math.max(10, (int) Math.ceil(Math.abs(end - start) * (double) outerR / 10.0));
        var mat = graphics.pose().last().pose();

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP,
                DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double ang = start + (end - start) * t;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);

            bb.addVertex(mat, (float) cx + cos * (float) outerR, (float) cy + sin * (float) outerR, 0.0F).setColor(r, g,
                    b, a);
            bb.addVertex(mat, (float) cx + cos * (float) innerR, (float) cy + sin * (float) innerR, 0.0F).setColor(r, g,
                    b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void strokeAnnularSector(GuiGraphics graphics, int cx, int cy, int innerR, int outerR, double start,
            double end, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = (argb) & 0xFF;

        int steps = Math.max(14, (int) Math.ceil(Math.abs(end - start) * (double) outerR / 8.0));
        var mat = graphics.pose().last().pose();

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);

        // outer arc
        for (int i = 0; i < steps; i++) {
            double t0 = (double) i / (double) steps;
            double t1 = (double) (i + 1) / (double) steps;
            double a0 = start + (end - start) * t0;
            double a1 = start + (end - start) * t1;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            bb.addVertex(mat, (float) cx + c0 * (float) outerR, (float) cy + s0 * (float) outerR, 0.0F).setColor(r, g,
                    b, a);
            bb.addVertex(mat, (float) cx + c1 * (float) outerR, (float) cy + s1 * (float) outerR, 0.0F).setColor(r, g,
                    b, a);
        }

        // inner arc
        for (int i = 0; i < steps; i++) {
            double t0 = (double) i / (double) steps;
            double t1 = (double) (i + 1) / (double) steps;
            double a0 = start + (end - start) * t0;
            double a1 = start + (end - start) * t1;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            bb.addVertex(mat, (float) cx + c0 * (float) innerR, (float) cy + s0 * (float) innerR, 0.0F).setColor(r, g,
                    b, a);
            bb.addVertex(mat, (float) cx + c1 * (float) innerR, (float) cy + s1 * (float) innerR, 0.0F).setColor(r, g,
                    b, a);
        }

        // radial lines at boundaries
        float cs = (float) Math.cos(start);
        float ss = (float) Math.sin(start);
        float ce = (float) Math.cos(end);
        float se = (float) Math.sin(end);

        bb.addVertex(mat, (float) cx + cs * (float) innerR, (float) cy + ss * (float) innerR, 0.0F).setColor(r, g, b,
                a);
        bb.addVertex(mat, (float) cx + cs * (float) outerR, (float) cy + ss * (float) outerR, 0.0F).setColor(r, g, b,
                a);
        bb.addVertex(mat, (float) cx + ce * (float) innerR, (float) cy + se * (float) innerR, 0.0F).setColor(r, g, b,
                a);
        bb.addVertex(mat, (float) cx + ce * (float) outerR, (float) cy + se * (float) outerR, 0.0F).setColor(r, g, b,
                a);

        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void fillCircle(GuiGraphics graphics, int cx, int cy, int radius, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = (argb) & 0xFF;

        int steps = Math.max(24, (int) Math.ceil((Math.PI * 2.0) * (double) radius / 10.0));
        var mat = graphics.pose().last().pose();

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN,
                DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(mat, (float) cx, (float) cy, 0.0F).setColor(r, g, b, a);
        for (int i = 0; i <= steps; i++) {
            double ang = (Math.PI * 2.0) * ((double) i / (double) steps);
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            bb.addVertex(mat, (float) cx + cos * (float) radius, (float) cy + sin * (float) radius, 0.0F).setColor(r, g,
                    b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void strokeCircle(GuiGraphics graphics, int cx, int cy, int radius, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = (argb) & 0xFF;

        int steps = Math.max(28, (int) Math.ceil((Math.PI * 2.0) * (double) radius / 8.0));
        var mat = graphics.pose().last().pose();

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < steps; i++) {
            double a0 = (Math.PI * 2.0) * ((double) i / (double) steps);
            double a1 = (Math.PI * 2.0) * ((double) (i + 1) / (double) steps);
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            bb.addVertex(mat, (float) cx + c0 * (float) radius, (float) cy + s0 * (float) radius, 0.0F).setColor(r, g,
                    b, a);
            bb.addVertex(mat, (float) cx + c1 * (float) radius, (float) cy + s1 * (float) radius, 0.0F).setColor(r, g,
                    b, a);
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

    private String resolveName(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Player p = mc.level.getPlayerByUUID(id);
            if (p != null) {
                return p.getName().getString();
            }
        }
        if (mc.getConnection() != null) {
            var info = mc.getConnection().getPlayerInfo(id);
            if (info != null) {
                return info.getProfile().getName();
            }
        }
        return id.toString().substring(0, 8);
    }
}
