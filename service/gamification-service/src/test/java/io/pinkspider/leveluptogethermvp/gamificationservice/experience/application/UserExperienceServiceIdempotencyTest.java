package io.pinkspider.leveluptogethermvp.gamificationservice.experience.application;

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

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.ExperienceHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.domain.dto.UserExperienceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.ExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserCategoryExperienceRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.application.UserLevelConfigCacheService;
import java.util.Collections;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/** 멱등 키로 하는 지급 · 환수 · 취소 — 같은 지급이 두 번 반영되지 않고, 되돌린 뒤에는 같은 키로 다시 지급된다. */
@ExtendWith(MockitoExtension.class)
class UserExperienceServiceIdempotencyTest {

    private static final String USER_ID = "user-1025";
    private static final String KEY = "MISSION_COMPLETE:E30";
    private static final Long HISTORY_ID = 900L;

    @Mock private UserExperienceRepository userExperienceRepository;
    @Mock private ExperienceHistoryRepository experienceHistoryRepository;
    @Mock private UserCategoryExperienceRepository userCategoryExperienceRepository;
    @Mock private UserLevelConfigCacheService userLevelConfigCacheService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private DiamondService diamondService;

    @InjectMocks private UserExperienceService userExperienceService;

    private UserExperience userExperience(int level, int currentExp, int totalExp) {
        UserExperience userExp =
                UserExperience.builder()
                        .userId(USER_ID)
                        .currentLevel(level)
                        .currentExp(currentExp)
                        .totalExp(totalExp)
                        .build();
        setId(userExp, 1L);
        return userExp;
    }

    private void givenUserExperience(UserExperience userExp) {
        when(userExperienceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(userExp));
    }

    private void givenNoLevelConfigs() {
        when(userLevelConfigCacheService.getAllLevelConfigs()).thenReturn(Collections.emptyList());
    }

    /** 키로 지급해 둔 이력 행 */
    private ExperienceHistory grantedRow(String userId, int expAmount, Integer expDeducted) {
        ExperienceHistory row =
                ExperienceHistory.builder()
                        .userId(userId)
                        .sourceType(ExpSourceType.MISSION_EXECUTION)
                        .sourceId(10L)
                        .expAmount(expAmount)
                        .categoryName("운동")
                        .levelBefore(3)
                        .levelAfter(4)
                        .expDeducted(expDeducted)
                        .idempotencyKey(KEY)
                        .build();
        setId(row, HISTORY_ID);
        return row;
    }

    private void givenGranted(ExperienceHistory row) {
        when(experienceHistoryRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.of(row));
    }

    private void givenReleased(int rows) {
        when(experienceHistoryRepository.releaseIdempotencyKey(
                        HISTORY_ID, KEY, KEY + ":R" + HISTORY_ID))
                .thenReturn(rows);
    }

    private UserExperienceResponse grantOnce(int expAmount, String key) {
        return userExperienceService.addExperienceOnce(
                USER_ID,
                expAmount,
                ExpSourceType.MISSION_EXECUTION,
                10L,
                "미션 수행 완료: 아침 스트레칭",
                null,
                "운동",
                key);
    }

    private ExperienceHistory savedHistory() {
        ArgumentCaptor<ExperienceHistory> captor = ArgumentCaptor.forClass(ExperienceHistory.class);
        verify(experienceHistoryRepository).save(captor.capture());
        return captor.getValue();
    }

    @Nested
    @DisplayName("addExperienceOnce — 멱등 키로 한 번만 지급")
    class AddExperienceOnceTest {

