package com.rubbishpicker.manosabamagic.noa.client;

import java.lang.reflect.Method;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingClassificationQueryPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NoaClientDebugOverlayEvents {
    private NoaClientDebugOverlayEvents() {
    }

    private static final String IP_PAINTING_ENTITY = "net.conczin.immersive_paintings.entity.ImmersivePaintingEntity";

    private static ResourceLocation lastRequested;
    private static long lastRequestAtMs;

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!Config.NOA_SERVER.cocoPaintingClassifierEnabled.get()) {
            return;
        }

        HitResult hit = mc.hitResult;
        if (!(hit instanceof EntityHitResult ehr)) {
            return;
        }

        Entity e = ehr.getEntity();
        if (e == null || !IP_PAINTING_ENTITY.equals(e.getClass().getName())) {
            return;
        }

        ResourceLocation motive = getMotiveReflect(e);
        if (motive == null) {
            return;
        }

        Byte status = NoaPaintingClassificationClientState.getStatus(motive);
        if (status == null) {
            maybeRequest(motive);
        }

        String statusText = switch (status == null ? 0 : status.byteValue()) {
            case 2 -> "是 (TARGET)";
            case 1 -> "否 (NOT TARGET)";
            default -> "未知 (UNKNOWN)";
        };

        GuiGraphics gg = event.getGuiGraphics();
        String line1 = "[NOA] COCO分类: " + statusText;
        String line2 = "motive=" + motive;

        int x1 = (gg.guiWidth() - mc.font.width(line1)) / 2;
        int y1 = 8;
        int x2 = (gg.guiWidth() - mc.font.width(line2)) / 2;
        int y2 = y1 + 10;

        gg.fill(x1 - 4, y1 - 2, x1 + mc.font.width(line1) + 4, y2 + 10, 0x88000000);
        gg.drawString(mc.font, line1, x1, y1, 0xFFFFFF);
        gg.drawString(mc.font, line2, x2, y2, 0xA0A0A0);
    }

    private static void maybeRequest(ResourceLocation motive) {
        long now = System.currentTimeMillis();
        if (motive.equals(lastRequested) && (now - lastRequestAtMs) < 1000L) {
            return;
        }
        lastRequested = motive;
        lastRequestAtMs = now;
        try {
            PacketDistributor.sendToServer(new NoaPaintingClassificationQueryPayload(motive));
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("Failed sending NOA classification query", t);
        }
    }

    private static ResourceLocation getMotiveReflect(Entity e) {
        try {
            Method m = e.getClass().getMethod("getMotive");
            Object v = m.invoke(e);
            return (v instanceof ResourceLocation rl) ? rl : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
