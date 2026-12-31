package com.rubbishpicker.manosabamagic.common;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = ManosabaMagic.MODID, value = Dist.CLIENT)
public final class KeyMappings {
    private KeyMappings() {
    }

    public static final String CATEGORY = "key.categories." + ManosabaMagic.MODID;
    public static KeyMapping USE_MAGIC;
    public static KeyMapping AUX_MAGIC;
    public static KeyMapping MAGO_PANEL;
    public static KeyMapping SHELLY_MODE_TOGGLE;

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        USE_MAGIC = new KeyMapping("key." + ManosabaMagic.MODID + ".magic", GLFW.GLFW_KEY_V, CATEGORY);
        AUX_MAGIC = new KeyMapping("key." + ManosabaMagic.MODID + ".aux_magic", GLFW.GLFW_KEY_Y, CATEGORY);
        MAGO_PANEL = new KeyMapping("key." + ManosabaMagic.MODID + ".mago_panel", GLFW.GLFW_KEY_GRAVE_ACCENT, CATEGORY);
        SHELLY_MODE_TOGGLE = new KeyMapping("key." + ManosabaMagic.MODID + ".shelly_mode_toggle", GLFW.GLFW_KEY_Y,
                CATEGORY);
        event.register(USE_MAGIC);
        event.register(AUX_MAGIC);
        event.register(MAGO_PANEL);
        event.register(SHELLY_MODE_TOGGLE);
    }

    public static boolean isPhysicallyDown(Minecraft mc, KeyMapping mapping) {
        if (mc == null || mapping == null || mc.getWindow() == null) {
            return mapping != null && mapping.isDown();
        }

        try {
            InputConstants.Key key = mapping.getKey();
            long window = mc.getWindow().getWindow();
            return switch (key.getType()) {
                case KEYSYM, SCANCODE -> InputConstants.isKeyDown(window, key.getValue());
                case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
                default -> mapping.isDown();
            };
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("Failed to read physical key state for {}", mapping.getName(), t);
            return mapping.isDown();
        }
    }

    public static Component useMagicKeyMessage() {
        return USE_MAGIC != null ? USE_MAGIC.getTranslatedKeyMessage() : Component.literal("V");
    }
}