        @Test
        @DisplayName("처음 지급: 경험치를 올리고 이력에 키와 갚은 마이너스 경험치(0)를 남긴다")
        void firstGrant_savesKey() {
            UserExperience userExp = userExperience(1, 50, 50);
            givenUserExperience(userExp);
            givenNoLevelConfigs();
            when(experienceHistoryRepository.findByIdempotencyKey(KEY))
                    .thenReturn(Optional.empty());

            UserExperienceResponse response = grantOnce(30, KEY);

            assertThat(userExp.getTotalExp()).isEqualTo(80);
            assertThat(response.getExpDeducted()).isZero();
            ExperienceHistory saved = savedHistory();
            assertThat(saved.getIdempotencyKey()).isEqualTo(KEY);
            assertThat(saved.getExpAmount()).isEqualTo(30);
            assertThat(saved.getExpDeducted()).isZero();
        }

        @Test
        @DisplayName("처음 지급에서 누적 마이너스 경험치를 갚으면 갚은 양을 이력에 남긴다")
        void firstGrant_savesExpDeducted() {
            UserExperience userExp = userExperience(1, 0, 0);
            userExp.addDebt(20);
            givenUserExperience(userExp);
            givenNoLevelConfigs();
            when(experienceHistoryRepository.findByIdempotencyKey(KEY))
                    .thenReturn(Optional.empty());

            UserExperienceResponse response = grantOnce(50, KEY);

            assertThat(response.getExpDeducted()).isEqualTo(20);
            assertThat(userExp.getTotalExp()).isEqualTo(30);
            ExperienceHistory saved = savedHistory();
            assertThat(saved.getExpAmount()).isEqualTo(50);
            assertThat(saved.getExpDeducted()).isEqualTo(20);
        }

        @Test
        @DisplayName("같은 키로 다시 부르면 경험치를 올리지 않고 그때 결과(지급 직후 레벨 · 갚은 양)를 돌려준다")
        void sameKeyAgain_returnsRecordedResult() {
            // 지급 뒤에 다른 지급으로 레벨이 더 올랐다(4 → 6). 응답의 레벨은 그 지급 직후의 레벨(4)이다
            UserExperience userExp = userExperience(6, 10, 900);
            givenUserExperience(userExp);
            givenGranted(grantedRow(USER_ID, 30, 20));

            UserExperienceResponse response = grantOnce(30, KEY);

            assertThat(response.getCurrentLevel()).isEqualTo(4);
            assertThat(response.getExpDeducted()).isEqualTo(20);
            assertThat(userExp.getTotalExp()).isEqualTo(900);
            assertThat(userExp.getCurrentExp()).isEqualTo(10);
            verify(experienceHistoryRepository, never()).save(any());
            // 레벨업 이벤트 · 업적 판정 · 레벨업 다이아를 다시 내지 않는다
            verifyNoInteractions(eventPublisher, diamondService);
        }

        @Test
        @DisplayName("예전 이력 행(갚은 양 · 지급 뒤 레벨이 비어 있음)이면 0 과 지금 레벨을 돌려준다")
        void sameKeyAgain_rowWithoutDetails() {
            UserExperience userExp = userExperience(6, 10, 900);
            givenUserExperience(userExp);
            ExperienceHistory row = grantedRow(USER_ID, 30, null);
            row.setLevelAfter(null);
            givenGranted(row);

            UserExperienceResponse response = grantOnce(30, KEY);

            assertThat(response.getExpDeducted()).isZero();
            assertThat(response.getCurrentLevel()).isEqualTo(6);
        }

        @Test
        @DisplayName("같은 키가 다른 유저의 지급이면 지급하지 않고 예외를 낸다")
        void sameKeyOtherUser_throws() {
            givenGranted(grantedRow("someone-else", 30, 0));

            assertThatThrownBy(() -> grantOnce(30, KEY))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KEY);
            verify(experienceHistoryRepository, never()).save(any());
            verifyNoInteractions(userExperienceRepository);
        }

        @Test
        @DisplayName("키가 비었거나 너무 길면 지급하지 않고 예외를 낸다 — 키 없는 지급으로 내려가지 않는다")
        void invalidKey_throws() {
            assertThatThrownBy(() -> grantOnce(30, null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> grantOnce(30, " "))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> grantOnce(30, "k".repeat(121)))
                    .isInstanceOf(IllegalArgumentException.class);
            verifyNoInteractions(experienceHistoryRepository, userExperienceRepository);
        }

