package com.gaeddong.footy.domain.game.presentation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * 경기 후 평가. 실력(skillLevel)은 필수, 평점(rating)은 선택이다(D-41, D-43).
 * 평점의 범위(1.0~10.0)와 0.5 단위는 서비스에서 확인한다(GAME_400_5).
 */
public record UpdatePlayerRatingsRequest(
        @NotEmpty List<@NotNull @Valid PlayerRating> players
) {
    public record PlayerRating(
            @NotNull Long gamePlayerId,
            @NotNull @Min(1) @Max(10) Integer skillLevel,
            BigDecimal rating
    ) {
    }
}
