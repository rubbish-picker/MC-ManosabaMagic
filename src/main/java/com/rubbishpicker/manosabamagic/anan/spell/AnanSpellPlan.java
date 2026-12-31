package com.rubbishpicker.manosabamagic.anan.spell;

import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionCall;

import java.util.List;

/**
 * Resolved spell intent with confidence and source metadata.
 */
public record AnanSpellPlan(List<AnanFunctionCall> functionCalls, double confidence, String source) {
    public AnanSpellPlan {
        if (functionCalls == null || functionCalls.isEmpty()) {
            throw new IllegalArgumentException("functionCalls cannot be empty");
        }
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("source cannot be blank");
        }
    }
}
