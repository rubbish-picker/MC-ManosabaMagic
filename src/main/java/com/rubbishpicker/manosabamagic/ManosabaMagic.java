package com.rubbishpicker.manosabamagic;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.config.ModConfig;

import com.rubbishpicker.manosabamagic.common.RegisterCommand;
import com.rubbishpicker.manosabamagic.common.character.CharacterRegistry;
import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;
import com.rubbishpicker.manosabamagic.common.registry.ModEntities;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorInfectionService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorRpChatProbeAutomation;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorRpChatService;
import com.rubbishpicker.manosabamagic.alisa.AlisaFireService;
import com.rubbishpicker.manosabamagic.anan.AnanChatProbeAutomation;
import com.rubbishpicker.manosabamagic.anan.AnanChatTriggerService;
import com.rubbishpicker.manosabamagic.anan.AnanInputControlState;
import com.rubbishpicker.manosabamagic.anan.AnanMindControlService;
import com.rubbishpicker.manosabamagic.anan.AnanPythonLifecycleEvents;
import com.rubbishpicker.manosabamagic.coco.CocoSightScanService;
import com.rubbishpicker.manosabamagic.coco.CocoTimelineProbeAutomation;
import com.rubbishpicker.manosabamagic.ema.EmaDeathStareService;
import com.rubbishpicker.manosabamagic.ema.EmaKillerPaintProbeAutomation;
import com.rubbishpicker.manosabamagic.hanna.HannaFloatService;
import com.rubbishpicker.manosabamagic.hanna.HannaHairControlService;
import com.rubbishpicker.manosabamagic.hanna.HannaHairProbeAutomation;
import com.rubbishpicker.manosabamagic.hiro.HiroFullFlowAutomation;
import com.rubbishpicker.manosabamagic.hiro.HiroTimelineService;
import com.rubbishpicker.manosabamagic.hiro.HiroWitchFactorProbeAutomation;
import com.rubbishpicker.manosabamagic.leia.LeiaGazeService;
import com.rubbishpicker.manosabamagic.mago.MagoSoundProbeAutomation;
import com.rubbishpicker.manosabamagic.mago.MagoSoundService;
import com.rubbishpicker.manosabamagic.meruru.MeruruHealProbeAutomation;
import com.rubbishpicker.manosabamagic.meruru.MeruruHealService;
import com.rubbishpicker.manosabamagic.milia.MiliaSwapProbeAutomation;
import com.rubbishpicker.manosabamagic.milia.MiliaTagSwapService;
import com.rubbishpicker.manosabamagic.nanoka.NanokaHistoryProbeAutomation;
import com.rubbishpicker.manosabamagic.nanoka.NanokaVisionService;
import com.rubbishpicker.manosabamagic.noa.NoaPaintingHallucinationProbeAutomation;
import com.rubbishpicker.manosabamagic.noa.ai.NoaAiPythonLifecycleEvents;
import com.rubbishpicker.manosabamagic.shelly.ShellyAbilityService;
import com.rubbishpicker.manosabamagic.shelly.ShellyStructureProbeAutomation;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitProbeAutomation;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(ManosabaMagic.MODID)
public class ManosabaMagic {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "manosabamagic";
    // Directly reference a slf4j logger
    public static final Logger LOGGER = LogUtils.getLogger();

    // The constructor for the mod class is the first code that is run when your mod
    // is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and
    // pass them in automatically.
    public ManosabaMagic(IEventBus modEventBus, ModContainer modContainer) {
        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);
        ModBlocks.register(modEventBus);
        ModEntities.register(modEventBus);

        // Register all characters for tag synchronization
        CharacterRegistry.registerCharacter("coco");
        CharacterRegistry.registerCharacter("noa");
        CharacterRegistry.registerCharacter("ema");
        CharacterRegistry.registerCharacter("hanna");
        CharacterRegistry.registerCharacter("mago");
        CharacterRegistry.registerCharacter("meruru");
        CharacterRegistry.registerCharacter("milia");
        CharacterRegistry.registerCharacter("shelly");
        CharacterRegistry.registerCharacter("alisa");
        CharacterRegistry.registerCharacter("leia");
        CharacterRegistry.registerCharacter("anan");
        CharacterRegistry.registerCharacter("hiro");
        CharacterRegistry.registerCharacter("nanoka");

        // Configs for COCO feature
        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SERVER_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);

        // GAME 事件总线（NeoForge EVENT_BUS）监听器注册
        NeoForge.EVENT_BUS.addListener(RegisterCommand::onRegisterCommands);
        NeoForge.EVENT_BUS.register(CocoSightScanService.class);
        NeoForge.EVENT_BUS.register(CocoTimelineProbeAutomation.class);
        NeoForge.EVENT_BUS.register(EmaDeathStareService.class);
        NeoForge.EVENT_BUS.register(EmaKillerPaintProbeAutomation.class);
        NeoForge.EVENT_BUS.register(HannaFloatService.class);
        NeoForge.EVENT_BUS.register(HannaHairControlService.class);
        NeoForge.EVENT_BUS.register(HannaHairProbeAutomation.class);
        NeoForge.EVENT_BUS.register(MagoSoundProbeAutomation.class);
        NeoForge.EVENT_BUS.register(MagoSoundService.class);
        NeoForge.EVENT_BUS.register(MeruruHealProbeAutomation.class);
        NeoForge.EVENT_BUS.register(MeruruHealService.class);
        NeoForge.EVENT_BUS.register(MiliaSwapProbeAutomation.class);
        NeoForge.EVENT_BUS.register(MiliaTagSwapService.class);
        NeoForge.EVENT_BUS.register(ShellyAbilityService.class);
        NeoForge.EVENT_BUS.register(ShellyStructureProbeAutomation.class);
        NeoForge.EVENT_BUS.register(AlisaFireService.class);
        NeoForge.EVENT_BUS.register(LeiaGazeService.class);
        NeoForge.EVENT_BUS.register(AnanChatProbeAutomation.class);
        NeoForge.EVENT_BUS.register(AnanChatTriggerService.class);
        NeoForge.EVENT_BUS.register(AnanInputControlState.class);
        NeoForge.EVENT_BUS.register(AnanMindControlService.class);
        NeoForge.EVENT_BUS.register(AnanPythonLifecycleEvents.class);
        NeoForge.EVENT_BUS.register(NoaPaintingHallucinationProbeAutomation.class);
        NeoForge.EVENT_BUS.register(NoaAiPythonLifecycleEvents.class);
        NeoForge.EVENT_BUS.register(HiroFullFlowAutomation.class);
        NeoForge.EVENT_BUS.register(HiroWitchFactorProbeAutomation.class);
        NeoForge.EVENT_BUS.addListener(HiroTimelineService::onHiroDeath);
        NeoForge.EVENT_BUS.addListener(HiroTimelineService::onServerTick);
        NeoForge.EVENT_BUS.register(NanokaHistoryProbeAutomation.class);
        NeoForge.EVENT_BUS.register(NanokaVisionService.class);
        NeoForge.EVENT_BUS.register(WitchFactorInfectionService.class);
        NeoForge.EVENT_BUS.register(WitchFactorRpChatProbeAutomation.class);
        NeoForge.EVENT_BUS.register(WitchFactorRpChatService.class);
        NeoForge.EVENT_BUS.register(WorldGitService.class);
        NeoForge.EVENT_BUS.register(WorldGitProbeAutomation.class);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.debug("ManosabaMagic common setup complete");
    }

}