        @Test
        @DisplayName("키 없는 addExperience 는 지금처럼 키를 남기지 않는다")
        void plainGrant_noKey() {
            givenUserExperience(userExperience(1, 50, 50));
            givenNoLevelConfigs();

            userExperienceService.addExperience(
                    USER_ID, 30, ExpSourceType.ACHIEVEMENT, null, "업적 보상", null, null);

            assertThat(savedHistory().getIdempotencyKey()).isNull();
            verify(experienceHistoryRepository, never()).findByIdempotencyKey(anyString());
        }
    }

    @Nested
    @DisplayName("revertExperienceGrant — 지급 키로 되돌리기")
    class RevertExperienceGrantTest {

        @Test
        @DisplayName("지급 행에 적힌 금액과 갚은 마이너스 경험치로 되돌리고 키를 사용 끝으로 바꾼다")
        void reverts_withRecordedAmounts() {
            // 50 을 주면서 누적 마이너스 경험치 20 을 갚았다 → 실제로는 30 이 올랐다
            UserExperience userExp = userExperience(4, 30, 430);
            givenUserExperience(userExp);
            givenGranted(grantedRow(USER_ID, 50, 20));
            givenReleased(1);

            boolean reverted =
                    userExperienceService.revertExperienceGrant(
                            USER_ID, KEY, "미션 완료 보상 - 경험치 환수", null);

            assertThat(reverted).isTrue();
            assertThat(userExp.getTotalExp()).isEqualTo(400);
            assertThat(userExp.getCurrentExp()).isZero();
            assertThat(userExp.getExpDebt()).isEqualTo(20);
            ExperienceHistory negative = savedHistory();
            assertThat(negative.getExpAmount()).isEqualTo(-50);
            assertThat(negative.getSourceType()).isEqualTo(ExpSourceType.MISSION_EXECUTION);
            assertThat(negative.getSourceId()).isEqualTo(10L);
            assertThat(negative.getCategoryName()).isEqualTo("운동");
            // 환수 행에는 키를 남기지 않는다 — 같은 키로 다시 지급할 수 있어야 한다
            assertThat(negative.getIdempotencyKey()).isNull();
        }

        @Test
        @DisplayName("갚은 양이 비어 있는 지급 행은 0 으로 보고 금액 전체를 뺀다")
        void reverts_rowWithoutExpDeducted() {
            UserExperience userExp = userExperience(4, 30, 430);
            givenUserExperience(userExp);
            givenGranted(grantedRow(USER_ID, 30, null));
            givenReleased(1);

            boolean reverted =
                    userExperienceService.revertExperienceGrant(USER_ID, KEY, "환수", null);

            assertThat(reverted).isTrue();
            assertThat(userExp.getTotalExp()).isEqualTo(400);
            assertThat(userExp.getCurrentExp()).isZero();
        }

        @Test
        @DisplayName("키에 해당하는 지급이 없으면(이미 되돌림 · 지급된 적 없음) 아무것도 하지 않는다")
        void noGrant_doesNothing() {
            when(experienceHistoryRepository.findByIdempotencyKey(KEY))
                    .thenReturn(Optional.empty());

            boolean reverted =
                    userExperienceService.revertExperienceGrant(USER_ID, KEY, "환수", null);

            assertThat(reverted).isFalse();
            verify(experienceHistoryRepository, never())
                    .releaseIdempotencyKey(anyLong(), anyString(), anyString());
            verify(experienceHistoryRepository, never()).save(any());
            verifyNoInteractions(userExperienceRepository);
        }

        @Test
        @DisplayName("키를 바꾸는 UPDATE 가 0행이면(동시에 온 다른 되돌리기가 먼저 바꿈) 빼지 않는다")
        void lostRace_doesNotSubtract() {
            givenGranted(grantedRow(USER_ID, 50, 0));
            givenReleased(0);

            boolean reverted =
                    userExperienceService.revertExperienceGrant(USER_ID, KEY, "환수", null);

            assertThat(reverted).isFalse();
            verify(experienceHistoryRepository, never()).save(any());
            verifyNoInteractions(userExperienceRepository);
        }

        @Test
        @DisplayName("다른 유저의 지급이면 되돌리지 않고 예외를 낸다")
        void otherUser_throws() {
            givenGranted(grantedRow("someone-else", 50, 0));

            assertThatThrownBy(
                            () ->
                                    userExperienceService.revertExperienceGrant(
                                            USER_ID, KEY, "환수", null))
                    .isInstanceOf(IllegalStateException.class);
            verify(experienceHistoryRepository, never())
                    .releaseIdempotencyKey(anyLong(), anyString(), anyString());
        }

        @Test
        @DisplayName("키가 비어 있으면 예외를 낸다")
        void invalidKey_throws() {
            assertThatThrownBy(
                            () ->
                                    userExperienceService.revertExperienceGrant(
                                            USER_ID, "", "환수", null))
                    .isInstanceOf(IllegalArgumentException.class);
            verifyNoInteractions(experienceHistoryRepository);
        }
    }

    @Nested
    @DisplayName("cancelExperience(…, 지급 키) — 완료한 수행 취소")
    class CancelExperienceWithKeyTest {

        private UserExperienceResponse cancel(String grantKey) {
            return userExperienceService.cancelExperience(
                    USER_ID,
                    30,
                    ExpSourceType.MISSION_CANCEL,
                    10L,
                    "미션 취소: 아침 스트레칭",
                    null,
                    "운동",
                    grantKey);
        }

        @Test
        @DisplayName("취소하면서 지급 키를 사용 끝으로 바꾼다 — 같은 수행을 다시 완료하면 다시 지급된다")
        void releasesGrantKey() {
            UserExperience userExp = userExperience(4, 30, 430);
            givenUserExperience(userExp);
            givenGranted(grantedRow(USER_ID, 30, 0));
            givenReleased(1);

            cancel(KEY);

            verify(experienceHistoryRepository)
                    .releaseIdempotencyKey(HISTORY_ID, KEY, KEY + ":R" + HISTORY_ID);
            assertThat(userExp.getTotalExp()).isEqualTo(400);
            assertThat(savedHistory().getExpAmount()).isEqualTo(-30);
        }

        @Test
        @DisplayName("키가 없는 지급(이 기능 전의 지급 · 자동 종료)이어도 그대로 취소한다")
        void grantWithoutKey_stillCancels() {
            UserExperience userExp = userExperience(4, 30, 430);
            givenUserExperience(userExp);
            when(experienceHistoryRepository.findByIdempotencyKey(KEY))
                    .thenReturn(Optional.empty());

            cancel(KEY);

            verify(experienceHistoryRepository, never())
                    .releaseIdempotencyKey(anyLong(), anyString(), anyString());
            assertThat(userExp.getTotalExp()).isEqualTo(400);
        }

        @Test
        @DisplayName("키를 넘기지 않으면(null · 공백) 키를 찾지 않고 취소만 한다")
        void noKey_onlyCancels() {
            UserExperience userExp = userExperience(4, 30, 430);
            givenUserExperience(userExp);

            cancel(null);
            cancel(" ");

            verify(experienceHistoryRepository, never()).findByIdempotencyKey(anyString());
            // 첫 취소가 현재 레벨의 경험치 30 을 다 뺐다. 두 번째 취소는 뺄 것이 없어 누적 마이너스 경험치로 쌓인다
            assertThat(userExp.getTotalExp()).isEqualTo(400);
            assertThat(userExp.getExpDebt()).isEqualTo(30);
        }
    }
}
