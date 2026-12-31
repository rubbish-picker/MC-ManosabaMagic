package com.rubbishpicker.manosabamagic.common.registry;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.hanna.item.HannaHairItem;
import com.rubbishpicker.manosabamagic.noa.block.NoaIllusionBlock;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    private ModBlocks() {
    }

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ManosabaMagic.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ManosabaMagic.MODID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, ManosabaMagic.MODID);

    public static final DeferredBlock<NoaIllusionBlock> NOA_ILLUSION_BLOCK = BLOCKS.registerBlock(
            "noa_illusion_block",
            NoaIllusionBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(5.0F, 6.0F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .isRedstoneConductor((state, getter, pos) -> false)
                    .isSuffocating((state, getter, pos) -> false)
                    .isViewBlocking((state, getter, pos) -> false));

    public static final DeferredItem<BlockItem> NOA_ILLUSION_BLOCK_ITEM = ITEMS.register(
            "noa_illusion_block",
            () -> new BlockItem(NOA_ILLUSION_BLOCK.get(), new Item.Properties()));

    public static final DeferredItem<HannaHairItem> HANNA_HAIR = ITEMS.register(
            "hanna_hair",
            () -> new HannaHairItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LEIA_GAZE_MARKER =
            PARTICLES.register("leia_gaze_marker", () -> new SimpleParticleType(false));

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        PARTICLES.register(modEventBus);
        modEventBus.addListener(ModBlocks::onBuildCreativeTab);
    }

    public static boolean isNoaIllusionBlock(Block block) {
        return block == NOA_ILLUSION_BLOCK.get();
    }

    private static void onBuildCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(new ItemStack(NOA_ILLUSION_BLOCK_ITEM.get()));
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(new ItemStack(HANNA_HAIR.get()));
        }
    }
}
