package com.rubbishpicker.manosabamagic.anan.spell;

import java.util.Optional;

/**
 * Pluggable resolver for chat text -> spell intent.
 *
 * <p>V1 uses rule-based parsing and text cache. Future LLM/tool-call/RAG modules
 * can implement this interface and register into the pipeline.
 */
public interface AnanSpellResolver {
    Optional<AnanSpellPlan> resolve(AnanSpellRequest request, AnanSpellResolverPipeline pipeline);
}
