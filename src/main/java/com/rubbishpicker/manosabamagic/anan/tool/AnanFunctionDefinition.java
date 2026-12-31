package com.rubbishpicker.manosabamagic.anan.tool;

import java.util.Map;

/**
 * Function schema exposed to Python resolver/LLM.
 */
public record AnanFunctionDefinition(String name, String description, Map<String, String> parameters) {
}
