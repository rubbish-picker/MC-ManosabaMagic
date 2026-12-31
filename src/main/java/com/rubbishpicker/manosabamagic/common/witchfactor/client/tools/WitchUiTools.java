package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.client.CharacterAbilityHud;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientState;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public final class WitchUiTools {
    private static final String[] GLITCH_WORDS = new String[] { "Death", "Pain", "Void", "Noise" };
    private static final int STATUS_ICON_SIZE = 7;
    private static String tooltipLockKey = "";
    private static boolean tooltipLockObfuscate = false;
    private static String tooltipLockWord = GLITCH_WORDS[0];

    private WitchUiTools() {
    }

    public static void renderStatusHud(
            GuiGraphics gg,
            Minecraft mc,
            int score,
            int stage,
            int criticalRemainingTicks,
            int criticalTotalTicks,
            int criticalOverlayTicks,
            int seed,
            long gameTick,
            boolean reserveRightIconLane) {
        int w = gg.guiWidth();
        int h = gg.guiHeight();
        int badgeW = 84;
        int badgeH = 11;
        int x = w - badgeW - 4;
        int y = h - badgeH - 6;
        int barX0 = x + 2;
        int barX1 = x + badgeW - 2;
        int barY0 = y + badgeH - 2;
        int barY1 = y + badgeH - 1;
        int barWidth = barX1 - barX0;

        String text = String.format("%03d", Mth.clamp(score, 0, 100));
        float blueProgress = Mth.clamp(score / 100.0f, 0.0f, 1.0f);
        float criticalProgress = computeCriticalProgress(criticalRemainingTicks, criticalTotalTicks);

        gg.fill(x - 1, y - 1, x + badgeW + 1, y + badgeH + 1, 0x7A090C10);
        gg.fill(x, y, x + badgeW, y + badgeH, 0xA010141C);
        gg.fill(barX0, barY0, barX1, barY1, 0x402E3D52);
        fillHorizontalBandSmooth(gg, barX0, barY0, barY1, barWidth, blueProgress, 0xE062C3FF);
        fillHorizontalBandSmooth(gg, barX0, barY0, barY1, barWidth, criticalProgress, 0xE5D82B2B);

        gg.pose().pushPose();
        gg.pose().translate(x + 3.0f, y + 2.0f, 0.0f);
        gg.pose().scale(0.75f, 0.75f, 1.0f);
        gg.drawString(mc.font, text, 0, 0, 0xD8ECFF, false);
        gg.pose().popPose();

        renderDeltaHint(gg, x - 9, y + 1, gameTick);
        renderCriticalMask(gg, criticalRemainingTicks, criticalOverlayTicks);
    }

    public static void renderCharacterAbilityHud(
            GuiGraphics gg,
            CharacterAbilityHud.BarState state,
            CharacterAbilityHud.IconState iconState) {
        if (state == null && iconState == null) {
            return;
        }

        int badgeW = 84;
        int badgeH = 11;
        int x = gg.guiWidth() - badgeW - 4;
        int y = gg.guiHeight() - badgeH - 6;

        int iconSize = STATUS_ICON_SIZE;
        int iconX = x + badgeW - 2 - iconSize;
        int iconY = y + 2;
        int barX0 = x + 27;
        int barX1 = iconState != null ? iconX - 3 : x + badgeW - 2;
        int barY0 = y + 3;
        int barY1 = y + 7;

        if (state != null && barX1 > barX0) {
            gg.fill(barX0 - 1, barY0 - 1, barX1 + 1, barY1 + 1, 0x7A0A0D12);
            gg.fill(barX0, barY0, barX1, barY1, 0x7A1B2431);
            fillHorizontalBandSmooth(
                    gg,
                    barX0,
                    barY0,
                    barY1,
                    barX1 - barX0,
                    state.progress(),
                    state.fillColor(),
                    state.fillFromRight());
        }

        if (iconState != null) {
            renderStatusIcon(gg, iconX, iconY, iconSize, iconState.active());
        }
    }

    public static void obfuscateTooltip(ItemTooltipEvent event, Minecraft mc) {
        if (event.getToolTip().isEmpty() || mc.level == null) {
            return;
        }
        ItemStack stack = event.getItemStack();
        String stackKey = tooltipKey(stack);
        if (!stackKey.equals(tooltipLockKey)) {
            tooltipLockKey = stackKey;
            float severity = WitchEffectTuning.stageProgress(3);
            float chance = (Mth.clamp(Config.WITCH_CLIENT.stage3TooltipObfuscateChancePermille.get(), 0, 1000)
                    / 1000.0f)
                    * severity;
            tooltipLockObfuscate = mc.level.random.nextFloat() < chance;
            tooltipLockWord = GLITCH_WORDS[mc.level.random.nextInt(GLITCH_WORDS.length)];
        }
        if (!tooltipLockObfuscate) {
            return;
        }
        event.getToolTip().set(0, Component.literal("\u00a7k" + tooltipLockWord + "\u00a7r"));
    }

    private static String tooltipKey(ItemStack stack) {
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        int damage = stack.getDamageValue();
        int count = stack.getCount();
        int componentHash = stack.getComponents().hashCode();
        return itemId + "|" + damage + "|" + count + "|" + componentHash;
    }

    private static float computeCriticalProgress(int remainingTicks, int totalTicks) {
        if (totalTicks <= 0 || remainingTicks <= 0) {
            return 0.0f;
        }
        float normalized = Mth.clamp(1.0f - (remainingTicks / (float) totalTicks), 0.0f, 1.0f);
        return smoothStep(normalized);
    }

    private static void renderCriticalMask(GuiGraphics gg, int remainingTicks, int overlayTicks) {
        if (overlayTicks <= 0 || remainingTicks <= 0 || remainingTicks > overlayTicks) {
            return;
        }
        int width = gg.guiWidth();
        int height = gg.guiHeight();
        float progress = smoothStep(Mth.clamp(1.0f - (remainingTicks / (float) overlayTicks), 0.0f, 1.0f));
        float strength = Mth.clamp(0.10f + progress * 0.90f, 0.0f, 1.0f);
        float deepen = Mth.clamp(0.30f + progress * 0.70f, 0.0f, 1.0f);
        renderEmaStyleVignette(gg, width, height, strength, 0xCC0000, deepen);
    }

    private static void fillHorizontalBandSmooth(
            GuiGraphics gg,
            int x0,
            int y0,
            int y1,
            int width,
            float progress,
            int argb) {
        fillHorizontalBandSmooth(gg, x0, y0, y1, width, progress, argb, false);
    }

    private static void fillHorizontalBandSmooth(
            GuiGraphics gg,
            int x0,
            int y0,
            int y1,
            int width,
            float progress,
            int argb,
            boolean fillFromRight) {
        float clamped = Mth.clamp(progress, 0.0f, 1.0f);
        float px = clamped * width;
        int whole = Mth.floor(px);
        float fraction = px - whole;
        if (whole > 0) {
            if (fillFromRight) {
                gg.fill(x0 + width - whole, y0, x0 + width, y1, argb);
            } else {
                gg.fill(x0, y0, x0 + whole, y1, argb);
            }
        }
        if (fraction > 0.001f && whole < width) {
            int alpha = (argb >>> 24) & 0xFF;
            int aa = Mth.clamp(Math.round(alpha * fraction), 0, 255);
            int softColor = (aa << 24) | (argb & 0x00FFFFFF);
            if (fillFromRight) {
                int softX = x0 + width - whole - 1;
                gg.fill(softX, y0, softX + 1, y1, softColor);
            } else {
                gg.fill(x0 + whole, y0, x0 + whole + 1, y1, softColor);
            }
        }
    }

    private static float smoothStep(float t) {
        float x = Mth.clamp(t, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    private static void renderStatusIcon(
            GuiGraphics gg,
            int iconX,
            int iconY,
            int iconSize,
            boolean available) {
        int frameColor = 0xCC0A1017;
        int backgroundColor = 0xCC141D28;
        int innerColor = available ? 0xFFFF6262 : 0xFF5DAFFF;
        int highlightColor = available ? 0xFFFFB1B1 : 0xFFC9E3FF;

        gg.fill(iconX - 1, iconY - 1, iconX + iconSize + 1, iconY + iconSize + 1, frameColor);
        gg.fill(iconX, iconY, iconX + iconSize, iconY + iconSize, backgroundColor);
        gg.fill(iconX + 1, iconY + 1, iconX + iconSize - 1, iconY + iconSize - 1, innerColor);
        gg.fill(iconX + 2, iconY + 1, iconX + iconSize - 2, iconY + 2, highlightColor);
    }

    private static void renderDeltaHint(GuiGraphics gg, int x, int y, long gameTick) {
        int direction = WitchFactorClientState.getDeltaHintDirection(gameTick);
        if (direction == 0) {
            return;
        }
        int phase = (int) (gameTick % 12L);
        int offset = direction > 0 ? -phase / 4 : phase / 4;
        int color = direction > 0 ? 0xE8FF7B52 : 0xE85ED8FF;
        int shadow = 0x7A05070A;
        int baseY = y + offset;
        if (direction > 0) {
            drawUpArrow(gg, x + 1, baseY + 1, shadow);
            drawUpArrow(gg, x, baseY, color);
        } else {
            drawDownArrow(gg, x + 1, baseY + 1, shadow);
            drawDownArrow(gg, x, baseY, color);
        }
    }

    private static void drawUpArrow(GuiGraphics gg, int x, int y, int color) {
        gg.fill(x + 3, y, x + 4, y + 1, color);
        gg.fill(x + 2, y + 1, x + 5, y + 2, color);
        gg.fill(x + 1, y + 2, x + 6, y + 3, color);
        gg.fill(x + 3, y + 3, x + 4, y + 8, color);
    }

    private static void drawDownArrow(GuiGraphics gg, int x, int y, int color) {
        gg.fill(x + 3, y, x + 4, y + 5, color);
        gg.fill(x + 1, y + 5, x + 6, y + 6, color);
        gg.fill(x + 2, y + 6, x + 5, y + 7, color);
        gg.fill(x + 3, y + 7, x + 4, y + 8, color);
    }

    private static void renderEmaStyleVignette(
            GuiGraphics guiGraphics,
            int screenWidth,
            int screenHeight,
            float strength,
            int color,
            float deepen) {
        int vignetteSize = Math.max(1, (int) (Math.min(screenWidth, screenHeight) * strength));
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        for (int i = 0; i < vignetteSize; i++) {
            float alpha = (1.0f - (float) i / vignetteSize) * strength * deepen;
            int alphaInt = Mth.clamp((int) (alpha * 255), 0, 255);
            int fillColor = alphaInt << 24 | (r << 16) | (g << 8) | b;
            guiGraphics.fill(0, i, screenWidth, i + 1, fillColor);
            guiGraphics.fill(0, screenHeight - i - 1, screenWidth, screenHeight - i, fillColor);
            guiGraphics.fill(i, 0, i + 1, screenHeight, fillColor);
            guiGraphics.fill(screenWidth - i - 1, 0, screenWidth - i, screenHeight, fillColor);
        }
    }

}
