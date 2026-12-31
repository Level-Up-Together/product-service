package io.pinkspider.leveluptogethermvp.userservice.preference.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.userservice.core.converter.LongListConverter;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceRequest;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceResponse;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.entity.UserUiPreference;
import io.pinkspider.leveluptogethermvp.userservice.preference.infrastructure.UserUiPreferenceRepository;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserUiPreferenceServiceTest {

    private static final String TEST_USER_ID = "test-user-123";

    @Mock private UserUiPreferenceRepository preferenceRepository;

    @Mock private MissionCategoryService missionCategoryService;

    @InjectMocks private UserUiPreferenceService preferenceService;

    @Test
    @DisplayName("저장된 설정이 없으면 기본값(펼침)으로 응답하고 행을 만들지 않는다")
    void getPreferences_noRow_returnsDefaults() {
        // given
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

        // when
        UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

        // then
        assertThat(response.missionCompletedSectionCollapsed()).isFalse();
        verify(preferenceRepository, never()).save(any());
    }

    @Test
    @DisplayName("저장된 설정이 있으면 그 값으로 응답한다")
    void getPreferences_existingRow() {
        // given
        UserUiPreference preference =
                UserUiPreference.builder()
                        .userId(TEST_USER_ID)
                        .missionCompletedSectionCollapsed(true)
                        .build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        // when
        UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

        // then
        assertThat(response.missionCompletedSectionCollapsed()).isTrue();
    }

    @Test
    @DisplayName("설정이 없던 유저의 업데이트는 기본 행을 만든 뒤 값을 적용한다")
    void updatePreferences_createsRowThenApplies() {
        // given
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
        when(preferenceRepository.save(any(UserUiPreference.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder().missionCompletedSectionCollapsed(true).build();

        // when
        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        // then
        assertThat(response.missionCompletedSectionCollapsed()).isTrue();
        verify(preferenceRepository).save(any(UserUiPreference.class));
    }

    @Test
    @DisplayName("null 필드는 기존 값을 변경하지 않는다 (부분 업데이트)")
    void updatePreferences_nullFieldKeepsExistingValue() {
        // given
        UserUiPreference preference =
                UserUiPreference.builder()
                        .userId(TEST_USER_ID)
                        .missionCompletedSectionCollapsed(true)
                        .build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        UserUiPreferenceRequest request = UserUiPreferenceRequest.builder().build();

        // when
        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        // then
        assertThat(response.missionCompletedSectionCollapsed()).isTrue();
        verify(preferenceRepository, never()).save(any());
    }

    @Test
    @DisplayName("접기 해제(false)도 저장된다")
    void updatePreferences_falseIsApplied() {
        // given
        UserUiPreference preference =
                UserUiPreference.builder()
                        .userId(TEST_USER_ID)
                        .missionCompletedSectionCollapsed(true)
                        .build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder().missionCompletedSectionCollapsed(false).build();

        // when
        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        // then
        assertThat(response.missionCompletedSectionCollapsed()).isFalse();
        assertThat(preference.getMissionCompletedSectionCollapsed()).isFalse();
    }

    // ===== LUT-548: 홈 피드 카테고리 필터 =====

    private static MissionCategoryResponse category(long id) {
        return MissionCategoryResponse.builder().id(id).name("c" + id).build();
    }

    @Test
    @DisplayName("저장된 설정이 없으면 홈 카테고리 필터는 빈 배열(전체)이다")
    void getPreferences_noRow_emptyCategoryIds() {
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

        UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

        assertThat(response.homeFeedCategoryIds()).isEmpty();
    }

    @Test
    @DisplayName("저장된 홈 카테고리 필터를 순서대로 응답한다")
    void getPreferences_returnsStoredCategoryIds() {
        UserUiPreference preference =
                UserUiPreference.builder()
                        .userId(TEST_USER_ID)
                        .homeFeedCategoryIds(List.of(7L, 3L))
                        .build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

        assertThat(response.homeFeedCategoryIds()).containsExactly(7L, 3L);
    }

    @Test
    @DisplayName("존재하지 않는 카테고리 ID 는 400 없이 걸러내고 나머지를 순서·중복 제거해 저장한다")
    void updatePreferences_filtersUnknownCategoryIds() {
        UserUiPreference preference = UserUiPreference.builder().userId(TEST_USER_ID).build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));
        when(missionCategoryService.getCategoriesByIds(List.of(7L, 999L, 3L)))
                .thenReturn(List.of(category(3L), category(7L)));

        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder()
                        .homeFeedCategoryIds(List.of(7L, 999L, 7L, 3L))
                        .build();

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        assertThat(response.homeFeedCategoryIds()).containsExactly(7L, 3L);
        assertThat(preference.getHomeFeedCategoryIds()).containsExactly(7L, 3L);
        // 다른 필드는 건드리지 않는다
        assertThat(response.missionCompletedSectionCollapsed()).isFalse();
    }

    @Test
    @DisplayName("빈 배열은 '전체'(필터 해제)로 저장하고 카테고리 조회를 하지 않는다")
    void updatePreferences_emptyArrayClearsFilter() {
        UserUiPreference preference =
                UserUiPreference.builder()
                        .userId(TEST_USER_ID)
                        .homeFeedCategoryIds(List.of(7L, 3L))
                        .build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder().homeFeedCategoryIds(List.of()).build();

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        assertThat(response.homeFeedCategoryIds()).isEmpty();
        assertThat(preference.getHomeFeedCategoryIds()).isEmpty();
        verify(missionCategoryService, never()).getCategoriesByIds(anyList());
    }

    @Test
    @DisplayName("홈 카테고리 필터가 null 이면 기존 값을 유지한다 (부분 업데이트)")
    void updatePreferences_nullCategoryIdsKeepsExisting() {
        UserUiPreference preference =
                UserUiPreference.builder()
                        .userId(TEST_USER_ID)
                        .homeFeedCategoryIds(List.of(7L))
                        .build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder().missionCompletedSectionCollapsed(true).build();

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        assertThat(response.homeFeedCategoryIds()).containsExactly(7L);
        assertThat(response.missionCompletedSectionCollapsed()).isTrue();
        verify(missionCategoryService, never()).getCategoriesByIds(anyList());
    }

    @Test
    @DisplayName("카테고리 조회가 실패하면 검증 없이 요청값(중복 제거)을 저장한다 — 메타 DB 장애에 저장이 끌려가지 않음")
    void updatePreferences_categoryLookupFails_savesRequested() {
        UserUiPreference preference = UserUiPreference.builder().userId(TEST_USER_ID).build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));
        when(missionCategoryService.getCategoriesByIds(anyList()))
                .thenThrow(new RuntimeException("meta db down"));

        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder().homeFeedCategoryIds(List.of(5L, 5L, 9L)).build();

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        assertThat(response.homeFeedCategoryIds()).containsExactly(5L, 9L);
    }

    @Test
    @DisplayName("모두 존재하지 않는 ID 면 빈 배열(전체)로 저장된다")
    void updatePreferences_allUnknown_becomesEmpty() {
        UserUiPreference preference =
                UserUiPreference.builder()
                        .userId(TEST_USER_ID)
                        .homeFeedCategoryIds(List.of(1L))
                        .build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));
        when(missionCategoryService.getCategoriesByIds(List.of(999L))).thenReturn(List.of());

        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder().homeFeedCategoryIds(List.of(999L)).build();

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(TEST_USER_ID, request);

        assertThat(response.homeFeedCategoryIds()).isEmpty();
    }

    @Test
    @DisplayName("LUT-632: 탑 자동 착석 설정·첫 안내 확인을 부분 업데이트하고, 저장값이 없으면 기본값(켬·미확인)으로 응답한다")
    void updatePreferences_towerAutoSeat() {
        UserUiPreference preference = UserUiPreference.createDefault(TEST_USER_ID);
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));
        assertThat(preferenceService.getPreferences(TEST_USER_ID).towerAutoSeat()).isTrue();
        assertThat(preferenceService.getPreferences(TEST_USER_ID).towerAutoSeatNoticeSeen())
                .isFalse();

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(
                        TEST_USER_ID,
                        UserUiPreferenceRequest.builder()
                                .towerAutoSeat(false)
                                .towerAutoSeatNoticeSeen(true)
                                .build());

        assertThat(response.towerAutoSeat()).isFalse();
        assertThat(response.towerAutoSeatNoticeSeen()).isTrue();
        assertThat(preference.getTowerAutoSeat()).isFalse();
        // null 필드는 유지
        preferenceService.updatePreferences(
                TEST_USER_ID, UserUiPreferenceRequest.builder().build());
        assertThat(preference.getTowerAutoSeat()).isFalse();
        assertThat(preference.getTowerAutoSeatNoticeSeen()).isTrue();

        when(preferenceRepository.findByUserId("nobody")).thenReturn(Optional.empty());
        assertThat(preferenceService.getPreferences("nobody").towerAutoSeat()).isTrue();
    }

    @Test
    @DisplayName(
            "LUT-877: 접어 둔 길드 묶음 — 통째로 바꾸고, null 은 그대로, 빈 배열은 모두 펼침 · null·0 이하·중복은 빼고 50개까지 · 저장값이"
                    + " 없으면 빈 목록")
    void updatePreferences_missionCollapsedGuildIds() {
        UserUiPreference preference = UserUiPreference.createDefault(TEST_USER_ID);
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));
        assertThat(preferenceService.getPreferences(TEST_USER_ID).missionCollapsedGuildIds())
                .isEmpty();

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(
                        TEST_USER_ID,
                        UserUiPreferenceRequest.builder()
                                .missionCollapsedGuildIds(
                                        java.util.Arrays.asList(30L, null, 12L, 30L, 0L, -4L))
                                .build());
        assertThat(response.missionCollapsedGuildIds()).containsExactly(30L, 12L);
        assertThat(preference.getMissionCollapsedGuildIds()).containsExactly(30L, 12L);

        // null 필드는 유지 — 다른 설정만 바꿔도 접힘 상태는 그대로
        preferenceService.updatePreferences(
                TEST_USER_ID,
                UserUiPreferenceRequest.builder().missionCompletedSectionCollapsed(true).build());
        assertThat(preference.getMissionCollapsedGuildIds()).containsExactly(30L, 12L);

        // 상한 50개
        java.util.List<Long> many = java.util.stream.LongStream.rangeClosed(1, 80).boxed().toList();
        assertThat(
                        preferenceService
                                .updatePreferences(
                                        TEST_USER_ID,
                                        UserUiPreferenceRequest.builder()
                                                .missionCollapsedGuildIds(many)
                                                .build())
                                .missionCollapsedGuildIds())
                .hasSize(UserUiPreferenceService.MAX_COLLAPSED_GUILDS)
                .startsWith(1L, 2L)
                .endsWith(50L);

        // 빈 배열 = 모두 펼침
        assertThat(
                        preferenceService
                                .updatePreferences(
                                        TEST_USER_ID,
                                        UserUiPreferenceRequest.builder()
                                                .missionCollapsedGuildIds(java.util.List.of())
                                                .build())
                                .missionCollapsedGuildIds())
                .isEmpty();

        when(preferenceRepository.findByUserId("nobody")).thenReturn(Optional.empty());
        assertThat(preferenceService.getPreferences("nobody").missionCollapsedGuildIds()).isEmpty();
    }

    // ===== LUT-893: 자동 번역 =====

    @Test
    @DisplayName("LUT-893: 저장된 설정이 없으면 자동 번역은 켬(true)으로 응답하고 행을 만들지 않는다")
    void getPreferences_noRow_autoTranslateDefaultsTrue() {
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

        UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

        assertThat(response.autoTranslate()).isTrue();
        verify(preferenceRepository, never()).save(any());
    }

    @Test
    @DisplayName("LUT-893: 행은 있지만 자동 번역을 저장한 적 없는 유저(기본 행)도 켬(true)이다")
    void getPreferences_defaultRow_autoTranslateTrue() {
        when(preferenceRepository.findByUserId(TEST_USER_ID))
                .thenReturn(Optional.of(UserUiPreference.createDefault(TEST_USER_ID)));

        assertThat(preferenceService.getPreferences(TEST_USER_ID).autoTranslate()).isTrue();
    }

    @Test
    @DisplayName("LUT-893: 자동 번역 끄기(false)를 저장하고, 조회도 꺼진 값으로 응답한다")
    void updatePreferences_autoTranslateFalseIsSaved() {
        UserUiPreference preference = UserUiPreference.createDefault(TEST_USER_ID);
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(
                        TEST_USER_ID,
                        UserUiPreferenceRequest.builder().autoTranslate(false).build());

        assertThat(response.autoTranslate()).isFalse();
        assertThat(preference.getAutoTranslate()).isFalse();
        assertThat(preferenceService.getPreferences(TEST_USER_ID).autoTranslate()).isFalse();
        // 다른 필드는 건드리지 않는다
        assertThat(preference.getTowerAutoSeat()).isTrue();
        assertThat(preference.getMissionCompletedSectionCollapsed()).isFalse();

        // 다시 켜기
        assertThat(
                        preferenceService
                                .updatePreferences(
                                        TEST_USER_ID,
                                        UserUiPreferenceRequest.builder()
                                                .autoTranslate(true)
                                                .build())
                                .autoTranslate())
                .isTrue();
    }

    @Test
    @DisplayName("LUT-893: 자동 번역 필드가 없으면(null) 기존 값을 유지한다 (부분 업데이트)")
    void updatePreferences_nullAutoTranslateKeepsExisting() {
        UserUiPreference preference =
                UserUiPreference.builder().userId(TEST_USER_ID).autoTranslate(false).build();
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(preference));

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(
                        TEST_USER_ID,
                        UserUiPreferenceRequest.builder()
                                .missionCompletedSectionCollapsed(true)
                                .build());

        assertThat(response.autoTranslate()).isFalse();
        assertThat(preference.getAutoTranslate()).isFalse();
        assertThat(response.missionCompletedSectionCollapsed()).isTrue();
    }

    @Test
    @DisplayName("LUT-893: 설정이 없던 유저가 자동 번역만 끄면 기본 행을 만든 뒤 꺼진 값으로 저장한다")
    void updatePreferences_noRow_autoTranslateFalseCreatesRow() {
        when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
        when(preferenceRepository.save(any(UserUiPreference.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserUiPreferenceResponse response =
                preferenceService.updatePreferences(
                        TEST_USER_ID,
                        UserUiPreferenceRequest.builder().autoTranslate(false).build());

        assertThat(response.autoTranslate()).isFalse();
        assertThat(response.towerAutoSeat()).isTrue();
        verify(preferenceRepository).save(any(UserUiPreference.class));
    }

    @Test
    @DisplayName("LUT-893: 응답의 자동 번역이 null 이면 켬(true)으로 채운다 — 호환 생성자도 켬")
    void response_nullAutoTranslateDefaultsTrue() {
        assertThat(
                        new UserUiPreferenceResponse(false, List.of(), true, false, List.of(), null)
                                .autoTranslate())
                .isTrue();
        assertThat(
                        new UserUiPreferenceResponse(false, List.of(), true, false, List.of())
                                .autoTranslate())
                .isTrue();
        assertThat(UserUiPreferenceResponse.defaults().autoTranslate()).isTrue();
    }

    @Nested
    @DisplayName("레벨업 구독 권유 기록 (나중에 횟수 · 마지막 자동 이동 시각 · 권유한 레벨)")
    class SubscriptionOffer {

        private static final LocalDateTime AUTO_AT = LocalDateTime.of(2026, 12, 18, 1, 23, 45);

        private UserUiPreference existing(UserUiPreference preference) {
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            return preference;
        }

        private UserUiPreferenceResponse update(UserUiPreferenceRequest request) {
            return preferenceService.updatePreferences(TEST_USER_ID, request);
        }

        @Test
        @DisplayName("저장된 설정이 없으면 0 · 없음 · 빈 목록으로 응답하고 행을 만들지 않는다")
        void get_noRow_defaults() {
            when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

            assertThat(response.subscriptionOfferDismissCount()).isZero();
            assertThat(response.subscriptionOfferLastAutoAt()).isNull();
            assertThat(response.subscriptionOfferShownLevels()).isEmpty();
            verify(preferenceRepository, never()).save(any());
        }

        @Test
        @DisplayName("행은 있지만 권유 기록을 남긴 적 없는 유저(기본 행)도 0 · 없음 · 빈 목록이다")
        void get_defaultRow_defaults() {
            existing(UserUiPreference.createDefault(TEST_USER_ID));

            UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

            assertThat(response.subscriptionOfferDismissCount()).isZero();
            assertThat(response.subscriptionOfferLastAutoAt()).isNull();
            assertThat(response.subscriptionOfferShownLevels()).isEmpty();
        }

        @Test
        @DisplayName("저장된 권유 기록을 그대로 응답한다")
        void get_existingValues() {
            existing(
                    UserUiPreference.builder()
                            .userId(TEST_USER_ID)
                            .subscriptionOfferDismissCount(2)
                            .subscriptionOfferLastAutoAt(AUTO_AT)
                            .subscriptionOfferShownLevels(List.of(2L, 10L))
                            .build());

            UserUiPreferenceResponse response = preferenceService.getPreferences(TEST_USER_ID);

            assertThat(response.subscriptionOfferDismissCount()).isEqualTo(2);
            assertThat(response.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
            assertThat(response.subscriptionOfferShownLevels()).containsExactly(2L, 10L);
        }

        @Test
        @DisplayName("자동 이동 기록(권유한 레벨 + 시각)만 보내면 횟수와 다른 설정은 그대로다")
        void update_shownLevelsAndAutoAt_keepsOthers() {
            UserUiPreference preference =
                    existing(
                            UserUiPreference.builder()
                                    .userId(TEST_USER_ID)
                                    .autoTranslate(false)
                                    .subscriptionOfferDismissCount(1)
                                    .build());

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferShownLevels(List.of(2L))
                                    .subscriptionOfferLastAutoAt(AUTO_AT)
                                    .build());

            assertThat(response.subscriptionOfferShownLevels()).containsExactly(2L);
            assertThat(response.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
            assertThat(response.subscriptionOfferDismissCount()).isEqualTo(1);
            assertThat(response.autoTranslate()).isFalse();
            assertThat(preference.getSubscriptionOfferShownLevels()).containsExactly(2L);
            assertThat(preference.getSubscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
        }

        @Test
        @DisplayName("버튼만 보인 기록(권유한 레벨만)은 목록을 통째로 바꾸고 시각·횟수는 그대로다")
        void update_shownLevelsOnly_replacesWholeList() {
            existing(
                    UserUiPreference.builder()
                            .userId(TEST_USER_ID)
                            .subscriptionOfferDismissCount(1)
                            .subscriptionOfferLastAutoAt(AUTO_AT)
                            .subscriptionOfferShownLevels(List.of(2L, 10L, 30L))
                            .build());

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferShownLevels(List.of(2L, 10L, 20L))
                                    .build());

            // 합치지 않는다 — 보낸 목록이 그대로 저장된다(30 은 사라진다)
            assertThat(response.subscriptionOfferShownLevels()).containsExactly(2L, 10L, 20L);
            assertThat(response.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
            assertThat(response.subscriptionOfferDismissCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("\"나중에\" 횟수만 보내면 보낸 값으로 바꾸고 레벨·시각은 그대로다")
        void update_dismissCountOnly() {
            existing(
                    UserUiPreference.builder()
                            .userId(TEST_USER_ID)
                            .subscriptionOfferLastAutoAt(AUTO_AT)
                            .subscriptionOfferShownLevels(List.of(2L))
                            .build());

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferDismissCount(1L)
                                    .build());

            assertThat(response.subscriptionOfferDismissCount()).isEqualTo(1);
            assertThat(response.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
            assertThat(response.subscriptionOfferShownLevels()).containsExactly(2L);
        }

        @Test
        @DisplayName("횟수는 더하지 않고 보낸 값으로 바꾼다 — 더 작은 값도, 0 도 저장된다")
        void update_dismissCount_replacesNotAccumulates() {
            UserUiPreference preference =
                    existing(
                            UserUiPreference.builder()
                                    .userId(TEST_USER_ID)
                                    .subscriptionOfferDismissCount(5)
                                    .build());

            assertThat(
                            update(
                                            UserUiPreferenceRequest.builder()
                                                    .subscriptionOfferDismissCount(3L)
                                                    .build())
                                    .subscriptionOfferDismissCount())
                    .isEqualTo(3);
            assertThat(
                            update(
                                            UserUiPreferenceRequest.builder()
                                                    .subscriptionOfferDismissCount(0L)
                                                    .build())
                                    .subscriptionOfferDismissCount())
                    .isZero();
            assertThat(preference.getSubscriptionOfferDismissCount()).isZero();
        }

        @Test
        @DisplayName("범위 밖 횟수는 거절하지 않고 맞춘다 — 음수는 0, 상한 초과는 상한")
        void update_dismissCount_clamped() {
            existing(UserUiPreference.createDefault(TEST_USER_ID));
            int max = UserUiPreferenceService.MAX_SUBSCRIPTION_OFFER_DISMISS_COUNT;

            assertThat(
                            update(
                                            UserUiPreferenceRequest.builder()
                                                    .subscriptionOfferDismissCount(-3L)
                                                    .build())
                                    .subscriptionOfferDismissCount())
                    .isZero();
            assertThat(
                            update(
                                            UserUiPreferenceRequest.builder()
                                                    .subscriptionOfferDismissCount((long) max)
                                                    .build())
                                    .subscriptionOfferDismissCount())
                    .isEqualTo(max);
            assertThat(
                            update(
                                            UserUiPreferenceRequest.builder()
                                                    .subscriptionOfferDismissCount(Long.MAX_VALUE)
                                                    .build())
                                    .subscriptionOfferDismissCount())
                    .isEqualTo(max);
        }

        @Test
        @DisplayName("세 필드를 보내지 않으면(null) 저장된 권유 기록을 건드리지 않는다 — 구앱·구웹의 요청")
        void update_withoutOfferFields_keepsExisting() {
            UserUiPreference preference =
                    existing(
                            UserUiPreference.builder()
                                    .userId(TEST_USER_ID)
                                    .subscriptionOfferDismissCount(2)
                                    .subscriptionOfferLastAutoAt(AUTO_AT)
                                    .subscriptionOfferShownLevels(List.of(2L, 10L))
                                    .build());

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .missionCompletedSectionCollapsed(true)
                                    .build());

            assertThat(response.missionCompletedSectionCollapsed()).isTrue();
            assertThat(response.subscriptionOfferDismissCount()).isEqualTo(2);
            assertThat(response.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
            assertThat(response.subscriptionOfferShownLevels()).containsExactly(2L, 10L);
            assertThat(preference.getSubscriptionOfferShownLevels()).containsExactly(2L, 10L);
        }

        @Test
        @DisplayName("시각은 초 아래를 버리고 저장한다")
        void update_autoAt_truncatedToSeconds() {
            existing(UserUiPreference.createDefault(TEST_USER_ID));

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferLastAutoAt(AUTO_AT.plusNanos(987_654_321))
                                    .build());

            assertThat(response.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
        }

        @Test
        @DisplayName("레벨 목록은 null·0 이하·상한 초과·중복을 빼고 오름차순으로 저장한다")
        void update_shownLevels_sanitized() {
            UserUiPreference preference = existing(UserUiPreference.createDefault(TEST_USER_ID));
            long tooBig = UserUiPreferenceService.MAX_SUBSCRIPTION_OFFER_LEVEL + 1;

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferShownLevels(
                                            Arrays.asList(
                                                    20L,
                                                    2L,
                                                    null,
                                                    0L,
                                                    -10L,
                                                    10L,
                                                    2L,
                                                    tooBig,
                                                    UserUiPreferenceService
                                                            .MAX_SUBSCRIPTION_OFFER_LEVEL))
                                    .build());

            assertThat(response.subscriptionOfferShownLevels())
                    .containsExactly(
                            2L, 10L, 20L, UserUiPreferenceService.MAX_SUBSCRIPTION_OFFER_LEVEL);
            assertThat(preference.getSubscriptionOfferShownLevels())
                    .containsExactly(
                            2L, 10L, 20L, UserUiPreferenceService.MAX_SUBSCRIPTION_OFFER_LEVEL);
        }

        @Test
        @DisplayName("빈 배열은 권유한 레벨을 모두 지운다")
        void update_shownLevels_emptyClears() {
            existing(
                    UserUiPreference.builder()
                            .userId(TEST_USER_ID)
                            .subscriptionOfferShownLevels(List.of(2L, 10L))
                            .build());

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferShownLevels(List.of())
                                    .build());

            assertThat(response.subscriptionOfferShownLevels()).isEmpty();
        }

        @Test
        @DisplayName("상한 개수까지는 그대로 두고, 넘으면 거절하지 않고 높은 레벨 쪽을 남긴다 — 컬럼 길이 안에 들어간다")
        void update_shownLevels_overLimit_keepsHighest() {
            existing(UserUiPreference.createDefault(TEST_USER_ID));
            int max = UserUiPreferenceService.MAX_SUBSCRIPTION_OFFER_LEVELS;
            long top = UserUiPreferenceService.MAX_SUBSCRIPTION_OFFER_LEVEL;
            // 다섯 자리 레벨로 꽉 채운 목록 — 저장 문자열이 가장 길어지는 경우
            List<Long> exactlyMax = LongStream.rangeClosed(top - max + 1, top).boxed().toList();
            List<Long> overMax = LongStream.rangeClosed(top - max - 4, top).boxed().toList();

            UserUiPreferenceResponse kept =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferShownLevels(exactlyMax)
                                    .build());
            UserUiPreferenceResponse trimmed =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferShownLevels(overMax)
                                    .build());

            assertThat(kept.subscriptionOfferShownLevels()).containsExactlyElementsOf(exactlyMax);
            assertThat(trimmed.subscriptionOfferShownLevels())
                    .hasSize(max)
                    .containsExactlyElementsOf(exactlyMax);
            String stored =
                    new LongListConverter()
                            .convertToDatabaseColumn(trimmed.subscriptionOfferShownLevels());
            assertThat(stored.length()).isLessThanOrEqualTo(2000);
        }

        @Test
        @DisplayName("설정이 없던 유저가 권유 기록만 보내도 기본 행을 만든 뒤 저장한다 — 다른 설정은 기본값")
        void update_noRow_createsRow() {
            when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(preferenceRepository.save(any(UserUiPreference.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            UserUiPreferenceResponse response =
                    update(
                            UserUiPreferenceRequest.builder()
                                    .subscriptionOfferShownLevels(List.of(2L))
                                    .subscriptionOfferLastAutoAt(AUTO_AT)
                                    .build());

            assertThat(response.subscriptionOfferShownLevels()).containsExactly(2L);
            assertThat(response.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
            assertThat(response.subscriptionOfferDismissCount()).isZero();
            assertThat(response.autoTranslate()).isTrue();
            assertThat(response.towerAutoSeat()).isTrue();
            verify(preferenceRepository).save(any(UserUiPreference.class));
        }

        @Test
        @DisplayName("응답의 횟수·레벨 목록이 null 이면 0 · 빈 목록으로 채운다 — 예전 생성자로 만든 응답도 같다")
        void response_nullsDefault() {
            UserUiPreferenceResponse nulls =
                    new UserUiPreferenceResponse(
                            false, List.of(), true, false, List.of(), true, null, null, null);
            UserUiPreferenceResponse legacy =
                    new UserUiPreferenceResponse(false, List.of(), true, false, List.of(), true);

            for (UserUiPreferenceResponse response : List.of(nulls, legacy)) {
                assertThat(response.subscriptionOfferDismissCount()).isZero();
                assertThat(response.subscriptionOfferLastAutoAt()).isNull();
                assertThat(response.subscriptionOfferShownLevels()).isEmpty();
            }
            // 더 예전 생성자들도 자동 번역 켬 + 권유 기록 없음
            assertThat(new UserUiPreferenceResponse(true).subscriptionOfferShownLevels()).isEmpty();
            assertThat(new UserUiPreferenceResponse(true).autoTranslate()).isTrue();
        }
    }
}
