package com.rubbishpicker.manosabamagic.coco;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public final class CocoServiceTags {
    private CocoServiceTags() {
    }

    public static final TagKey<Block> SIGHT_NON_BLOCKING = TagKey.create(
            Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "sight_non_blocking"));
}
