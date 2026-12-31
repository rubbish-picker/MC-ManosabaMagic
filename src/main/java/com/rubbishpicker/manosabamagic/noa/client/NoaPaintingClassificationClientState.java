package com.rubbishpicker.manosabamagic.noa.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.ResourceLocation;

public final class NoaPaintingClassificationClientState {
    private NoaPaintingClassificationClientState() {
    }

    private static final Map<ResourceLocation, Byte> STATUS = new ConcurrentHashMap<>();

    public static void setStatus(ResourceLocation motive, byte status) {
        if (motive == null) {
            return;
        }
        STATUS.put(motive, status);
    }

    public static Byte getStatus(ResourceLocation motive) {
        if (motive == null) {
            return null;
        }
        return STATUS.get(motive);
    }

    public static void clear() {
        STATUS.clear();
    }
}
