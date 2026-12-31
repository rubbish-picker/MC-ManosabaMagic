package com.rubbishpicker.manosabamagic.common.client;

import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.alisa.client.AlisaClientEvents;
import com.rubbishpicker.manosabamagic.ema.client.EmaClientEvents;
import com.rubbishpicker.manosabamagic.hanna.client.HannaClientEvents;
import com.rubbishpicker.manosabamagic.hanna.client.HannaClientState;
import com.rubbishpicker.manosabamagic.leia.client.LeiaClientEvents;
import com.rubbishpicker.manosabamagic.mago.client.MagoClientEvents;
import com.rubbishpicker.manosabamagic.mago.client.MagoClientState;
import com.rubbishpicker.manosabamagic.meruru.client.MeruruClientEvents;
import com.rubbishpicker.manosabamagic.milia.client.MiliaClientEvents;
import com.rubbishpicker.manosabamagic.nanoka.client.NanokaClientEvents;
import com.rubbishpicker.manosabamagic.shelly.client.ShellyClientEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

public final class CharacterAbilityHud {
    public record IconState(boolean active) {
    }

    public enum BarKind {
        COOLDOWN,
        CHARGE,
        RESOURCE_DRAIN,
        RESOURCE_RECOVER
    }

    public record BarState(float progress, BarKind kind) {
        public BarState {
            progress = Mth.clamp(progress, 0.0f, 1.0f);
        }

        public int fillColor() {
            return switch (kind) {
                case COOLDOWN -> 0xF0E14B4B;
                case CHARGE -> 0xF05AAEFF;
                case RESOURCE_DRAIN -> 0xF05AAEFF;
                case RESOURCE_RECOVER -> 0xF0E14B4B;
            };
        }

        public boolean fillFromRight() {
            return false;
        }
    }

    private CharacterAbilityHud() {
    }

    public static BarState resolve(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            return null;
        }

        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.SHELLY, "shelly")) {
            return resolveShelly();
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.EMA, "ema")) {
            return resolveEma();
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.ALISA, "alisa")) {
            return resolveAlisa(mc);
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.LEIA, "leia")) {
            return resolveLeia(mc);
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MERURU, "meruru")) {
            return resolveMeruru(mc);
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.HANNA, "hanna")) {
            return resolveHanna();
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MAGO, "mago")) {
            return resolveMago(mc);
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MILIA, "milia")) {
            return resolveMilia(mc);
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NANOKA, "nanoka")) {
            return resolveNanoka(mc);
        }
        return null;
    }

    public static IconState resolveIcon(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            return null;
        }

        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.SHELLY, "shelly")
                && ShellyClientEvents.shouldRenderDashIcon()) {
            return new IconState(ShellyClientEvents.isDashReady());
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.HANNA, "hanna")) {
            return new IconState(HannaClientState.isAbilityActive());
        }
        if (CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MAGO, "mago")
                && MagoClientState.getSelectedSoundId().startsWith("voice:")) {
            return new IconState(MagoClientState.isMimicVoiceEnabled());
        }
        return null;
    }

    private static BarState resolveShelly() {
        if (!ShellyClientEvents.isAttackMode()) {
            float dashCooldown = ShellyClientEvents.getDashCooldownProgress();
            return dashCooldown > 0.0f ? new BarState(dashCooldown, BarKind.COOLDOWN) : null;
        }
        float cooldown = ShellyClientEvents.getShockwaveCooldownProgress();
        if (cooldown > 0.0f) {
            return new BarState(cooldown, BarKind.COOLDOWN);
        }
        float charge = ShellyClientEvents.getShockwaveChargeProgress();
        return charge > 0.0f ? new BarState(charge, BarKind.CHARGE) : null;
    }

    private static BarState resolveEma() {
        float lockProgress = EmaClientEvents.getLockProgress();
        return lockProgress > 0.0f ? new BarState(lockProgress, BarKind.CHARGE) : null;
    }

    private static BarState resolveAlisa(Minecraft mc) {
        float charge = AlisaClientEvents.getBlastChargeProgress(mc);
        if (charge > 0.0f) {
            return new BarState(charge, BarKind.CHARGE);
        }

        float cooldown = AlisaClientEvents.getBlastCooldownProgress(mc);
        return cooldown > 0.0f ? new BarState(cooldown, BarKind.COOLDOWN) : null;
    }

    private static BarState resolveLeia(Minecraft mc) {
        float charge = LeiaClientEvents.getCastChargeProgress(mc);
        if (charge > 0.0f) {
            return new BarState(charge, BarKind.CHARGE);
        }

        float cooldown = LeiaClientEvents.getCooldownProgress(mc);
        return cooldown > 0.0f ? new BarState(cooldown, BarKind.COOLDOWN) : null;
    }

    private static BarState resolveMeruru(Minecraft mc) {
        float cooldown = MeruruClientEvents.getCooldownProgress(mc);
        if (cooldown > 0.0f) {
            return new BarState(cooldown, BarKind.COOLDOWN);
        }
        float charge = MeruruClientEvents.getChargeProgress();
        return charge > 0.0f ? new BarState(charge, BarKind.CHARGE) : null;
    }

    private static BarState resolveHanna() {
        float drain = HannaClientEvents.getResourceDrainProgress();
        if (drain > 0.0f) {
            return new BarState(drain, BarKind.RESOURCE_DRAIN);
        }

        float recover = HannaClientEvents.getResourceRecoverProgress();
        return recover > 0.0f ? new BarState(recover, BarKind.RESOURCE_RECOVER) : null;
    }

    private static BarState resolveMago(Minecraft mc) {
        float cooldown = MagoClientEvents.getCooldownProgress(mc);
        return cooldown > 0.0f ? new BarState(cooldown, BarKind.COOLDOWN) : null;
    }

    private static BarState resolveMilia(Minecraft mc) {
        float cooldown = MiliaClientEvents.getCooldownProgress(mc);
        return cooldown > 0.0f ? new BarState(cooldown, BarKind.COOLDOWN) : null;
    }

    private static BarState resolveNanoka(Minecraft mc) {
        float cooldown = NanokaClientEvents.getCooldownProgress(mc);
        return cooldown > 0.0f ? new BarState(cooldown, BarKind.COOLDOWN) : null;
    }
}