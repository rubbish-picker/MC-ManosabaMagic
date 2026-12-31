package com.rubbishpicker.manosabamagic.coco.client.gui;

import net.minecraft.client.Minecraft;

/**
 * 在 Screen 打开期间临时禁用“菜单背景模糊”(menuBackgroundBlurriness)。
 *
 * 说明：模糊并不一定来自 Screen#renderBackground，而可能是全局 UI 后处理。
 * 这里用引用计数确保从轮盘切到列表时不会闪一下模糊。
 */
final class CocoMenuBlurGuard {
    private CocoMenuBlurGuard() {
    }

    private static int refCount = 0;
    private static Double previousValue = null;

    static void acquire() {
        refCount++;
        if (refCount != 1) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            return;
        }

        previousValue = readBlurValue(mc);
        writeBlurValue(mc, 0.0);
    }

    static void release() {
        if (refCount <= 0) {
            refCount = 0;
            previousValue = null;
            return;
        }

        refCount--;
        if (refCount != 0) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            previousValue = null;
            return;
        }

        if (previousValue != null) {
            writeBlurValue(mc, previousValue);
        }
        previousValue = null;
    }

    private static Double readBlurValue(Minecraft mc) {
        try {
            // 被 GameRenderer 直接调用的方法
            Object v = mc.options.getClass().getMethod("getMenuBackgroundBlurriness").invoke(mc.options);
            if (v instanceof Number n) {
                return n.doubleValue();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void writeBlurValue(Minecraft mc, double value) {
        // 1) 直接 setter（不同版本参数类型可能不同）
        if (tryInvokeSetter(mc, "setMenuBackgroundBlurriness", float.class, (float) value)) {
            return;
        }
        if (tryInvokeSetter(mc, "setMenuBackgroundBlurriness", double.class, value)) {
            return;
        }
        if (tryInvokeSetter(mc, "setMenuBackgroundBlurriness", int.class, (int) Math.round(value))) {
            return;
        }

        // 2) 退化：尝试拿到 OptionInstance 并 set
        try {
            Object opt = mc.options.getClass().getMethod("menuBackgroundBlurriness").invoke(mc.options);
            if (opt != null) {
                try {
                    opt.getClass().getMethod("set", Object.class).invoke(opt, value);
                    return;
                } catch (Throwable ignored) {
                }
                try {
                    opt.getClass().getMethod("set", double.class).invoke(opt, value);
                    return;
                } catch (Throwable ignored) {
                }
                try {
                    opt.getClass().getMethod("set", float.class).invoke(opt, (float) value);
                    return;
                } catch (Throwable ignored) {
                }
                try {
                    opt.getClass().getMethod("set", int.class).invoke(opt, (int) Math.round(value));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean tryInvokeSetter(Minecraft mc, String name, Class<?> argType, Object argValue) {
        try {
            mc.options.getClass().getMethod(name, argType).invoke(mc.options, argValue);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
