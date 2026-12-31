package com.rubbishpicker.manosabamagic.nanoka;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Config for Nanoka's non-awakened vision ability.
 */
public final class NanokaConfig {
    private NanokaConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".nanoka.";

    public static class Server {
        public final ModConfigSpec.IntValue cooldownTicks;
        public final ModConfigSpec.ConfigValue<String> triggerItem;
        public final ModConfigSpec.IntValue historyRadius;
        public final ModConfigSpec.IntValue historyMaxCommits;
        public final ModConfigSpec.IntValue historyMaxEntries;
        public final ModConfigSpec.IntValue historyReplayDurationTicks;
        public final ModConfigSpec.IntValue focusDurationTicks;
        public final ModConfigSpec.DoubleValue focusMoveTolerance;
        public final ModConfigSpec.IntValue historyBaseChancePercent;
        public final ModConfigSpec.IntValue historyChancePerStagePercent;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("nanoka");

            cooldownTicks = builder.comment("Ability cooldown per player.")
                    .translation(I18N_PREFIX + "cooldownTicks")
                    .defineInRange("cooldownTicks", 20, 0, 20 * 60);

            triggerItem = builder.comment("Optional trigger item id; empty means only empty hand.")
                    .translation(I18N_PREFIX + "triggerItem")
                    .define("triggerItem", "minecraft:amethyst_shard");

            historyRadius = builder.comment("Radius around the touched/looked block used for worldgit flashbacks.")
                    .translation(I18N_PREFIX + "historyRadius")
                    .defineInRange("historyRadius", 2, 0, 8);

            historyMaxCommits = builder.comment("Recent worldgit commits compressed into one Nanoka flashback.")
                    .translation(I18N_PREFIX + "historyMaxCommits")
                    .defineInRange("historyMaxCommits", 5, 1, 16);

            historyMaxEntries = builder.comment("Max block changes sent in one Nanoka flashback.")
                    .translation(I18N_PREFIX + "historyMaxEntries")
                    .defineInRange("historyMaxEntries", 96, 1, 1024);

            historyReplayDurationTicks = builder.comment("Client-side compressed history replay duration.")
                    .translation(I18N_PREFIX + "historyReplayDurationTicks")
                    .defineInRange("historyReplayDurationTicks", 80, 10, 20 * 20);

            focusDurationTicks = builder.comment("How long Nanoka remains focused during a history flashback.")
                    .translation(I18N_PREFIX + "focusDurationTicks")
                    .defineInRange("focusDurationTicks", 80, 5, 20 * 20);

            focusMoveTolerance = builder.comment("Horizontal movement tolerance before Nanoka focus is interrupted.")
                    .translation(I18N_PREFIX + "focusMoveTolerance")
                    .defineInRange("focusMoveTolerance", 0.35D, 0.0D, 4.0D);

            historyBaseChancePercent = builder.comment("Base success chance for Nanoka worldgit flashback.")
                    .translation(I18N_PREFIX + "historyBaseChancePercent")
                    .defineInRange("historyBaseChancePercent", 25, 0, 100);

            historyChancePerStagePercent = builder.comment("Success chance added per witch factor stage.")
                    .translation(I18N_PREFIX + "historyChancePerStagePercent")
                    .defineInRange("historyChancePerStagePercent", 15, 0, 100);

            builder.pop();
        }
    }
}
