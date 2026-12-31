package com.rubbishpicker.manosabamagic.noa.ml;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

public final class NoaIpPaintingBackfillService {
    private NoaIpPaintingBackfillService() {
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-noa-ml-backfill");
        t.setDaemon(true);
        return t;
    });

    private static final Set<ResourceLocation> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<ResourceLocation, Long> LAST_ATTEMPT_MS = new ConcurrentHashMap<>();

    // Avoid hammering disk/CPU if something goes wrong.
    private static final long COOLDOWN_MS = 30_000L;

    public static void requestBackfill(ServerLevel level, ResourceLocation motive) {
        if (level == null || motive == null) {
            return;
        }
        if (!Config.NOA_SERVER.cocoPaintingClassifierEnabled.get()) {
            return;
        }
        if (NoaCocoPaintingRegistry.isKnownMotive(motive)) {
            return;
        }

        long now = System.currentTimeMillis();
        Long last = LAST_ATTEMPT_MS.get(motive);
        if (last != null && (now - last.longValue()) < COOLDOWN_MS) {
            return;
        }

        if (!IN_FLIGHT.add(motive)) {
            return;
        }
        LAST_ATTEMPT_MS.put(motive, now);

        MinecraftServer server = level.getServer();
        if (server == null) {
            IN_FLIGHT.remove(motive);
            return;
        }

        CompletableFuture.runAsync(() -> {
            try {
                BufferedImage img = tryLoadPaintingImageFromIp(server, motive);
                if (img == null) {
                    return;
                }
                // This will de-duplicate via NoaOnnxImageClassifier's internal IN_FLIGHT.
                NoaOnnxImageClassifier.classifyAndCache(null, motive, img);
            } catch (Throwable t) {
                ManosabaMagic.LOGGER.debug("NOA backfill failed for motive {}", motive, t);
            } finally {
                IN_FLIGHT.remove(motive);
            }
        }, EXECUTOR);
    }

    private static BufferedImage tryLoadPaintingImageFromIp(MinecraftServer server, ResourceLocation motive) {
        try {
            Class<?> mgr = Class.forName("net.conczin.immersive_paintings.ServerPaintingManager");
            Method getImageData = mgr.getMethod("getImageData", ResourceLocation.class, boolean.class);

            Object opt = getImageData.invoke(null, motive, false);
            if (!(opt instanceof Optional<?> o)) {
                return null;
            }

            Object bytesObj = o.orElse(null);
            if (!(bytesObj instanceof byte[] bytes) || bytes.length == 0) {
                return null;
            }

            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("NOA backfill: failed loading image bytes for {}", motive, t);
            return null;
        }
    }
}
