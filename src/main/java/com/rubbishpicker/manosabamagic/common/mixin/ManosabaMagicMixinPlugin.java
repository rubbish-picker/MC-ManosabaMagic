package com.rubbishpicker.manosabamagic.common.mixin;

import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.api.distmarker.Dist;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class ManosabaMagicMixinPlugin implements IMixinConfigPlugin {
    private static final String IMMERSIVE_LOCAL_IMAGE_MIXIN = "com.rubbishpicker.manosabamagic.noa.mixin.ImmersivePaintingLocalImageMixin";
    private static final String IMMERSIVE_DENY_SCREEN_MIXIN = "com.rubbishpicker.manosabamagic.noa.mixin.ImmersivePaintingDenyScreenMixin";
    private static final String IMMERSIVE_ENTITY_DENY_INTERACT_MIXIN = "com.rubbishpicker.manosabamagic.noa.mixin.ImmersivePaintingEntityDenyInteractMixin";
    private static final String IMMERSIVE_ITEM_DENY_USE_MIXIN = "com.rubbishpicker.manosabamagic.noa.mixin.ImmersivePaintingItemDenyUseMixin";
    private static final String IMMERSIVE_REGISTER_CLASSIFY_MIXIN = "com.rubbishpicker.manosabamagic.noa.mixin.ImmersivePaintingRegisterClassifyMixin";
    private static final String IMMERSIVE_PAYLOAD_DENY_PREFIX = "com.rubbishpicker.manosabamagic.noa.mixin.ImmersivePaintingPayloadDenyMixin$";
    private static final String SODIUM_WORLD_TRACE_MIXIN = "com.rubbishpicker.manosabamagic.common.mixin.SodiumWorldRendererCocoPipTraceMixin";
    private static final String SODIUM_DEFAULT_CHUNK_TRACE_MIXIN = "com.rubbishpicker.manosabamagic.common.mixin.SodiumDefaultChunkRendererOffscreenPipMixin";
    private static final String IMMERSIVE_SCREEN_CLASS = "net.conczin.immersive_paintings.client.gui.ImmersivePaintingScreen";
    private static final String IMMERSIVE_ENTITY_CLASS = "net.conczin.immersive_paintings.entity.ImmersivePaintingEntity";
    private static final String IMMERSIVE_ITEM_CLASS = "net.conczin.immersive_paintings.item.ImmersivePaintingItem";
    private static final String IMMERSIVE_PAYLOAD_REGISTER_CLASS = "net.conczin.immersive_paintings.network.payload.c2s.PaintingRegisterPayload";
    private static final String IMMERSIVE_PAYLOAD_EDIT_CLASS = "net.conczin.immersive_paintings.network.payload.c2s.PaintingEditPayload";
    private static final String IMMERSIVE_PAYLOAD_DELETE_CLASS = "net.conczin.immersive_paintings.network.payload.c2s.PaintingDeletePayload";
    private static final String IMMERSIVE_PAYLOAD_IMAGE_UPLOAD_CLASS = "net.conczin.immersive_paintings.network.payload.c2s.ImageUploadPayload";
    private static final String SODIUM_WORLD_RENDERER_CLASS = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer";
    private static final String SODIUM_DEFAULT_CHUNK_RENDERER_CLASS = "net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer";

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (IMMERSIVE_LOCAL_IMAGE_MIXIN.equals(mixinClassName) || IMMERSIVE_DENY_SCREEN_MIXIN.equals(mixinClassName)) {
            return FMLEnvironment.dist == Dist.CLIENT && isClassPresent(IMMERSIVE_SCREEN_CLASS);
        }
        if (IMMERSIVE_ENTITY_DENY_INTERACT_MIXIN.equals(mixinClassName)) {
            return isClassPresent(IMMERSIVE_ENTITY_CLASS);
        }
        if (IMMERSIVE_ITEM_DENY_USE_MIXIN.equals(mixinClassName)) {
            return isClassPresent(IMMERSIVE_ITEM_CLASS);
        }
        if (IMMERSIVE_REGISTER_CLASSIFY_MIXIN.equals(mixinClassName)) {
            return isClassPresent(IMMERSIVE_PAYLOAD_REGISTER_CLASS);
        }
        if (mixinClassName != null && mixinClassName.startsWith(IMMERSIVE_PAYLOAD_DENY_PREFIX)) {
            // 这些都是服务端接收的 C2S 网络包：不区分 dist
            return isClassPresent(IMMERSIVE_PAYLOAD_REGISTER_CLASS)
                    && isClassPresent(IMMERSIVE_PAYLOAD_EDIT_CLASS)
                    && isClassPresent(IMMERSIVE_PAYLOAD_DELETE_CLASS)
                    && isClassPresent(IMMERSIVE_PAYLOAD_IMAGE_UPLOAD_CLASS);
        }
        if (SODIUM_WORLD_TRACE_MIXIN.equals(mixinClassName)) {
            return FMLEnvironment.dist == Dist.CLIENT && isClassPresent(SODIUM_WORLD_RENDERER_CLASS);
        }
        if (SODIUM_DEFAULT_CHUNK_TRACE_MIXIN.equals(mixinClassName)) {
            return FMLEnvironment.dist == Dist.CLIENT && isClassPresent(SODIUM_DEFAULT_CHUNK_RENDERER_CLASS);
        }
        return true;
    }

    private static boolean isClassPresent(String className) {
        // 注意：这里不能用 Class.forName，否则会导致目标类过早加载，触发 MixinTargetAlreadyLoadedException
        String resourcePath = className.replace('.', '/') + ".class";
        return ManosabaMagicMixinPlugin.class.getClassLoader().getResource(resourcePath) != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass, String mixinClassName,
            IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass, String mixinClassName,
            IMixinInfo mixinInfo) {
    }
}
