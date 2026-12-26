package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.GuildExpSourceType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildExperienceResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildExperienceHistory;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.metaservice.guildlevelconfig.application.GuildLevelConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.application.UserLevelConfigCacheService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/** 멱등 키로 하는 길드 경험치 지급 · 환수 · 취소 — 같은 지급이 두 번 쌓이지 않고, 되돌린 뒤에는 같은 키로 다시 지급된다. */
@ExtendWith(MockitoExtension.class)
class GuildExperienceServiceIdempotencyTest {

    private static final Long GUILD_ID = 1L;
    private static final String USER_ID = "user-1025";
    private static final String KEY = "GUILD_MISSION:E30";
    private static final Long HISTORY_ID = 700L;

    @Mock private GuildRepository guildRepository;
    @Mock private GuildLevelConfigCacheService guildLevelConfigCacheService;
    @Mock private GuildExperienceHistoryRepository historyRepository;
    @Mock private GuildMemberRepository guildMemberRepository;
    @Mock private UserLevelConfigCacheService userLevelConfigCacheService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private GuildPointService guildPointService;

    @InjectMocks private GuildExperienceService guildExperienceService;

    private Guild guild;

    @BeforeEach
    void setUp() {
        guild =
                Guild.builder()
                        .name("새벽 러닝 크루")
                        .description("매일 달린다")
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId(USER_ID)
                        .maxMembers(50)
                        .categoryId(1L)
                        .build();
        setId(guild, GUILD_ID);
        guild.setCurrentExp(100);
        guild.setTotalExp(100);
    }

    private void givenGuild() {
        when(guildRepository.findByIdAndIsActiveTrue(GUILD_ID)).thenReturn(Optional.of(guild));
    }

    /** 키로 지급해 둔 이력 행 */
    private GuildExperienceHistory grantedRow(Guild ownerGuild, int expAmount) {
        GuildExperienceHistory row =
                GuildExperienceHistory.builder()
                        .guild(ownerGuild)
                        .sourceType(GuildExpSourceType.GUILD_MISSION_EXECUTION)
                        .sourceId(10L)
                        .contributorId(USER_ID)
                        .expAmount(expAmount)
                        .levelBefore(1)
                        .levelAfter(1)
                        .idempotencyKey(KEY)
                        .build();
        setId(row, HISTORY_ID);
        return row;
    }

    private Guild otherGuild() {
        Guild other =
                Guild.builder()
                        .name("다른 길드")
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId("someone-else")
                        .maxMembers(10)
                        .build();
        setId(other, 2L);
        return other;
    }

    private void givenGranted(GuildExperienceHistory row) {
        when(historyRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.of(row));
    }

    private void givenReleased(int rows) {
        when(historyRepository.releaseIdempotencyKey(HISTORY_ID, KEY, KEY + ":R" + HISTORY_ID))
                .thenReturn(rows);
    }

    private GuildExperienceResponse grantOnce(int expAmount, String key) {
        return guildExperienceService.addExperienceOnce(
                GUILD_ID,
                expAmount,
                GuildExpSourceType.GUILD_MISSION_EXECUTION,
                10L,
                USER_ID,
                "길드 미션 수행: 아침 달리기",
                key);
    }

    private GuildExperienceHistory savedHistory() {
        ArgumentCaptor<GuildExperienceHistory> captor =
                ArgumentCaptor.forClass(GuildExperienceHistory.class);
        verify(historyRepository).save(captor.capture());
        return captor.getValue();
    }

    @Nested
    @DisplayName("addExperienceOnce — 멱등 키로 한 번만 지급")
    class AddExperienceOnceTest {

        @Test
        @DisplayName("처음 지급: 경험치와 활동 포인트를 쌓고 이력에 키를 남긴다")
        void firstGrant_savesKey() {
            givenGuild();
            when(historyRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());

            grantOnce(30, KEY);

            assertThat(guild.getTotalExp()).isEqualTo(130);
            verify(guildPointService).accruePoints(guild, USER_ID, 30);
            GuildExperienceHistory saved = savedHistory();
            assertThat(saved.getIdempotencyKey()).isEqualTo(KEY);
            assertThat(saved.getExpAmount()).isEqualTo(30);
        }

        @Test
        @DisplayName("같은 키로 다시 부르면 경험치도 활동 포인트도 다시 쌓지 않고 지금 값을 돌려준다")
        void sameKeyAgain_doesNotGrant() {
            givenGuild();
            givenGranted(grantedRow(guild, 30));

            GuildExperienceResponse response = grantOnce(30, KEY);

            assertThat(response.getTotalExp()).isEqualTo(100);
            assertThat(guild.getTotalExp()).isEqualTo(100);
            verify(historyRepository, never()).save(any());
            verifyNoInteractions(guildPointService, eventPublisher);
        }

        @Test
        @DisplayName("같은 키가 다른 길드의 지급이면 지급하지 않고 예외를 낸다")
        void sameKeyOtherGuild_throws() {
            givenGranted(grantedRow(otherGuild(), 30));

            assertThatThrownBy(() -> grantOnce(30, KEY))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KEY);
            verify(historyRepository, never()).save(any());
            verifyNoInteractions(guildRepository, guildPointService);
        }

        @Test
        @DisplayName("키가 비었거나 너무 길면 지급하지 않고 예외를 낸다")
        void invalidKey_throws() {
            assertThatThrownBy(() -> grantOnce(30, null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> grantOnce(30, ""))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> grantOnce(30, "k".repeat(121)))
                    .isInstanceOf(IllegalArgumentException.class);
            verifyNoInteractions(historyRepository, guildRepository);
        }

