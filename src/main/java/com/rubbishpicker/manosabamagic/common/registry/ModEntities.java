package com.rubbishpicker.manosabamagic.common.registry;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.shelly.entity.ShellyCarriedStructureEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    private ModEntities() {
    }

    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ManosabaMagic.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<ShellyCarriedStructureEntity>> SHELLY_CARRIED_STRUCTURE =
            ENTITY_TYPES.register("shelly_carried_structure",
                    () -> EntityType.Builder
                            .<ShellyCarriedStructureEntity>of(
                                    (EntityType<ShellyCarriedStructureEntity> type, Level level) ->
                                            new ShellyCarriedStructureEntity(type, level),
                                    MobCategory.MISC)
                            .sized(1.0F, 1.0F)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .build(ManosabaMagic.MODID + ":shelly_carried_structure"));

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
