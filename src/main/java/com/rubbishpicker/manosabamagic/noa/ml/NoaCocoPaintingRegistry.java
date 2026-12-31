package com.rubbishpicker.manosabamagic.noa.ml;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;

public final class NoaCocoPaintingRegistry {
    private NoaCocoPaintingRegistry() {
    }

    private static final Map<ResourceLocation, Boolean> MOTIVE_IS_TARGET = new ConcurrentHashMap<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int FORMAT_VERSION = 1;
    private static final long SAVE_DEBOUNCE_MS = 2000;

    private static final ScheduledExecutorService SAVE_EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-noa-motive-cache");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicBoolean DIRTY = new AtomicBoolean(false);
    private static final AtomicBoolean SAVE_SCHEDULED = new AtomicBoolean(false);

    private static Path cachePath() {
        return FMLPaths.CONFIGDIR.get().resolve(ManosabaMagic.MODID).resolve("noa_coco_painting_cache.json");
    }

    public static void loadFromDisk() {
        Path path = cachePath();
        if (!Files.exists(path)) {
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonElement el = com.google.gson.JsonParser.parseReader(reader);
            if (!(el instanceof com.google.gson.JsonObject root)) {
                return;
            }

            JsonObject mapObj;
            if (root.has("motive_is_target") && root.get("motive_is_target").isJsonObject()) {
                mapObj = root.getAsJsonObject("motive_is_target");
            } else {
                // Backward/hand-edited format: treat root as the map itself.
                mapObj = root;
            }

            int loaded = 0;
            for (Map.Entry<String, JsonElement> e : mapObj.entrySet()) {
                if (!e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isBoolean()) {
                    continue;
                }
                ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
                if (rl == null) {
                    continue;
                }
                MOTIVE_IS_TARGET.put(rl, e.getValue().getAsBoolean());
                loaded++;
            }

            DIRTY.set(false);
            ManosabaMagic.LOGGER.debug("NOA motive cache loaded: {} entries", loaded);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed to load NOA motive cache: {}", path, t);
        }
    }

    public static void flushToDiskNow() {
        if (!DIRTY.getAndSet(false)) {
            return;
        }

        Path path = cachePath();
        try {
            Files.createDirectories(path.getParent());

            JsonObject root = new JsonObject();
            root.addProperty("version", FORMAT_VERSION);

            JsonObject map = new JsonObject();
            for (Map.Entry<ResourceLocation, Boolean> e : MOTIVE_IS_TARGET.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                map.addProperty(e.getKey().toString(), e.getValue().booleanValue());
            }
            root.add("motive_is_target", map);

            Path tmp = path.resolveSibling(path.getFileName().toString() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            // ATOMIC_MOVE may not be supported on some file systems; retry without it.
            try {
                Path tmp = path.resolveSibling(path.getFileName().toString() + ".tmp");
                try (BufferedWriter writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                    JsonObject root = new JsonObject();
                    root.addProperty("version", FORMAT_VERSION);
                    JsonObject map = new JsonObject();
                    for (Map.Entry<ResourceLocation, Boolean> en : MOTIVE_IS_TARGET.entrySet()) {
                        if (en.getKey() == null || en.getValue() == null) {
                            continue;
                        }
                        map.addProperty(en.getKey().toString(), en.getValue().booleanValue());
                    }
                    root.add("motive_is_target", map);
                    GSON.toJson(root, writer);
                }
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            } catch (Throwable t) {
                ManosabaMagic.LOGGER.warn("Failed to save NOA motive cache: {}", path, t);
            }
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed to save NOA motive cache: {}", path, t);
        }
    }

    private static void scheduleSave() {
        DIRTY.set(true);
        if (!SAVE_SCHEDULED.compareAndSet(false, true)) {
            return;
        }

        SAVE_EXECUTOR.schedule(() -> {
            try {
                flushToDiskNow();
            } finally {
                SAVE_SCHEDULED.set(false);
                if (DIRTY.get()) {
                    scheduleSave();
                }
            }
        }, SAVE_DEBOUNCE_MS, TimeUnit.MILLISECONDS);
    }

    public static void setMotiveIsTarget(ResourceLocation motive, boolean isTarget) {
        if (motive == null) {
            return;
        }
        MOTIVE_IS_TARGET.put(motive, isTarget);
        scheduleSave();
    }

    public static boolean isKnownMotive(ResourceLocation motive) {
        if (motive == null) {
            return false;
        }
        return MOTIVE_IS_TARGET.containsKey(motive);
    }

    public static Boolean getMotiveIsTarget(ResourceLocation motive) {
        if (motive == null) {
            return null;
        }
        return MOTIVE_IS_TARGET.get(motive);
    }

    public static boolean isTargetMotive(ResourceLocation motive) {
        if (motive == null) {
            return false;
        }
        return Boolean.TRUE.equals(MOTIVE_IS_TARGET.get(motive));
    }
}
