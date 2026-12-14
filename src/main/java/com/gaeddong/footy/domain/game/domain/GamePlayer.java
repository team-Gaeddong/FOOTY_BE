package com.gaeddong.footy.domain.game.domain;

import com.gaeddong.footy.domain.member.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "game_player",
        uniqueConstraints = @UniqueConstraint(name = "uk_game_player_member", columnNames = {"game_id", "member_id"})
)
public class GamePlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "game_player_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false, foreignKey = @ForeignKey(name = "fk_game_player_game"))
    private Game game;

    // 비회원 선수는 NULL
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", foreignKey = @ForeignKey(name = "fk_game_player_member"))
    private Member member;

    @Column(name = "name", nullable = false, length = 30)
    private String name;

    // 이 경기의 실력(팀 짜기용). 경기 전 입력, 팀 짜기 때 복사한 회원 실력, 경기 후 입력 순으로 덮인다(D-43). 없으면 NULL
    @Column(name = "skill_level")
    private Integer skillLevel;

    // 경기 후 평점(D-41). 1.0~10.0, 0.5 단위. 파티장이 주기 전에는 NULL
    @Column(name = "rating", precision = 3, scale = 1)
    private BigDecimal rating;

    @Column(name = "is_substitute", nullable = false)
    private boolean substitute = false;

    @Column(name = "joined_at", nullable = false)
    private LocalDateTime joinedAt;

    // 참여 시각은 호출하는 쪽이 Clock으로 만들어 넘긴다(D-08)
    public GamePlayer(Game game, Member member, String name, LocalDateTime joinedAt) {
        this.game = game;
        this.member = member;
        this.name = name;
        this.joinedAt = joinedAt;
    }

    /**
     * 팀 짜기에 쓰는 실력이다. 경기별 실력이 없으면 회원 실력을 쓰고, 둘 다 없으면 NULL(언랭크)이다(D-43).
     * 회원 실력을 읽으므로 회원을 함께 조회한 선수에게 부른다.
     */
    public Integer effectiveSkillLevel() {
        if (skillLevel != null || member == null) {
            return skillLevel;
        }
        return member.getSkillLevel();
    }

    public void changeSkillLevel(int skillLevel) {
        this.skillLevel = skillLevel;
    }

    // null이면 평점을 지운다(경기 후 평점은 선택, D-41)
    public void changeRating(BigDecimal rating) {
        this.rating = rating;
    }

    public void changeSubstitute(boolean substitute) {
        this.substitute = substitute;
    }
}
