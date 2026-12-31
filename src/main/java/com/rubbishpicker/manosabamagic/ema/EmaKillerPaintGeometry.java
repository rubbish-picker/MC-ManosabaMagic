package com.rubbishpicker.manosabamagic.ema;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class EmaKillerPaintGeometry {
    private EmaKillerPaintGeometry() {
    }

    public static int strokeCount(float progress) {
        float p = clamp01(progress);
        return 4 + Math.round(38.0F * p);
    }

    public static List<Stroke> generateStrokes(ScreenRect rect, float progress, long seed) {
        float p = clamp01(progress);
        int count = strokeCount(p);
        float width = Math.max(1.0F, rect.right() - rect.left());
        float height = Math.max(1.0F, rect.bottom() - rect.top());
        float baseThickness = Math.max(3.0F, Math.min(width, height) * (0.030F + 0.045F * p));
        float alpha = 0.34F + 0.48F * p;
        Random random = new Random(seed ^ Float.floatToIntBits(p));
        List<Stroke> strokes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            float t = count == 1 ? 0.5F : i / (float) (count - 1);
            float wobble = (random.nextFloat() - 0.5F) * height * (0.15F + 0.08F * p);
            float y = rect.top() + height * t + wobble;
            float overshoot = width * (0.07F + random.nextFloat() * 0.11F);
            float thickness = baseThickness * (0.72F + random.nextFloat() * 0.70F);
            int mode = i % 5;
            if (mode == 0 || mode == 3) {
                float y2 = y + height * (0.18F + random.nextFloat() * 0.22F);
                strokes.add(new Stroke(rect.left() - overshoot, y, rect.right() + overshoot, y2,
                        thickness, alpha));
            } else if (mode == 1) {
                float y2 = y - height * (0.16F + random.nextFloat() * 0.20F);
                strokes.add(new Stroke(rect.right() + overshoot, y, rect.left() - overshoot, y2,
                        thickness, alpha));
            } else {
                float x = rect.left() + width * (0.18F + random.nextFloat() * 0.64F);
                strokes.add(new Stroke(x, rect.top() - height * 0.04F, x + (random.nextFloat() - 0.5F) * width * 0.16F,
                        rect.bottom() + height * 0.04F, thickness * 0.82F, alpha * 0.86F));
            }
        }
        return strokes;
    }

    public static ScreenRect padded(ScreenRect rect, float padding) {
        return new ScreenRect(rect.left() - padding, rect.top() - padding, rect.right() + padding,
                rect.bottom() + padding);
    }

    public static ScreenRect clampToViewport(ScreenRect rect, float width, float height) {
        return new ScreenRect(
                clamp(rect.left(), 0.0F, width),
                clamp(rect.top(), 0.0F, height),
                clamp(rect.right(), 0.0F, width),
                clamp(rect.bottom(), 0.0F, height));
    }

    public static boolean intersectsViewport(ScreenRect rect, float width, float height) {
        return rect.right() >= 0.0F && rect.bottom() >= 0.0F && rect.left() <= width && rect.top() <= height
                && rect.right() > rect.left() && rect.bottom() > rect.top();
    }

    public static boolean hasUsableArea(ScreenRect rect) {
        return rect.right() - rect.left() >= 2.0F && rect.bottom() - rect.top() >= 2.0F;
    }

    private static float clamp01(float value) {
        return clamp(value, 0.0F, 1.0F);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public record ScreenRect(float left, float top, float right, float bottom) {
    }

    public record Stroke(float x1, float y1, float x2, float y2, float width, float alpha) {
    }
}
