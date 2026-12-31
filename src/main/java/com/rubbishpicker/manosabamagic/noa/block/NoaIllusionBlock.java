package com.rubbishpicker.manosabamagic.noa.block;

import com.mojang.serialization.MapCodec;
import com.rubbishpicker.manosabamagic.noa.NoaIdentity;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class NoaIllusionBlock extends Block {
    public static final MapCodec<NoaIllusionBlock> CODEC = simpleCodec(NoaIllusionBlock::new);

    public NoaIllusionBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return NoaIdentity.isLocalClientNoa() ? RenderShape.MODEL : RenderShape.INVISIBLE;
    }
}