        @Test
        @DisplayName("키 없는 addExperience 는 지금처럼 키를 남기지 않는다")
        void plainGrant_noKey() {
            givenGuild();

            guildExperienceService.addExperience(
                    GUILD_ID, 30, GuildExpSourceType.GUILD_MISSION_EXECUTION, 10L, USER_ID, "수행");

            assertThat(savedHistory().getIdempotencyKey()).isNull();
            verify(historyRepository, never()).findByIdempotencyKey(anyString());
        }
    }

    @Nested
    @DisplayName("revertExperienceGrant — 지급 키로 되돌리기")
    class RevertExperienceGrantTest {

        @Test
        @DisplayName("지급 행에 적힌 금액을 빼고 키를 사용 끝으로 바꾼다 — 활동 포인트는 건드리지 않는다")
        void reverts_withRecordedAmount() {
            givenGuild();
            givenGranted(grantedRow(guild, 30));
            givenReleased(1);

            boolean reverted =
                    guildExperienceService.revertExperienceGrant(
                            GUILD_ID, KEY, "미션 완료 보상 - 길드 경험치 환수");

            assertThat(reverted).isTrue();
            assertThat(guild.getTotalExp()).isEqualTo(70);
            assertThat(guild.getCurrentExp()).isEqualTo(70);
            GuildExperienceHistory negative = savedHistory();
            assertThat(negative.getExpAmount()).isEqualTo(-30);
            assertThat(negative.getContributorId()).isEqualTo(USER_ID);
            assertThat(negative.getSourceId()).isEqualTo(10L);
            // 환수 행에는 키를 남기지 않는다 — 같은 키로 다시 지급할 수 있어야 한다
            assertThat(negative.getIdempotencyKey()).isNull();
            verifyNoInteractions(guildPointService);
        }

        @Test
        @DisplayName("키에 해당하는 지급이 없으면(이미 되돌림 · 지급된 적 없음) 아무것도 하지 않는다")
        void noGrant_doesNothing() {
            when(historyRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());

            boolean reverted = guildExperienceService.revertExperienceGrant(GUILD_ID, KEY, "환수");

            assertThat(reverted).isFalse();
            verify(historyRepository, never()).save(any());
            verifyNoInteractions(guildRepository);
        }

        @Test
        @DisplayName("키를 바꾸는 UPDATE 가 0행이면(동시에 온 다른 되돌리기가 먼저 바꿈) 빼지 않는다")
        void lostRace_doesNotSubtract() {
            givenGranted(grantedRow(guild, 30));
            givenReleased(0);

            boolean reverted = guildExperienceService.revertExperienceGrant(GUILD_ID, KEY, "환수");

            assertThat(reverted).isFalse();
            assertThat(guild.getTotalExp()).isEqualTo(100);
            verify(historyRepository, never()).save(any());
            verifyNoInteractions(guildRepository);
        }

        @Test
        @DisplayName("다른 길드의 지급이면 되돌리지 않고 예외를 낸다")
        void otherGuild_throws() {
            givenGranted(grantedRow(otherGuild(), 30));

            assertThatThrownBy(
                            () -> guildExperienceService.revertExperienceGrant(GUILD_ID, KEY, "환수"))
                    .isInstanceOf(IllegalStateException.class);
            verify(historyRepository, never())
                    .releaseIdempotencyKey(anyLong(), anyString(), anyString());
        }

        @Test
        @DisplayName("키가 비어 있으면 예외를 낸다")
        void invalidKey_throws() {
            assertThatThrownBy(
                            () -> guildExperienceService.revertExperienceGrant(GUILD_ID, " ", "환수"))
                    .isInstanceOf(IllegalArgumentException.class);
            verifyNoInteractions(historyRepository);
        }
    }

    @Nested
    @DisplayName("cancelMissionExperience(…, 지급 키) — 완료한 길드 미션 수행 취소")
    class CancelMissionExperienceWithKeyTest {

        private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 27, 1, 0);

        private GuildExperienceResponse cancel(String grantKey) {
            return guildExperienceService.cancelMissionExperience(
                    GUILD_ID, 30, 10L, USER_ID, "길드 미션 취소: 아침 달리기", COMPLETED_AT, grantKey);
        }

        @Test
        @DisplayName("취소하면서 지급 키를 사용 끝으로 바꾼다 — 같은 수행을 다시 완료하면 다시 지급된다")
        void releasesGrantKey() {
            givenGuild();
            givenGranted(grantedRow(guild, 30));
            givenReleased(1);

            cancel(KEY);

            verify(historyRepository)
                    .releaseIdempotencyKey(HISTORY_ID, KEY, KEY + ":R" + HISTORY_ID);
            assertThat(guild.getTotalExp()).isEqualTo(70);
            assertThat(savedHistory().getExpAmount()).isEqualTo(-30);
        }

        @Test
        @DisplayName("키가 없는 지급(이 기능 전의 지급 · 자동 종료)이어도 그대로 취소한다")
        void grantWithoutKey_stillCancels() {
            givenGuild();
            when(historyRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());

            cancel(KEY);

            verify(historyRepository, never())
                    .releaseIdempotencyKey(anyLong(), anyString(), anyString());
            assertThat(guild.getTotalExp()).isEqualTo(70);
        }

        @Test
        @DisplayName("키를 넘기지 않으면(null · 공백) 키를 찾지 않고 취소만 한다")
        void noKey_onlyCancels() {
            givenGuild();

            cancel(null);
            cancel(" ");

            verify(historyRepository, never()).findByIdempotencyKey(anyString());
            assertThat(guild.getTotalExp()).isEqualTo(40);
        }
    }
}
