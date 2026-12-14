package com.gaeddong.footy.domain.game.facade;

import com.gaeddong.footy.domain.game.domain.Game;
import com.gaeddong.footy.domain.game.exception.GameErrorCode;
import com.gaeddong.footy.domain.game.presentation.dto.CreateGameRequest;
import com.gaeddong.footy.domain.game.presentation.dto.CreateGameResponse;
import com.gaeddong.footy.domain.game.presentation.dto.GameDetailResponse;
import com.gaeddong.footy.domain.game.presentation.dto.JoinGameRequest;
import com.gaeddong.footy.domain.game.presentation.dto.JoinGameResponse;
import com.gaeddong.footy.domain.game.presentation.dto.ListGamePlayersResponse;
import com.gaeddong.footy.domain.game.presentation.dto.ListGamesResponse;
import com.gaeddong.footy.domain.game.presentation.dto.ListPlayerRatingsResponse;
import com.gaeddong.footy.domain.game.presentation.dto.RematchGameRequest;
import com.gaeddong.footy.domain.game.presentation.dto.UpdatePlayerPositionsRequest;
import com.gaeddong.footy.domain.game.presentation.dto.UpdatePlayerRatingsRequest;
import com.gaeddong.footy.domain.game.presentation.dto.UpdateSkillLevelsRequest;
import com.gaeddong.footy.domain.game.service.GameDeleteService;
import com.gaeddong.footy.domain.game.service.GameDetailService;
import com.gaeddong.footy.domain.game.service.GameFinishService;
import com.gaeddong.footy.domain.game.service.GameListCondition;
import com.gaeddong.footy.domain.game.service.GameListService;
import com.gaeddong.footy.domain.game.service.GamePlayerService;
import com.gaeddong.footy.domain.game.service.GameService;
import com.gaeddong.footy.domain.game.service.PlayerJoinService;
import com.gaeddong.footy.domain.game.service.PlayerJoinService.JoinedPlayer;
import com.gaeddong.footy.domain.game.service.PlayerListService;
import com.gaeddong.footy.domain.game.service.PlayerPositionService;
import com.gaeddong.footy.domain.game.service.PlayerRatingService;
import com.gaeddong.footy.domain.game.service.PlayerRatingService.PostGameEvaluation;
import com.gaeddong.footy.domain.game.service.RematchGameService;
import com.gaeddong.footy.global.error.FootyException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class GameFacade {

    private final GameService gameService;
    private final GamePlayerService gamePlayerService;
    private final PlayerRatingService playerRatingService;
    private final GameListService gameListService;
    private final PlayerPositionService playerPositionService;
    private final RematchGameService rematchGameService;
    private final PlayerJoinService playerJoinService;
    private final PlayerListService playerListService;
    private final GameDetailService gameDetailService;
    private final GameFinishService gameFinishService;
    private final GameDeleteService gameDeleteService;

    public CreateGameResponse create(Long hostId, CreateGameRequest request) {
        Game game = gameService.create(
                hostId,
                request.title(),
                request.playDate(),
                request.location(),
                request.maxPlayers(),
                request.teamCount()
        );
        return CreateGameResponse.from(game);
    }

    public ListGamesResponse list(Long memberId, GameListCondition condition, int page, int size) {
        return ListGamesResponse.from(gameListService.list(memberId, condition, page, size));
    }

    public GameDetailResponse get(Long memberId, Long gameId) {
        return GameDetailResponse.from(gameDetailService.get(memberId, gameId));
    }

    // 종료한 뒤 바뀐 상태를 경기 상세 형식(D-25)으로 돌려준다
    public GameDetailResponse finish(Long memberId, Long gameId) {
        gameFinishService.finish(memberId, gameId);
        return get(memberId, gameId);
    }

    public void delete(Long memberId, Long gameId) {
        gameDeleteService.delete(memberId, gameId);
    }

    public void updateSkillLevels(Long memberId, Long gameId, UpdateSkillLevelsRequest request) {
        gamePlayerService.updateSkillLevels(memberId, gameId, toSkillLevelsByPlayerId(request));
    }

    public void updateRatings(Long memberId, Long gameId, UpdatePlayerRatingsRequest request) {
        playerRatingService.rate(memberId, gameId, toEvaluationsByPlayerId(request));
    }

    public ListPlayerRatingsResponse listRatings(Long memberId, Long gameId) {
        return ListPlayerRatingsResponse.of(gameId, playerRatingService.list(memberId, gameId));
    }

    public CreateGameResponse rematch(Long requesterId, Long sourceGameId, RematchGameRequest request) {
        return CreateGameResponse.from(rematchGameService.create(requesterId, sourceGameId, request.playDate()));
    }

    public void updatePlayerPositions(Long requesterId, Long gameId, Long gamePlayerId,
                                      UpdatePlayerPositionsRequest request) {
        playerPositionService.updatePositions(requesterId, gameId, gamePlayerId, request.positions());
    }

    public JoinGameResponse join(Long memberId, Long gameId, JoinGameRequest request) {
        JoinedPlayer joined = playerJoinService.join(memberId, gameId, request.positions());
        return JoinGameResponse.of(joined.player(), joined.positions());
    }

    public ListGamePlayersResponse listPlayers(Long memberId, Long gameId) {
        return ListGamePlayersResponse.from(playerListService.list(memberId, gameId));
    }

    // 같은 선수가 두 번 오면 어느 평가를 쓸지 알 수 없으므로 거부한다
    private Map<Long, PostGameEvaluation> toEvaluationsByPlayerId(UpdatePlayerRatingsRequest request) {
        Map<Long, PostGameEvaluation> evaluations = new HashMap<>();
        for (UpdatePlayerRatingsRequest.PlayerRating player : request.players()) {
            PostGameEvaluation evaluation = new PostGameEvaluation(player.skillLevel(), player.rating());
            if (evaluations.put(player.gamePlayerId(), evaluation) != null) {
                throw new FootyException(GameErrorCode.DUPLICATE_GAME_PLAYER);
            }
        }
        return evaluations;
    }

    // 같은 선수가 두 번 오면 어느 점수를 쓸지 알 수 없으므로 거부한다
    private Map<Long, Integer> toSkillLevelsByPlayerId(UpdateSkillLevelsRequest request) {
        Map<Long, Integer> skillLevels = new HashMap<>();
        for (UpdateSkillLevelsRequest.PlayerSkillLevel player : request.players()) {
            if (skillLevels.put(player.gamePlayerId(), player.skillLevel()) != null) {
                throw new FootyException(GameErrorCode.DUPLICATE_GAME_PLAYER);
            }
        }
        return skillLevels;
    }
}
