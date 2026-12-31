package com.rubbishpicker.manosabamagic.coco.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.coco.network.payload.SelectTargetPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 展示全部可选目标的列表（轮盘里显示省略号时进入）。
 */
public class WatcherListScreen extends Screen {
    private static final int ROW_H = 22;
    private static final int PAD = 12;

    private final List<UUID> watcherIds = new ArrayList<>();

    private int scrollPx = 0;
    private int hoveredRow = -1;

    public WatcherListScreen(List<UUID> allIds) {
        super(Component.literal("选择目标"));
        CocoMenuBlurGuard.acquire();
        this.watcherIds.addAll(allIds);

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            this.watcherIds.sort(Comparator.<UUID>comparingDouble(id -> {
                Player p = mc.level.getPlayerByUUID(id);
                if (p == null) {
                    return Double.POSITIVE_INFINITY;
                }
                return mc.player.distanceToSqr(p);
            }).thenComparing(this::resolveName));
        } else {
            this.watcherIds.sort(Comparator.comparing(this::resolveName));
        }
    }

    @Override
    public void removed() {
        super.removed();
        CocoMenuBlurGuard.release();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 覆盖默认实现：避免背景 stratum 的 blurBeforeThisStratum 模糊。
        graphics.fill(0, 0, this.width, this.height, 0x66_00_00_00);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int panelW = Math.min(420, this.width - 2 * PAD);
        int panelH = Math.min(260, this.height - 2 * PAD);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;
        int right = left + panelW;
        int bottom = top + panelH;

        // panel
        graphics.fill(left, top, right, bottom, 0xCC_11_11_11);
        graphics.fill(left, top, right, top + 1, 0x88_FF_FF_FF);
        graphics.fill(left, bottom - 1, right, bottom, 0x55_FF_FF_FF);
        graphics.fill(left, top, left + 1, bottom, 0x55_FF_FF_FF);
        graphics.fill(right - 1, top, right, bottom, 0x55_FF_FF_FF);

        // title
        Component title = this.title;
        int tw = this.font.width(title);
        graphics.drawString(this.font, title, left + (panelW - tw) / 2, top + 8, 0xFF_FF_FF_FF, true);

        // hint
        Component hint = Component.literal("点击选择，ESC 取消");
        graphics.drawString(this.font, hint, left + 14, top + 8, 0xAA_FF_FF_FF, false);

        int listTop = top + 34;
        int listBottom = bottom - 16;
        int listH = listBottom - listTop;

        // clipping-ish: draw a darker background for list area
        graphics.fill(left + 10, listTop, right - 10, listBottom, 0x66_00_00_00);

        int contentH = watcherIds.size() * ROW_H;
        int maxScroll = Math.max(0, contentH - listH);
        scrollPx = clamp(scrollPx, 0, maxScroll);

        hoveredRow = -1;
        int visibleStartRow = scrollPx / ROW_H;
        int yOffsetInRow = scrollPx % ROW_H;

        int x0 = left + 14;
        int x1 = right - 20;

        int y = listTop - yOffsetInRow;
        for (int row = visibleStartRow; row < watcherIds.size(); row++) {
            if (y >= listBottom) {
                break;
            }

            int rowTop = y;
            int rowBottom = y + ROW_H;
            if (rowBottom > listTop) {
                boolean hovered = mouseX >= x0 && mouseX <= x1 && mouseY >= rowTop && mouseY <= rowBottom;
                if (hovered) {
                    hoveredRow = row;
                    graphics.fill(x0 - 2, rowTop + 2, x1 + 2, rowBottom - 2, 0x66_66_CC_FF);
                } else if ((row % 2) == 0) {
                    graphics.fill(x0 - 2, rowTop + 2, x1 + 2, rowBottom - 2, 0x22_FF_FF_FF);
                }

                UUID id = watcherIds.get(row);
                String name = resolveName(id);
                String dist = distanceText(id);

                graphics.drawString(this.font, Component.literal(name), x0 + 4, rowTop + 7, 0xEE_FF_FF_FF, false);

                int dw = this.font.width(dist);
                graphics.drawString(this.font, Component.literal(dist), x1 - dw - 4, rowTop + 7, 0xAA_FF_FF_FF, false);
            }

            y += ROW_H;
        }

        // scrollbar
        if (maxScroll > 0) {
            int barX = right - 14;
            int barW = 6;
            graphics.fill(barX, listTop, barX + barW, listBottom, 0x44_FF_FF_FF);

            float thumbH = Math.max(18.0F, (float) listH * (float) listH / (float) contentH);
            float thumbY = (float) listTop + ((float) scrollPx / (float) maxScroll) * ((float) listH - thumbH);
            graphics.fill(barX, (int) thumbY, barX + barW, (int) (thumbY + thumbH), 0xAA_FF_FF_FF);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0.0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        scrollPx -= (int) Math.round(scrollY * 18.0);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (hoveredRow >= 0 && hoveredRow < watcherIds.size()) {
            UUID id = watcherIds.get(hoveredRow);
            PacketDistributor.sendToServer(new SelectTargetPayload(Optional.of(id)));
            this.onClose();
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            PacketDistributor.sendToServer(new SelectTargetPayload(Optional.empty()));
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private String distanceText(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            Player p = mc.level.getPlayerByUUID(id);
            if (p != null) {
                double meters = Math.sqrt(mc.player.distanceToSqr(p));
                return String.format("%.1fm", meters);
            }
        }
        return "";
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
