package com.rubbishpicker.manosabamagic.anan.spell;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionBridge;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Local rule resolver (step 1 in the pipeline).
 */
final class AnanKeywordResolver implements AnanSpellResolver {
    @Override
    public Optional<AnanSpellPlan> resolve(AnanSpellRequest request, AnanSpellResolverPipeline pipeline) {
        String normalized = normalize(request.rawText());
        if (normalized.isEmpty()) {
            return Optional.empty();
        }

        String prefix = Config.ANAN_SERVER.triggerPrefix.get();
        boolean requirePrefix = Config.ANAN_SERVER.requirePrefix.get();
        boolean prefixed = prefix != null && !prefix.isEmpty() && normalized.startsWith(prefix.toLowerCase(Locale.ROOT));

        if (requirePrefix && !prefixed) {
            return Optional.empty();
        }
        if (prefixed) {
            normalized = normalized.substring(prefix.length()).trim();
        }
        if (normalized.isEmpty()) {
            return Optional.empty();
        }

        if (normalized.contains("\u522b\u6765\u70e6\u6211")
                || normalized.contains("\u522b\u70e6\u6211")
                || normalized.contains("\u8d70\u5f00")
                || normalized.contains("leave me alone")
                || normalized.contains("go away")) {
            return Optional.of(new AnanSpellPlan(List.of(AnanFunctionBridge.defaultSlowCall()), 0.95D,
                    "keyword:slow"));
        }

        if (prefixed) {
            return Optional.of(new AnanSpellPlan(List.of(AnanFunctionBridge.defaultSlowCall()), 0.78D,
                    "prefix:fallback_slow"));
        }

        return Optional.empty();
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}
