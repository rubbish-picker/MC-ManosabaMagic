package com.rubbishpicker.manosabamagic.common;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.rubbishpicker.manosabamagic.anan.spell.AnanPythonResolverLifecycle;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorRpChatService;
import com.rubbishpicker.manosabamagic.hiro.HiroTimelineService;
import com.rubbishpicker.manosabamagic.meruru.MeruruWorldgitService;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.SharedSuggestionProvider;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class RegisterCommand {
        private RegisterCommand() {
        }

        @SubscribeEvent
        public static void onRegisterCommands(RegisterCommandsEvent event) {
                register(event.getDispatcher(), event.getBuildContext());
        }

        private static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
                var root = Commands.literal("register")
                                .requires(source -> source.hasPermission(2));

                var characterArg = Commands.argument("character", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                RegisterService.ALL_CHARACTER_TAGS,
                                                builder))
                                .executes(ctx -> {
                                        var targets = EntityArgument.getPlayers(ctx, "target");
                                        String character = StringArgumentType.getString(ctx, "character");

                                        if (!RegisterService.isKnownCharacterTag(character)) {
                                                ctx.getSource().sendFailure(Component
                                                                .literal("Unknown character tag: '" + character + "'"));
                                                return 0;
                                        }

                                        int changed = 0;
                                        for (ServerPlayer player : targets) {
                                                if (!RegisterService.hasExactCharacterTag(player, character)) {
                                                        RegisterService.applyCharacterTag(player, character);
                                                        changed++;
                                                } else {
                                                        RegisterService.resyncCharacterState(player);
                                                }
                                        }

                                        final int changedFinal = changed;
                                        final String characterFinal = character;
                                        if (changed == 0) {
                                                ctx.getSource().sendFailure(
                                                                Component.literal(
                                                                                "All players are already registered as '"
                                                                                                + characterFinal
                                                                                                + "'"));
                                        } else if (character.equals(RegisterService.NO_CHARACTER_TAG)) {
                                                ctx.getSource().sendSuccess(
                                                                () -> Component.literal(
                                                                                "Clear registry for " + changedFinal
                                                                                                + " player(s)"),
                                                                true);
                                        } else {
                                                ctx.getSource().sendSuccess(
                                                                () -> Component.literal(
                                                                                "Register as '" + characterFinal
                                                                                                + "' to " + changedFinal
                                                                                                + " player(s)"),
                                                                true);
                                        }
                                        return changedFinal;
                                });

                var targetArg = Commands.argument("target", EntityArgument.players());
                targetArg.then(characterArg);

                root.then(targetArg);
                dispatcher.register(root);

                var manosabaRoot = Commands.literal("manasabamagic")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.literal("anancache")
                                                .then(Commands.literal("clear")
                                                                .executes(ctx -> {
                                                                        boolean ok = AnanPythonResolverLifecycle
                                                                                        .clearCache();
                                                                        if (ok) {
                                                                                ctx.getSource().sendSuccess(
                                                                                                () -> Component.literal(
                                                                                                                "Anan cache cleared."),
                                                                                                true);
                                                                                return 1;
                                                                        }
                                                                        ctx.getSource().sendFailure(Component.literal(
                                                                                        "Failed to clear Anan cache."));
                                                                        return 0;
                                                                })))
                                .then(Commands.literal("hiro")
                                                .then(Commands.literal("snapshot")
                                                                .then(Commands.literal("create")
                                                                                .executes(ctx -> {
                                                                                        String id = HiroTimelineService
                                                                                                        .createManualSnapshot(
                                                                                                                        ctx.getSource().getServer(),
                                                                                                                        "command:" + ctx.getSource()
                                                                                                                                        .getTextName());
                                                                                        ctx.getSource().sendSuccess(
                                                                                                        () -> Component.literal(
                                                                                                                        "Created timeline snapshot: "
                                                                                                                                        + id),
                                                                                                        true);
                                                                                        return 1;
                                                                                })))
                                                .then(Commands.literal("rollback")
                                                                .executes(ctx -> {
                                                                        ServerPlayer sourcePlayer = ctx.getSource()
                                                                                        .getPlayer();
                                                                        boolean scheduled = sourcePlayer != null
                                                                                        ? HiroTimelineService
                                                                                                        .requestTimelineRollback(
                                                                                                                        sourcePlayer,
                                                                                                                        "command:" + ctx.getSource()
                                                                                                                                        .getTextName())
                                                                                        : HiroTimelineService
                                                                                                        .requestTimelineRollback(
                                                                                                                        ctx.getSource()
                                                                                                                                        .getServer(),
                                                                                                                        "command:" + ctx.getSource()
                                                                                                                                        .getTextName());
                                                                        if (scheduled) {
                                                                                ctx.getSource().sendSuccess(
                                                                                                () -> Component.literal(
                                                                                                                "Scheduled Hiro timeline transition."),
                                                                                                true);
                                                                                return 1;
                                                                        }
                                                                        ctx.getSource().sendFailure(Component.literal(
                                                                                        "Timeline transition is already pending."));
                                                                        return 0;
                                                                })))
                                .then(Commands.literal("worldgit")
                                                .then(Commands.literal("status")
                                                                .executes(ctx -> {
                                                                        int pending = WorldGitService
                                                                                        .getWorkingChangeCount(ctx
                                                                                                        .getSource()
                                                                                                        .getServer());
                                                                        String current = WorldGitService
                                                                                        .getCurrentCommitId(ctx
                                                                                                        .getSource()
                                                                                                        .getServer())
                                                                                        .orElse("<none>");
                                                                        ctx.getSource().sendSuccess(
                                                                                        () -> Component.literal(
                                                                                                        "WorldGit current="
                                                                                                                        + current
                                                                                                                        + " pending_changes="
                                                                                                                        + pending),
                                                                                        false);
                                                                        return pending;
                                                                }))
                                                .then(Commands.literal("commit")
                                                                .executes(ctx -> {
                                                                        String id = WorldGitService.createManualCommit(
                                                                                        ctx.getSource().getServer(),
                                                                                        "command:" + ctx.getSource()
                                                                                                        .getTextName());
                                                                        ctx.getSource().sendSuccess(
                                                                                        () -> Component.literal(
                                                                                                        "Created worldgit commit: "
                                                                                                                        + id),
                                                                                        true);
                                                                        return 1;
                                                                })))
                                .then(Commands.literal("meruru")
                                                .then(Commands.literal("rewindblock")
                                                                .then(Commands.argument("pos",
                                                                                BlockPosArgument.blockPos())
                                                                                .executes(ctx -> {
                                                                                        var pos = BlockPosArgument
                                                                                                        .getLoadedBlockPos(
                                                                                                                        ctx,
                                                                                                                        "pos");
                                                                                        if (!(ctx.getSource()
                                                                                                        .getLevel() instanceof ServerLevel level)) {
                                                                                                ctx.getSource()
                                                                                                                .sendFailure(Component
                                                                                                                                .literal("No server level."));
                                                                                                return 0;
                                                                                        }
                                                                                        var result = MeruruWorldgitService
                                                                                                        .rewindBlockForAutomation(
                                                                                                                        level,
                                                                                                                        pos,
                                                                                                                        "command:"
                                                                                                                                        + ctx.getSource()
                                                                                                                                                        .getTextName());
                                                                                        if (result.applied()) {
                                                                                                ctx.getSource()
                                                                                                                .sendSuccess(
                                                                                                                                () -> Component.literal(
                                                                                                                                                "Rewound block at "
                                                                                                                                                                + pos
                                                                                                                                                                + " using commit "
                                                                                                                                                                + result.commitId()),
                                                                                                                                true);
                                                                                                return 1;
                                                                                        }
                                                                                        ctx.getSource().sendFailure(
                                                                                                        Component.literal(
                                                                                                                        "No block rewind applied: "
                                                                                                                                        + result.reason()));
                                                                                        return 0;
                                                                                }))))
                                .then(Commands.literal("witchfactor")
                                                .then(Commands.literal("init")
                                                                .executes(ctx -> {
                                                                        WitchFactorScoreboard.ensureObjective(
                                                                                        ctx.getSource().getServer());
                                                                        ctx.getSource().sendSuccess(
                                                                                        () -> Component.literal(
                                                                                                        "Scoreboard objective 'witch_factor' initialized."),
                                                                                        true);
                                                                        return 1;
                                                                }))
                                                .then(Commands.literal("rpstatus")
                                                                .executes(ctx -> {
                                                                        ctx.getSource().sendSuccess(
                                                                                        () -> Component.literal(
                                                                                                        WitchFactorRpChatService
                                                                                                                        .describeDebugStatus()),
                                                                                        false);
                                                                        return 1;
                                                                }))
                                                .then(Commands.literal("rpretry")
                                                                .then(Commands.argument("target",
                                                                                EntityArgument.player())
                                                                                .executes(ctx -> {
                                                                                        ServerPlayer target = EntityArgument
                                                                                                        .getPlayer(ctx,
                                                                                                                        "target");
                                                                                        boolean scheduled = WitchFactorRpChatService
                                                                                                        .requestImmediateSettlement(
                                                                                                                        target);
                                                                                        if (scheduled) {
                                                                                                ctx.getSource()
                                                                                                                .sendSuccess(
                                                                                                                                () -> Component
                                                                                                                                                .literal("Scheduled RP witch-factor settlement for "
                                                                                                                                                                + target.getName()
                                                                                                                                                                                .getString()),
                                                                                                                                false);
                                                                                                return 1;
                                                                                        }
                                                                                        ctx.getSource()
                                                                                                        .sendFailure(Component
                                                                                                                        .literal("No pending RP settlement for "
                                                                                                                                        + target.getName()
                                                                                                                                                        .getString()));
                                                                                        return 0;
                                                                                })))
                                                .then(Commands.literal("get")
                                                                .then(Commands.argument("target",
                                                                                EntityArgument.player())
                                                                                .executes(ctx -> {
                                                                                        ServerPlayer target = EntityArgument
                                                                                                        .getPlayer(ctx, "target");
                                                                                        int score = WitchFactorScoreboard
                                                                                                        .getScore(target);
                                                                                        int stage = WitchFactorScoreboard
                                                                                                        .getStageByScore(
                                                                                                                        score);
                                                                                        ctx.getSource().sendSuccess(
                                                                                                        () -> Component.literal(
                                                                                                                        target.getName().getString()
                                                                                                                                        + " | 魔女因子="
                                                                                                                                        + score
                                                                                                                                        + " | 阶段="
                                                                                                                                        + stage
                                                                                                                                        + "/5（"
                                                                                                                                        + WitchFactorScoreboard
                                                                                                                                                        .describeStage(stage)
                                                                                                                                        + "）"),
                                                                                                        false);
                                                                                        return score;
                                                                                })))
                                                .then(Commands.literal("set")
                                                                .then(Commands.argument("target",
                                                                                EntityArgument.players())
                                                                                .then(Commands.argument("score",
                                                                                                IntegerArgumentType
                                                                                                                .integer(
                                                                                                                                WitchFactorScoreboard.MIN_SCORE,
                                                                                                                                WitchFactorScoreboard.MAX_SCORE))
                                                                                                .executes(ctx -> {
                                                                                                        var targets = EntityArgument
                                                                                                                        .getPlayers(ctx, "target");
                                                                                                        int score = IntegerArgumentType
                                                                                                                        .getInteger(ctx, "score");
                                                                                                        WitchFactorScoreboard
                                                                                                                        .ensureObjective(
                                                                                                                                        ctx.getSource().getServer());
                                                                                                        int changed = 0;
                                                                                                        for (ServerPlayer target : targets) {
                                                                                                                WitchFactorScoreboard
                                                                                                                                .setScore(target,
                                                                                                                                                score);
                                                                                                                changed++;
                                                                                                        }
                                                                                                        final int finalChanged = changed;
                                                                                                        final int finalScore = score;
                                                                                                        ctx.getSource().sendSuccess(
                                                                                                                        () -> Component.literal(
                                                                                                                                        "Set witch_factor="
                                                                                                                                                        + finalScore
                                                                                                                                                        + " for "
                                                                                                                                                        + finalChanged
                                                                                                                                                        + " player(s)."),
                                                                                                                        true);
                                                                                                        return changed;
                                                                                                }))))
                                                .then(Commands.literal("add")
                                                                .then(Commands.argument("target",
                                                                                EntityArgument.players())
                                                                                .then(Commands.argument("delta",
                                                                                                IntegerArgumentType
                                                                                                                .integer(-100, 100))
                                                                                                .executes(ctx -> {
                                                                                                        var targets = EntityArgument
                                                                                                                        .getPlayers(ctx, "target");
                                                                                                        int delta = IntegerArgumentType
                                                                                                                        .getInteger(ctx, "delta");
                                                                                                        WitchFactorScoreboard
                                                                                                                        .ensureObjective(
                                                                                                                                        ctx.getSource().getServer());
                                                                                                        int changed = 0;
                                                                                                        for (ServerPlayer target : targets) {
                                                                                                                WitchFactorScoreboard
                                                                                                                                .addScore(target,
                                                                                                                                                delta);
                                                                                                                changed++;
                                                                                                        }
                                                                                                        final int finalChanged = changed;
                                                                                                        final int finalDelta = delta;
                                                                                                        ctx.getSource().sendSuccess(
                                                                                                                        () -> Component.literal(
                                                                                                                                        "Add " + finalDelta
                                                                                                                                                        + " witch_factor for "
                                                                                                                                                        + finalChanged
                                                                                                                                                        + " player(s)."),
                                                                                                                        true);
                                                                                                        return changed;
                                                                                                }))))
                                                .then(Commands.literal("setstage")
                                                                .then(Commands.argument("target",
                                                                                EntityArgument.players())
                                                                                .then(Commands.argument("stage",
                                                                                                IntegerArgumentType
                                                                                                                .integer(0, 5))
                                                                                                .executes(ctx -> {
                                                                                                        var targets = EntityArgument
                                                                                                                        .getPlayers(ctx, "target");
                                                                                                        int stage = IntegerArgumentType
                                                                                                                        .getInteger(ctx, "stage");
                                                                                                        int score = WitchFactorScoreboard
                                                                                                                        .getScoreForStage(
                                                                                                                                        stage);
                                                                                                        WitchFactorScoreboard
                                                                                                                        .ensureObjective(
                                                                                                                                        ctx.getSource().getServer());
                                                                                                        int changed = 0;
                                                                                                        for (ServerPlayer target : targets) {
                                                                                                                WitchFactorScoreboard
                                                                                                                                .setScore(target,
                                                                                                                                                score);
                                                                                                                changed++;
                                                                                                        }
                                                                                                        final int finalChanged = changed;
                                                                                                        final int finalStage = stage;
                                                                                                        final int finalScore = score;
                                                                                                        ctx.getSource().sendSuccess(
                                                                                                                        () -> Component.literal(
                                                                                                                                        "Set stage " + finalStage
                                                                                                                                                        + " (score "
                                                                                                                                                        + finalScore
                                                                                                                                                        + ") for "
                                                                                                                                                        + finalChanged
                                                                                                                                                        + " player(s)."),
                                                                                                                        true);
                                                                                                        return changed;
                                                                                                })))));
                dispatcher.register(manosabaRoot);
        }
}
