package com.gaeddong.footy.domain.member.presentation;

import com.gaeddong.footy.domain.auth.domain.repository.AccessTokenBlacklistRepository;
import com.gaeddong.footy.domain.game.domain.Game;
import com.gaeddong.footy.domain.game.domain.GamePlayer;
import com.gaeddong.footy.domain.game.domain.GameStatus;
import com.gaeddong.footy.domain.game.domain.repository.GamePlayerRepository;
import com.gaeddong.footy.domain.game.domain.repository.GameRepository;
import com.gaeddong.footy.domain.member.domain.Member;
import com.gaeddong.footy.domain.member.domain.Provider;
import com.gaeddong.footy.domain.member.domain.repository.MemberRepository;
import com.gaeddong.footy.global.security.jwt.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원 실력(D-43): 종료된 경기에서 받은 경기별 실력의 평균을 정수로 반올림한 값이고, 경기 후 평가를 저장할 때 갱신된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MemberSkillApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private GameRepository gameRepository;

    @Autowired
    private GamePlayerRepository gamePlayerRepository;

    @MockitoBean
    private AccessTokenBlacklistRepository blacklistRepository;

    @Test
    void 회원_실력은_종료된_경기에서_받은_실력의_평균을_반올림한_값이다() throws Exception {
        Member host = saveMember("host");
        Member player = saveMember("player");
        assertThat(skillOf(player)).isNull();

        evaluate(join(saveGame(host, GameStatus.FINISHED), player), host, 7);
        // 한 경기만으로도 실력이 생긴다
        assertThat(skillOf(player)).isEqualTo(7);

        evaluate(join(saveGame(host, GameStatus.FINISHED), player), host, 8);
        // (7 + 8) / 2 = 7.5 → 8
        assertThat(skillOf(player)).isEqualTo(8);

        evaluate(join(saveGame(host, GameStatus.FINISHED), player), host, 4);
        // (7 + 8 + 4) / 3 = 6.33… → 6
        assertThat(skillOf(player)).isEqualTo(6);
    }

    @Test
    void 이미_준_실력을_고치면_회원_실력도_다시_계산한다() throws Exception {
        Member host = saveMember("host");
        Member player = saveMember("player");

        evaluate(join(saveGame(host, GameStatus.FINISHED), player), host, 4);
        GamePlayer second = join(saveGame(host, GameStatus.FINISHED), player);
        evaluate(second, host, 6);
        assertThat(skillOf(player)).isEqualTo(5);

        evaluate(second, host, 10);
        assertThat(skillOf(player)).isEqualTo(7);
    }

    @Test
    void 종료된_경기의_실력만_평균에_넣는다() throws Exception {
        Member host = saveMember("host");
        Member player = saveMember("player");
        // 넣지 않는 경기: 모집 중인 경기, 삭제된 종료 경기
        withSkill(join(saveGame(host, GameStatus.RECRUITING), player), 1);
        Game deleted = saveGame(host, GameStatus.FINISHED);
        ReflectionTestUtils.setField(deleted, "deleted", true);
        withSkill(join(gameRepository.saveAndFlush(deleted), player), 1);
        // 경기 후 평가가 없어도 종료된 경기에 남은 실력은 넣는다
        withSkill(join(saveGame(host, GameStatus.FINISHED), player), 5);

        evaluate(join(saveGame(host, GameStatus.FINISHED), player), host, 9);

        // (5 + 9) / 2 = 7
        assertThat(skillOf(player)).isEqualTo(7);
    }

    @Test
    void 경기_후_실력은_다음_경기의_팀_짜기에_쓰인다() throws Exception {
        Member host = saveMember("host");
        Member player = saveMember("player");
        evaluate(join(saveGame(host, GameStatus.FINISHED), player), host, 9);

        Game next = saveGame(host, GameStatus.RECRUITING);
        GamePlayer hostPlayer = withSkill(join(next, host), 5);
        GamePlayer nextPlayer = join(next, player);

        // 다음 경기에서는 실력을 입력하지 않아도 회원 실력 9로 팀을 짠다
        mockMvc.perform(post("/games/{gameId}/lineups", next.getId()).header("Authorization", token(host)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.teams[0].members[0].gamePlayerId").value(nextPlayer.getId()))
                .andExpect(jsonPath("$.teams[0].members[0].skillLevel").value(9))
                .andExpect(jsonPath("$.teams[0].totalSkill").value(9))
                .andExpect(jsonPath("$.teams[1].members[0].gamePlayerId").value(hostPlayer.getId()))
                .andExpect(jsonPath("$.teams[1].totalSkill").value(5));
    }

    private Integer skillOf(Member member) {
        return memberRepository.findById(member.getId()).orElseThrow().getSkillLevel();
    }

    private void evaluate(GamePlayer player, Member host, int skillLevel) throws Exception {
        mockMvc.perform(patch("/games/{gameId}/players/ratings", player.getGame().getId())
                        .header("Authorization", token(host))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"players\":[{\"gamePlayerId\":" + player.getId()
                                + ",\"skillLevel\":" + skillLevel + "}]}"))
                .andExpect(status().isNoContent());
    }

    private GamePlayer withSkill(GamePlayer player, int skillLevel) {
        player.changeSkillLevel(skillLevel);
        return gamePlayerRepository.saveAndFlush(player);
    }

    private Member saveMember(String nickname) {
        String key = UUID.randomUUID().toString();
        Member member = Member.builder()
                .email(key + "@example.com")
                .provider(Provider.GOOGLE)
                .providerId(key)
                .build();
        member.completeOnboarding(nickname);
        return memberRepository.saveAndFlush(member);
    }

    private Game saveGame(Member host, GameStatus status) {
        Game game = Game.create(host, "주말 풋살", LocalDateTime.now().plusDays(2),
                "풋살장", 10, 2, LocalDateTime.now());
        ReflectionTestUtils.setField(game, "status", status);
        return gameRepository.saveAndFlush(game);
    }

    private GamePlayer join(Game game, Member member) {
        return gamePlayerRepository.saveAndFlush(
                new GamePlayer(game, member, member.getNickname(), LocalDateTime.now()));
    }

    private String token(Member member) {
        return "Bearer " + jwtProvider.createAccessToken(member.getId());
    }
}
