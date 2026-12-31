package com.rubbishpicker.manosabamagic.common.witchfactor;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

public final class WitchFactorScoreboard {
    public static final String OBJECTIVE_NAME = "witch_factor";
    public static final String OBJECTIVE_DISPLAY_NAME = "魔女因子";
    public static final int MIN_SCORE = 0;
    public static final int MAX_SCORE = 100;

    private WitchFactorScoreboard() {
    }

    public static Objective ensureObjective(MinecraftServer server) {
        Scoreboard scoreboard = server.getScoreboard();
        Objective objective = scoreboard.getObjective(OBJECTIVE_NAME);
        if (objective == null) {
            objective = scoreboard.addObjective(
                    OBJECTIVE_NAME,
                    ObjectiveCriteria.DUMMY,
                    Component.literal(OBJECTIVE_DISPLAY_NAME),
                    ObjectiveCriteria.RenderType.INTEGER,
                    false,
                    null);
        }
        return objective;
    }

    public static int getScore(Player player) {
        Scoreboard scoreboard = player.getScoreboard();
        Objective objective = scoreboard.getObjective(OBJECTIVE_NAME);
        if (objective == null) {
            return 0;
        }
        var info = scoreboard.getPlayerScoreInfo(player, objective);
        return info != null ? info.value() : 0;
    }

    public static int setScore(ServerPlayer player, int score) {
        Objective objective = ensureObjective(player.server);
        int clamped = Mth.clamp(score, MIN_SCORE, MAX_SCORE);
        player.getScoreboard().getOrCreatePlayerScore(player, objective).set(clamped);
        return clamped;
    }

    public static int addScore(ServerPlayer player, int delta) {
        return setScore(player, getScore(player) + delta);
    }

    public static int getStageByScore(int score) {
        if (score < 20) {
            return 0;
        }
        if (score < 40) {
            return 1;
        }
        if (score < 80) {
            return 2;
        }
        if (score < 90) {
            return 3;
        }
        if (score < 100) {
            return 4;
        }
        return 5;
    }

    public static int getStage(Player player) {
        return getStageByScore(getScore(player));
    }

    public static int getScoreForStage(int stage) {
        return switch (stage) {
            case 1 -> 20;
            case 2 -> 40;
            case 3 -> 80;
            case 4 -> 90;
            case 5 -> 100;
            default -> 0;
        };
    }

    public static String describeStage(int stage) {
        return switch (stage) {
            case 1 -> "潜伏期";
            case 2 -> "认知偏差";
            case 3 -> "现实剥离";
            case 4 -> "世界重构";
            case 5 -> "魔女临界";
            default -> "稳定";
        };
    }
}
