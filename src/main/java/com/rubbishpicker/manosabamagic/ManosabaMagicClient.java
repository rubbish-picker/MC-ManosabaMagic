package com.rubbishpicker.manosabamagic;

import com.rubbishpicker.manosabamagic.alisa.client.AlisaClientEvents;
import com.rubbishpicker.manosabamagic.anan.client.AnanPuppetVisualProbeCapture;
import com.rubbishpicker.manosabamagic.common.character.CharacterRegistry;
import com.rubbishpicker.manosabamagic.common.client.CharacterRoleClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import com.rubbishpicker.manosabamagic.coco.client.CocoClientEvents;
import com.rubbishpicker.manosabamagic.coco.client.CocoTimelineDiffRenderEvents;
import com.rubbishpicker.manosabamagic.coco.client.pip.CocoPipIrisProbeCapture;
import com.rubbishpicker.manosabamagic.coco.client.pip.CocoPipRenderEvents;
import com.rubbishpicker.manosabamagic.common.character.CharacterRoleNameTagClientEvents;
import com.rubbishpicker.manosabamagic.common.client.WitchFactorClientEvents;
import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;
import com.rubbishpicker.manosabamagic.common.registry.ModEntities;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorDeltaHintVisualProbeCapture;
import com.rubbishpicker.manosabamagic.ema.client.EmaClientEvents;
import com.rubbishpicker.manosabamagic.ema.client.EmaKillerPaintVisualProbeCapture;
import com.rubbishpicker.manosabamagic.hanna.client.HannaClientEvents;
import com.rubbishpicker.manosabamagic.hanna.client.HannaFallingBlockEntityRenderEvents;
import com.rubbishpicker.manosabamagic.hanna.client.HannaHairRenderEvents;
import com.rubbishpicker.manosabamagic.hiro.client.HiroClientEvents;
import com.rubbishpicker.manosabamagic.hiro.client.HiroTimelinePreviewCapture;
import com.rubbishpicker.manosabamagic.leia.client.LeiaClientEvents;
import com.rubbishpicker.manosabamagic.leia.client.LeiaGazeMarkerRenderEvents;
import com.rubbishpicker.manosabamagic.leia.client.LeiaGazeMarkerParticle;
import com.rubbishpicker.manosabamagic.mago.client.MagoClientEvents;
import com.rubbishpicker.manosabamagic.meruru.client.MeruruClientEvents;
import com.rubbishpicker.manosabamagic.milia.client.MiliaClientEvents;
import com.rubbishpicker.manosabamagic.milia.client.MiliaSwapVisualProbeCapture;
import com.rubbishpicker.manosabamagic.noa.client.NoaClientDebugOverlayEvents;
import com.rubbishpicker.manosabamagic.noa.client.NoaIllusionBlockClientEvents;
import com.rubbishpicker.manosabamagic.noa.client.NoaIllusionBlockRenderState;
import com.rubbishpicker.manosabamagic.noa.client.NoaLiquidClientEvents;
import com.rubbishpicker.manosabamagic.noa.client.NoaLiquidRenderEvents;
import com.rubbishpicker.manosabamagic.noa.client.NoaPaintingHallucinationClientEvents;
import com.rubbishpicker.manosabamagic.noa.client.NoaPaintingHallucinationClientState;
import com.rubbishpicker.manosabamagic.noa.client.NoaPaintingHallucinationRenderEvents;
import com.rubbishpicker.manosabamagic.noa.client.NoaPaintingHallucinationVisualProbeCapture;
import com.rubbishpicker.manosabamagic.nanoka.client.NanokaClientEvents;
import com.rubbishpicker.manosabamagic.nanoka.client.NanokaHistoryVisualProbeCapture;
import com.rubbishpicker.manosabamagic.shelly.client.ShellyClientEvents;
import com.rubbishpicker.manosabamagic.shelly.client.ShellyCarriedStructureRenderer;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = ManosabaMagic.MODID, dist = Dist.CLIENT)
public class ManosabaMagicClient {
    public ManosabaMagicClient(IEventBus modEventBus, ModContainer container) {
        // Allows NeoForge to create a config screen for this mod's configs.
        // The config screen is accessed by going to the Mods screen > clicking on your
        // mod > clicking on config.
        // Do not forget to add translations for your config options to the en_us.json
        // file.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(LeiaGazeMarkerParticle::onRegisterParticleProviders);
        modEventBus.addListener(ManosabaMagicClient::onClientSetup);
        modEventBus.addListener(ManosabaMagicClient::onRegisterEntityRenderers);

        // GAME 事件（客户端侧）监听器注册
        NeoForge.EVENT_BUS.register(CocoClientEvents.class);
        NeoForge.EVENT_BUS.register(CocoTimelineDiffRenderEvents.class);
        NeoForge.EVENT_BUS.register(CocoPipIrisProbeCapture.class);
        NeoForge.EVENT_BUS.register(CocoPipRenderEvents.class);
        NeoForge.EVENT_BUS.register(EmaClientEvents.class);
        NeoForge.EVENT_BUS.register(EmaKillerPaintVisualProbeCapture.class);
        NeoForge.EVENT_BUS.register(HannaClientEvents.class);
        NeoForge.EVENT_BUS.register(HannaFallingBlockEntityRenderEvents.class);
        NeoForge.EVENT_BUS.register(HannaHairRenderEvents.class);
        NeoForge.EVENT_BUS.register(MagoClientEvents.class);
        NeoForge.EVENT_BUS.register(MeruruClientEvents.class);
        NeoForge.EVENT_BUS.register(MiliaClientEvents.class);
        NeoForge.EVENT_BUS.register(MiliaSwapVisualProbeCapture.class);
        NeoForge.EVENT_BUS.register(NoaClientDebugOverlayEvents.class);
        NeoForge.EVENT_BUS.register(NoaIllusionBlockClientEvents.class);
        NeoForge.EVENT_BUS.register(NoaLiquidClientEvents.class);
        NeoForge.EVENT_BUS.register(NoaLiquidRenderEvents.class);
        NeoForge.EVENT_BUS.register(NoaPaintingHallucinationClientEvents.class);
        NeoForge.EVENT_BUS.register(NoaPaintingHallucinationRenderEvents.class);
        NeoForge.EVENT_BUS.register(NoaPaintingHallucinationVisualProbeCapture.class);
        NeoForge.EVENT_BUS.register(NanokaClientEvents.class);
        NeoForge.EVENT_BUS.register(NanokaHistoryVisualProbeCapture.class);
        NeoForge.EVENT_BUS.register(ShellyClientEvents.class);
        NeoForge.EVENT_BUS.register(AlisaClientEvents.class);
        NeoForge.EVENT_BUS.register(AnanPuppetVisualProbeCapture.class);
        NeoForge.EVENT_BUS.register(LeiaClientEvents.class);
        NeoForge.EVENT_BUS.register(LeiaGazeMarkerRenderEvents.class);
        NeoForge.EVENT_BUS.addListener(HiroClientEvents::onClientTick);
        NeoForge.EVENT_BUS.register(HiroTimelinePreviewCapture.class);
        NeoForge.EVENT_BUS.register(WitchFactorDeltaHintVisualProbeCapture.class);
        NeoForge.EVENT_BUS.register(WitchFactorClientEvents.class);
        NeoForge.EVENT_BUS.register(CharacterRoleNameTagClientEvents.class);

        CharacterRegistry.setClientTagChangedCallback("coco", (oldValue, newValue) -> {
            if (!newValue) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen instanceof com.rubbishpicker.manosabamagic.coco.client.gui.RadialWheelScreen) {
                    mc.setScreen(null);
                }
                com.rubbishpicker.manosabamagic.coco.client.CocoClientState
                        .setWatchers(java.util.Collections.emptySet());
                com.rubbishpicker.manosabamagic.coco.client.CocoClientState.setPipTarget(java.util.Optional.empty());
            }
        });
        CharacterRegistry.setClientTagChangedCallback("mago", (oldValue, newValue) -> {
            if (!newValue) {
                com.rubbishpicker.manosabamagic.mago.client.MagoClientState.clearAll();
            }
        });
        CharacterRegistry.setClientTagChangedCallback("hanna", (oldValue, newValue) -> {
            if (!newValue) {
                com.rubbishpicker.manosabamagic.hanna.client.HannaClientState.reset();
                com.rubbishpicker.manosabamagic.hanna.client.HannaClientEvents.resetTransientState();
                com.rubbishpicker.manosabamagic.hanna.client.HannaHairClientState.clear();
            }
        });
        CharacterRegistry.setClientTagChangedCallback("noa", (oldValue, newValue) -> {
            if (!newValue) {
                NoaPaintingHallucinationClientState.clearAll();
            }
            NoaIllusionBlockRenderState.refreshAllChunks();
        });
        CharacterRegistry.setClientTagChangedCallback("leia", (oldValue, newValue) -> {
            if (!newValue) {
                com.rubbishpicker.manosabamagic.leia.client.LeiaClientState.resetTransientState();
            }
        });
        CharacterRegistry.setClientTagChangedCallback("hiro", (oldValue, newValue) -> {
            if (!newValue) {
                com.rubbishpicker.manosabamagic.hiro.client.HiroClientState.clearTimeline();
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen instanceof com.rubbishpicker.manosabamagic.hiro.client.gui.HiroTimelinePanelScreen) {
                    mc.setScreen(null);
                }
            }
        });
        CharacterRegistry.setClientTagChangedCallback("shelly", (oldValue, newValue) -> {
            if (!newValue) {
                com.rubbishpicker.manosabamagic.shelly.client.ShellyClientState.reset();
            }
        });
        CharacterRoleClientState.setLocalRoleChangedCallback((oldRole, newRole) -> {
            if (oldRole == com.rubbishpicker.manosabamagic.common.RegisterService.CharacterTag.NOA
                    || newRole == com.rubbishpicker.manosabamagic.common.RegisterService.CharacterTag.NOA) {
                if (newRole != com.rubbishpicker.manosabamagic.common.RegisterService.CharacterTag.NOA) {
                    NoaPaintingHallucinationClientState.clearAll();
                }
                NoaIllusionBlockRenderState.refreshAllChunks();
            }
        });
    }

    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemBlockRenderTypes.setRenderLayer(
                ModBlocks.NOA_ILLUSION_BLOCK.get(),
                RenderType.translucent()));
        ManosabaMagic.LOGGER.debug("Client setup complete for user={}", Minecraft.getInstance().getUser().getName());
    }

    static void onRegisterEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SHELLY_CARRIED_STRUCTURE.get(), ShellyCarriedStructureRenderer::new);
    }
}
