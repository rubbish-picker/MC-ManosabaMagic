package com.rubbishpicker.manosabamagic.shelly.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.rubbishpicker.manosabamagic.shelly.entity.ShellyCarriedStructureEntity;
import com.rubbishpicker.manosabamagic.shelly.entity.ShellyCarriedStructureEntity.CarriedBlock;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

public class ShellyCarriedStructureRenderer extends EntityRenderer<ShellyCarriedStructureEntity> {
    private final BlockRenderDispatcher dispatcher;

    public ShellyCarriedStructureRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5F;
        this.dispatcher = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(ShellyCarriedStructureEntity entity, float yaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight) {
        Level level = entity.level();
        BlockPos renderOrigin = BlockPos.containing(entity.getX(), entity.getY(), entity.getZ());
        poseStack.pushPose();
        for (CarriedBlock carried : entity.carriedBlocks()) {
            BlockState state = carried.state();
            if (state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(carried.offset().getX(), carried.offset().getY(), carried.offset().getZ());
            var model = this.dispatcher.getBlockModel(state);
            RandomSource random = RandomSource.create(state.getSeed(renderOrigin.offset(carried.offset())));
            for (RenderType renderType : model.getRenderTypes(state, random, ModelData.EMPTY)) {
                this.dispatcher.getModelRenderer().tesselateBlock(
                        level,
                        model,
                        state,
                        renderOrigin.offset(carried.offset()),
                        poseStack,
                        buffer.getBuffer(RenderTypeHelper.getMovingBlockRenderType(renderType)),
                        false,
                        RandomSource.create(),
                        state.getSeed(renderOrigin.offset(carried.offset())),
                        OverlayTexture.NO_OVERLAY,
                        ModelData.EMPTY,
                        renderType);
            }
            poseStack.popPose();
        }
        poseStack.popPose();
        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ShellyCarriedStructureEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
