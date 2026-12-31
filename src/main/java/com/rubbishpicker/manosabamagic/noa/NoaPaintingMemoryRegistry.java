package com.rubbishpicker.manosabamagic.noa;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@EventBusSubscriber(modid = ManosabaMagic.MODID)
public final class NoaPaintingMemoryRegistry {
    private static final int FORMAT_VERSION = 1;
    private static final long SAVE_DEBOUNCE_MS = 2000L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<UUID, Set<ResourceLocation>> PAINTINGS_BY_OWNER = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService SAVE_EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "manosabamagic-noa-painting-memory");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicBoolean DIRTY = new AtomicBoolean(false);
    private static final AtomicBoolean SAVE_SCHEDULED = new AtomicBoolean(false);

    private NoaPaintingMemoryRegistry() {
    }

    public static void recordRegisteredPainting(Player owner, ResourceLocation motive) {
        if (owner == null || motive == null) {
            return;
        }
        recordRegisteredPainting(owner.getUUID(), motive);
    }

    public static void recordRegisteredPainting(UUID ownerId, ResourceLocation motive) {
        if (ownerId == null || motive == null) {
            return;
        }
        PAINTINGS_BY_OWNER.computeIfAbsent(ownerId, ignored -> ConcurrentHashMap.newKeySet()).add(motive);
        scheduleSave();
    }

    public static List<ResourceLocation> getPaintings(UUID ownerId) {
        if (ownerId == null) {
            return List.of();
        }
        Set<ResourceLocation> set = PAINTINGS_BY_OWNER.get(ownerId);
        if (set == null || set.isEmpty()) {
            return List.of();
        }
        return set.stream()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();
    }

    public static boolean ownsPainting(UUID ownerId, ResourceLocation motive) {
        if (ownerId == null || motive == null) {
            return false;
        }
        Set<ResourceLocation> set = PAINTINGS_BY_OWNER.get(ownerId);
        return set != null && set.contains(motive);
    }

    public static void clearForAutomation() {
        PAINTINGS_BY_OWNER.clear();
        DIRTY.set(false);
        SAVE_SCHEDULED.set(false);
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        loadFromDisk();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        flushToDiskNow();
    }

    private static Path cachePath() {
        return FMLPaths.CONFIGDIR.get().resolve(ManosabaMagic.MODID).resolve("noa_painting_memory.json");
    }

    private static void loadFromDisk() {
        Path path = cachePath();
        if (!Files.exists(path)) {
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonElement element = com.google.gson.JsonParser.parseReader(reader);
            if (!(element instanceof JsonObject root) || !root.has("owners")
                    || !root.get("owners").isJsonObject()) {
                return;
            }
            Map<UUID, Set<ResourceLocation>> loaded = new ConcurrentHashMap<>();
            for (Map.Entry<String, JsonElement> ownerEntry : root.getAsJsonObject("owners").entrySet()) {
                UUID ownerId;
                try {
                    ownerId = UUID.fromString(ownerEntry.getKey());
                } catch (IllegalArgumentException ignored) {
                    continue;
                }
                if (!ownerEntry.getValue().isJsonArray()) {
                    continue;
                }
                Set<ResourceLocation> motives = new LinkedHashSet<>();
                for (JsonElement motiveElement : ownerEntry.getValue().getAsJsonArray()) {
                    if (!motiveElement.isJsonPrimitive()) {
                        continue;
                    }
                    ResourceLocation motive = ResourceLocation.tryParse(motiveElement.getAsString());
                    if (motive != null) {
                        motives.add(motive);
                    }
                }
                if (!motives.isEmpty()) {
                    loaded.put(ownerId, ConcurrentHashMap.newKeySet());
                    loaded.get(ownerId).addAll(motives);
                }
            }
            PAINTINGS_BY_OWNER.clear();
            PAINTINGS_BY_OWNER.putAll(loaded);
            DIRTY.set(false);
            ManosabaMagic.LOGGER.debug("NOA painting memory loaded: {} owner(s)", loaded.size());
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed to load NOA painting memory: {}", path, t);
        }
    }

    public static void flushToDiskNow() {
        if (!DIRTY.getAndSet(false)) {
            return;
        }
        Path path = cachePath();
        try {
            Files.createDirectories(path.getParent());
            JsonObject root = createJson();
            Path tmp = path.resolveSibling(path.getFileName().toString() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveUnsupported) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed to save NOA painting memory: {}", path, t);
        }
    }

    private static JsonObject createJson() {
        JsonObject root = new JsonObject();
        root.addProperty("version", FORMAT_VERSION);
        JsonObject owners = new JsonObject();
        for (Map.Entry<UUID, Set<ResourceLocation>> entry : PAINTINGS_BY_OWNER.entrySet()) {
            List<String> motives = new ArrayList<>();
            for (ResourceLocation motive : entry.getValue()) {
                if (motive != null) {
                    motives.add(motive.toString());
                }
            }
            motives.sort(String::compareTo);
            owners.add(entry.getKey().toString(), GSON.toJsonTree(motives));
        }
        root.add("owners", owners);
        return root;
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
}
