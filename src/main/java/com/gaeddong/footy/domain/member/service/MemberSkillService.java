package com.gaeddong.footy.domain.member.service;

import com.gaeddong.footy.domain.game.domain.repository.GamePlayerRepository;
import com.gaeddong.footy.domain.game.domain.repository.GamePlayerRepository.SkillSummary;
import com.gaeddong.footy.domain.member.domain.Member;
import com.gaeddong.footy.domain.member.domain.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 회원 실력(member.skill_level)을 다시 계산한다(D-43).
 * 실력은 종료된 경기에서 받은 경기별 실력(game_player.skill_level)의 평균을 정수로 반올림한 값이고,
 * 그런 경기가 없으면 NULL(언랭크)이다. 다음 경기의 팀 짜기에서 경기별 실력이 없을 때 쓴다.
 */
@Service
@RequiredArgsConstructor
public class MemberSkillService {

    private final GamePlayerRepository gamePlayerRepository;
    private final MemberRepository memberRepository;

    /**
     * 이 회원들의 실력을 다시 계산한다. 경기 후 평가를 저장한 직후에 부른다(D-43).
     */
    @Transactional
    public void refresh(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return;
        }
        Map<Long, Double> averages = gamePlayerRepository.summarizeSkills(memberIds).stream()
                .collect(Collectors.toMap(SkillSummary::getMemberId, SkillSummary::getAverage));
        for (Member member : memberRepository.findAllById(memberIds)) {
            Double average = averages.get(member.getId());
            member.changeSkillLevel(average == null ? null : round(average));
        }
    }

    private int round(double average) {
        return BigDecimal.valueOf(average).setScale(0, RoundingMode.HALF_UP).intValue();
    }
}
