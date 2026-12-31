package com.rubbishpicker.manosabamagic.anan.spell;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Resolver pipeline:
 * 1) local rule match
 * 2) python vector match + LLM fallback
 */
public final class AnanSpellResolverPipeline {
    private final AnanKeywordResolver keywordResolver = new AnanKeywordResolver();
    private final AnanPythonResolver pythonResolver = new AnanPythonResolver();
    private final List<AnanSpellResolver> resolvers = new ArrayList<>();

    public AnanSpellResolverPipeline() {
        resolvers.add(keywordResolver);
        resolvers.add(pythonResolver);
    }

    public synchronized void registerResolverBeforeKeyword(AnanSpellResolver resolver) {
        if (resolver == null) {
            return;
        }
        resolvers.add(0, resolver);
    }

    public Optional<AnanSpellPlan> resolve(AnanSpellRequest request) {
        for (AnanSpellResolver resolver : snapshotResolvers()) {
            Optional<AnanSpellPlan> planOpt = resolver.resolve(request, this);
            if (planOpt.isEmpty()) {
                continue;
            }
            return planOpt;
        }
        return Optional.empty();
    }

    public Optional<AnanSpellPlan> resolveLocalRule(AnanSpellRequest request) {
        return keywordResolver.resolve(request, this);
    }

    public Optional<AnanSpellPlan> resolveRemoteFallback(AnanSpellRequest request) {
        return pythonResolver.resolve(request, this);
    }

    private List<AnanSpellResolver> snapshotResolvers() {
        synchronized (this) {
            return new ArrayList<>(resolvers);
        }
    }
}
