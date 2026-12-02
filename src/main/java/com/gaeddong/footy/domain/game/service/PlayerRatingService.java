package com.gaeddong.footy.domain.game.service;

import com.gaeddong.footy.domain.game.domain.Game;
import com.gaeddong.footy.domain.game.domain.GamePlayer;
import com.gaeddong.footy.domain.game.domain.repository.GamePlayerRepository;
import com.gaeddong.footy.domain.game.exception.GameErrorCode;
import com.gaeddong.footy.domain.member.domain.Member;
import com.gaeddong.footy.domain.member.service.MemberRatingService;
import com.gaeddong.footy.domain.member.service.MemberSkillService;
import com.gaeddong.footy.global.error.FootyException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 경기 후 평가. 파티장이 선수마다 실력(필수)과 평점(선택)을 준다(D-41, D-43).
 * 실력은 이 경기의 실력(game_player.skill_level)을 덮어쓰고 회원 실력의 재료가 된다.
 * 평점(game_player.rating)은 실력과 별개로 회원 평점의 재료가 된다.
 */
@Service
@RequiredArgsConstructor
public class PlayerRatingService {

    private static final BigDecimal MIN_RATING = new BigDecimal("1.0");
    private static final BigDecimal MAX_RATING = new BigDecimal("10.0");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private final GameReader gameReader;
    private final GamePlayerRepository gamePlayerRepository;
    private final MemberRatingService memberRatingService;
    private final MemberSkillService memberSkillService;

    /**
     * 파티장이 종료된 경기의 선수들을 평가한다. 다시 보내면 실력과 평점을 모두 덮어쓰고, 평점을 빼고 보내면 지운다.
     * 한 명이라도 잘못되면 아무것도 반영하지 않고, 저장한 뒤 그 회원들의 실력과 평점을 바로 다시 계산한다.
     *
     * @param evaluations 경기 참가자 ID(game_player_id)별 평가
     */
    @Transactional
    public void rate(Long requesterId, Long gameId, Map<Long, PostGameEvaluation> evaluations) {
        evaluations.values().stream()
                .map(PostGameEvaluation::rating)
                .filter(Objects::nonNull)
                .forEach(this::validateRating);
        Game game = gameReader.getGameAsHost(gameId, requesterId);
        if (!game.isFinished()) {
            throw new FootyException(GameErrorCode.GAME_NOT_FINISHED_FOR_RATING);
        }

        List<GamePlayer> players = gamePlayerRepository.findAllByGameIdAndIdIn(gameId, evaluations.keySet());
        if (players.size() != evaluations.size()) {
            throw new FootyException(GameErrorCode.GAME_PLAYER_NOT_FOUND);
        }
        if (players.stream().anyMatch(player -> isHost(game, player))) {
            throw new FootyException(GameErrorCode.HOST_SELF_RATING);
        }
        for (GamePlayer player : players) {
            PostGameEvaluation evaluation = evaluations.get(player.getId());
            player.changeSkillLevel(evaluation.skillLevel());
            player.changeRating(evaluation.rating());
        }
        List<Long> memberIds = memberIdsOf(players);
        memberSkillService.refresh(memberIds);
        memberRatingService.refresh(memberIds);
    }

    /**
     * 파티장에게 평가 대상(파티장 본인을 뺀 참가 선수)과 저장된 실력·평점을 참여 순으로 보여 준다.
     * 실력은 회원 실력으로 채워 보여 줄 수 있도록 회원을 함께 읽는다. 선수 본인은 경기별 평가를 볼 수 없다.
     */
    @Transactional(readOnly = true)
    public List<GamePlayer> list(Long requesterId, Long gameId) {
        Game game = gameReader.getGameAsHost(gameId, requesterId);
        return gamePlayerRepository.findWithMemberByGameIdOrderByJoinedAtAscIdAsc(gameId).stream()
                .filter(player -> !isHost(game, player))
                .toList();
    }

    // 0.5 단위인지는 2를 곱해 정수가 되는지로 본다
    private void validateRating(BigDecimal rating) {
        boolean inRange = rating.compareTo(MIN_RATING) >= 0 && rating.compareTo(MAX_RATING) <= 0;
        boolean halfStep = rating.multiply(TWO).stripTrailingZeros().scale() <= 0;
        if (!inRange || !halfStep) {
            throw new FootyException(GameErrorCode.INVALID_RATING);
        }
    }

    private boolean isHost(Game game, GamePlayer player) {
        return player.getMember() != null && game.isHostedBy(player.getMember().getId());
    }

    // 비회원 선수는 경기별 값만 남고 회원 실력·평점이 없다
    private List<Long> memberIdsOf(List<GamePlayer> players) {
        return players.stream()
                .map(GamePlayer::getMember)
                .filter(Objects::nonNull)
                .map(Member::getId)
                .toList();
    }

    /**
     * 한 선수의 경기 후 평가. rating이 null이면 평점을 주지 않은 것이다.
     */
    public record PostGameEvaluation(int skillLevel, BigDecimal rating) {
    }
}
