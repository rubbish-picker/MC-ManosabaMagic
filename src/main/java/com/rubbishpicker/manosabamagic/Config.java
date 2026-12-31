package com.rubbishpicker.manosabamagic;

import com.rubbishpicker.manosabamagic.alisa.AlisaConfig;
import com.rubbishpicker.manosabamagic.anan.AnanConfig;
import com.rubbishpicker.manosabamagic.coco.CocoConfig;
import com.rubbishpicker.manosabamagic.hanna.HannaConfig;
import com.rubbishpicker.manosabamagic.hiro.HiroConfig;
import com.rubbishpicker.manosabamagic.leia.LeiaConfig;
import com.rubbishpicker.manosabamagic.mago.MagoConfig;
import com.rubbishpicker.manosabamagic.meruru.MeruruConfig;
import com.rubbishpicker.manosabamagic.milia.MiliaConfig;
import com.rubbishpicker.manosabamagic.nanoka.NanokaConfig;
import com.rubbishpicker.manosabamagic.noa.NoaConfig;
import com.rubbishpicker.manosabamagic.shelly.ShellyConfig;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchConfig;
import com.rubbishpicker.manosabamagic.common.character.CharacterChatConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Main configuration class for ManosabaMagic mod.
 * Delegates to feature-specific configuration classes.
 */
public final class Config {
    private Config() {
    }

    // Server configuration
    public static final ModConfigSpec SERVER_SPEC;
    public static final CocoConfig.Server COCO_SERVER;
    public static final NoaConfig.Server NOA_SERVER;
    public static final ShellyConfig.Server SHELLY_SERVER;
    public static final HannaConfig.Server HANNA_SERVER;
    public static final MeruruConfig.Server MERURU_SERVER;
    public static final MagoConfig.Server MAGO_SERVER;
    public static final MiliaConfig.Server MILIA_SERVER;
    public static final AlisaConfig.Server ALISA_SERVER;
    public static final LeiaConfig.Server LEIA_SERVER;
    public static final AnanConfig.Server ANAN_SERVER;
    public static final NanokaConfig.Server NANOKA_SERVER;
    public static final HiroConfig.Server HIRO_SERVER;
    public static final CharacterChatConfig.Server CHAT_SERVER;
    public static final WitchConfig.Server WITCH_SERVER;

    // Client configuration
    public static final ModConfigSpec CLIENT_SPEC;
    public static final CocoConfig.Client COCO_CLIENT;
    public static final WitchConfig.Client WITCH_CLIENT;
    public static final MagoConfig.Client MAGO_CLIENT;
    public static final HiroConfig.Client HIRO_CLIENT;

    static {
        // Build server configuration
        {
            ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
            COCO_SERVER = new CocoConfig.Server(builder);
            NOA_SERVER = new NoaConfig.Server(builder);
            SHELLY_SERVER = new ShellyConfig.Server(builder);
            HANNA_SERVER = new HannaConfig.Server(builder);
            MERURU_SERVER = new MeruruConfig.Server(builder);
            MAGO_SERVER = new MagoConfig.Server(builder);
            MILIA_SERVER = new MiliaConfig.Server(builder);
            ALISA_SERVER = new AlisaConfig.Server(builder);
            LEIA_SERVER = new LeiaConfig.Server(builder);
            ANAN_SERVER = new AnanConfig.Server(builder);
            NANOKA_SERVER = new NanokaConfig.Server(builder);
            HIRO_SERVER = new HiroConfig.Server(builder);
            CHAT_SERVER = new CharacterChatConfig.Server(builder);
            WITCH_SERVER = new WitchConfig.Server(builder);
            SERVER_SPEC = builder.build();
        }

        // Build client configuration
        {
            ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
            COCO_CLIENT = new CocoConfig.Client(builder);
            WITCH_CLIENT = new WitchConfig.Client(builder);
            MAGO_CLIENT = new MagoConfig.Client(builder);
            HIRO_CLIENT = new HiroConfig.Client(builder);
            CLIENT_SPEC = builder.build();
        }
    }
}
