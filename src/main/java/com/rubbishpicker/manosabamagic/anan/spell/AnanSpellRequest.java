package com.rubbishpicker.manosabamagic.anan.spell;

import net.minecraft.server.level.ServerPlayer;

/**
 * Immutable request object for spell intent resolution.
 */
public record AnanSpellRequest(ServerPlayer caster, String rawText, long gameTime) {
    public AnanSpellRequest {
        if (caster == null) {
            throw new IllegalArgumentException("caster cannot be null");
        }
        if (rawText == null) {
            throw new IllegalArgumentException("rawText cannot be null");
        }
    }
}
