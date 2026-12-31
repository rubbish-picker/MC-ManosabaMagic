package com.rubbishpicker.manosabamagic.anan.tool;

import java.util.Map;

/**
 * Middle-layer function call representation shared by all execution paths.
 */
public record AnanFunctionCall(String name, Map<String, String> args) {
    public AnanFunctionCall {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name cannot be blank");
        }
        if (args == null) {
            args = Map.of();
        }
    }
}
