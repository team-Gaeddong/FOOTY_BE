package com.gaeddong.footy.domain.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 회원. 스키마는 docs/erd/footy_erd.sql의 member, UNIQUE는 docs/erd/constraints.md를 따른다.
 * 첫 Google 로그인 때 생성되고, 온보딩을 마치면 nickname이 채워진다(C-15).
 */
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@Getter
@Table(
        name = "member",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_member_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_member_provider", columnNames = {"provider", "provider_id"}),
                @UniqueConstraint(name = "uk_member_nickname", columnNames = "nickname")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    private Long id;

    @Column(name = "email", nullable = false, length = 100)
    private String email;

    @Column(name = "nickname", length = 30)
    private String nickname;

    // 평점(D-38). 컬럼이 NOT NULL이라 아직 평점이 없으면 0으로 둔다. 평점은 1~10점의 평균이라 0이 될 수 없다
    @Builder.Default
    @Column(name = "rating", nullable = false, precision = 5, scale = 2)
    private BigDecimal rating = BigDecimal.ZERO;

    // 실력(D-43). 종료된 경기에서 받은 경기별 실력의 평균(반올림)이고, 아직 없으면 NULL(언랭크)이다
    @Column(name = "skill_level")
    private Integer skillLevel;

    @Builder.Default
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted = false;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    private Provider provider;

    @Column(name = "provider_id", nullable = false, length = 255)
    private String providerId;

    @Builder.Default
    @Column(name = "is_onboarded", nullable = false)
    private boolean onboarded = false;

    public boolean hasRating() {
        return rating.signum() > 0;
    }

    public void changeRating(BigDecimal rating) {
        this.rating = rating;
    }

    public void clearRating() {
        this.rating = BigDecimal.ZERO;
    }

    // null이면 언랭크로 되돌린다
    public void changeSkillLevel(Integer skillLevel) {
        this.skillLevel = skillLevel;
    }

    public void completeOnboarding(String nickname) {
        if (onboarded) {
            throw new IllegalStateException("이미 온보딩을 마친 회원입니다.");
        }
        this.nickname = nickname;
        this.onboarded = true;
    }

    /**
     * 탈퇴는 소프트 삭제다(is_deleted, deleted_at).
     */
    public void withdraw(LocalDateTime now) {
        if (deleted) {
            throw new IllegalStateException("이미 탈퇴한 회원입니다.");
        }
        this.deleted = true;
        this.deletedAt = now;
    }

    /**
     * 탈퇴한 회원이 같은 Google 계정으로 다시 로그인하면 계정을 복구한다(D-05d).
     */
    public void restore() {
        if (!deleted) {
            throw new IllegalStateException("탈퇴하지 않은 회원입니다.");
        }
        this.deleted = false;
        this.deletedAt = null;
    }
}
