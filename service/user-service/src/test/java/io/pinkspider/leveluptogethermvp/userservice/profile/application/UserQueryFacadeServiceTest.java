package io.pinkspider.leveluptogethermvp.userservice.profile.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.userservice.core.application.UserExistsCacheService;
import io.pinkspider.leveluptogethermvp.userservice.friend.application.FriendCacheService;
import io.pinkspider.leveluptogethermvp.userservice.friend.application.FriendService;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserQueryFacadeService 테스트 (LUT-529 배치 타임존)")
class UserQueryFacadeServiceTest {

    @Mock private UserProfileCacheService userProfileCacheService;
    @Mock private UserExistsCacheService userExistsCacheService;
    @Mock private FriendCacheService friendCacheService;
    @Mock private FriendService friendService;
    @Mock private UserRepository userRepository;

    @Mock
    private io.pinkspider.leveluptogethermvp.userservice.preference.infrastructure
                    .UserUiPreferenceRepository
            userUiPreferenceRepository;

    @InjectMocks private UserQueryFacadeService facadeService;

    @Test
    @DisplayName("조회된 유저는 저장된 타임존, 조회 안 된 유저는 Asia/Seoul 기본값으로 채운다")
    void getPreferredTimezones_fillsDefaults() {
        when(userRepository.findPreferredTimezonesByIdIn(List.of("u1", "u2", "u3")))
                .thenReturn(
                        List.of(
                                new Object[] {"u1", "Asia/Tokyo"},
                                new Object[] {"u2", null})); // u2 값 null, u3 아예 없음

        Map<String, String> result = facadeService.getPreferredTimezones(List.of("u1", "u2", "u3"));

        assertThat(result)
                .containsEntry("u1", "Asia/Tokyo")
                .containsEntry("u2", "Asia/Seoul")
                .containsEntry("u3", "Asia/Seoul");
    }

    @Test
    @DisplayName("입력이 비면 빈 맵을 반환한다")
    void getPreferredTimezones_empty() {
        assertThat(facadeService.getPreferredTimezones(List.of())).isEmpty();
    }

    @Test
    @DisplayName("입력이 null 이면 빈 맵을 반환한다")
    void getPreferredTimezones_null() {
        assertThat(facadeService.getPreferredTimezones(null)).isEmpty();
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("LUT-543: 가입 시각 배치 조회 — 조회된 유저만 담고 createdAt 이 null 인 행은 뺀다")
    void getCreatedAts_mapsRows() {
        LocalDateTime t1 = LocalDateTime.of(2026, 7, 20, 20, 0);
        when(userRepository.findCreatedAtsByIdIn(List.of("u1", "u2", "u3")))
                .thenReturn(List.of(new Object[] {"u1", t1}, new Object[] {"u2", null}));

        Map<String, LocalDateTime> result = facadeService.getCreatedAts(List.of("u1", "u2", "u3"));

        assertThat(result).containsOnly(Map.entry("u1", t1));
    }

    @Test
    @DisplayName("LUT-543: 가입 시각 조회 — 입력이 비거나 null 이면 빈 맵, 저장소 호출 없음")
    void getCreatedAts_emptyOrNull() {
        assertThat(facadeService.getCreatedAts(List.of())).isEmpty();
        assertThat(facadeService.getCreatedAts(null)).isEmpty();
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("LUT-905: 공개 국가 묶음 조회 — null·중복을 빼고 한 번에 묻고, 나온 행(국기 켠 유저)만 담는다")
    void getPublicCountryCodes_mapsRows() {
        when(userRepository.findPublicCountryCodesByIdIn(List.of("u1", "u2")))
                .thenReturn(List.<Object[]>of(new Object[] {"u1", "KR"}));

        Map<String, String> result =
                facadeService.getPublicCountryCodes(
                        java.util.Arrays.asList("u1", null, "u2", "u1"));

        assertThat(result).containsExactly(Map.entry("u1", "KR"));
    }

    @Test
    @DisplayName("LUT-905: 공개 국가 묶음 조회 — 500명씩 나눠 묻는다")
    void getPublicCountryCodes_chunks() {
        List<String> ids = java.util.stream.IntStream.range(0, 501).mapToObj(i -> "u" + i).toList();
        when(userRepository.findPublicCountryCodesByIdIn(ids.subList(0, 500)))
                .thenReturn(List.<Object[]>of(new Object[] {"u0", "JP"}));
        when(userRepository.findPublicCountryCodesByIdIn(ids.subList(500, 501)))
                .thenReturn(List.<Object[]>of(new Object[] {"u500", "SA"}));

        Map<String, String> result = facadeService.getPublicCountryCodes(ids);

        assertThat(result).containsEntry("u0", "JP").containsEntry("u500", "SA").hasSize(2);
    }

    @Test
    @DisplayName("LUT-905: 공개 국가 묶음 조회 — 입력이 비거나 null·null 만이면 빈 맵, 저장소 호출 없음")
    void getPublicCountryCodes_emptyOrNull() {
        assertThat(facadeService.getPublicCountryCodes(List.of())).isEmpty();
        assertThat(facadeService.getPublicCountryCodes(null)).isEmpty();
        assertThat(facadeService.getPublicCountryCodes(java.util.Arrays.asList(null, null)))
                .isEmpty();
        verifyNoInteractions(userRepository);
    }

    @Nested
    @DisplayName("getActiveUserIds 테스트")
    class GetActiveUserIdsTest {

        @Test
        @DisplayName("입력이 null 이면 빈 목록을 반환한다")
        void nullInput_returnsEmpty() {
            assertThat(facadeService.getActiveUserIds(null)).isEmpty();
            verifyNoInteractions(userRepository);
        }

        @Test
        @DisplayName("입력이 비면 빈 목록을 반환한다")
        void emptyInput_returnsEmpty() {
            assertThat(facadeService.getActiveUserIds(List.of())).isEmpty();
            verifyNoInteractions(userRepository);
        }

        @Test
        @DisplayName("입력이 있으면 저장소에서 활성 유저만 걸러 반환한다")
        void nonEmptyInput_filtersActive() {
            when(userRepository.findActiveUserIds(List.of("u1", "u2"))).thenReturn(List.of("u1"));

            assertThat(facadeService.getActiveUserIds(List.of("u1", "u2"))).containsExactly("u1");
        }
    }

    @Nested
    @DisplayName("isNewUserToday 테스트")
    class IsNewUserTodayTest {

        private Users userCreatedAt(LocalDateTime createdAt) {
            Users user = Users.builder().nickname("n").email("e@test.com").build();
            TestReflectionUtils.setId(user, "u1");
            try {
                java.lang.reflect.Field field =
                        Users.class.getSuperclass().getDeclaredField("createdAt");
                field.setAccessible(true);
                field.set(user, createdAt);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return user;
        }

        @Test
        @DisplayName("오늘 가입한 유저는 true")
        void createdToday_true() {
            when(userRepository.findById("u1"))
                    .thenReturn(Optional.of(userCreatedAt(LocalDateTime.now())));

            assertThat(facadeService.isNewUserToday("u1")).isTrue();
        }

        @Test
        @DisplayName("어제 가입한 유저는 false")
        void createdYesterday_false() {
            when(userRepository.findById("u1"))
                    .thenReturn(Optional.of(userCreatedAt(LocalDateTime.now().minusDays(1))));

            assertThat(facadeService.isNewUserToday("u1")).isFalse();
        }

        @Test
        @DisplayName("createdAt 이 없으면 false")
        void createdAtNull_false() {
            when(userRepository.findById("u1")).thenReturn(Optional.of(userCreatedAt(null)));

            assertThat(facadeService.isNewUserToday("u1")).isFalse();
        }

        @Test
        @DisplayName("유저가 없으면 false")
        void userMissing_false() {
            when(userRepository.findById("u1")).thenReturn(Optional.empty());

            assertThat(facadeService.isNewUserToday("u1")).isFalse();
        }
    }

    @Nested
    @DisplayName("findUserIdsByNicknameContaining 테스트 (LUT-328)")
    class FindUserIdsByNicknameContainingTest {

        @Test
        @DisplayName("키워드가 null 이면 조회 없이 빈 목록")
        void nullKeyword_empty() {
            assertThat(facadeService.findUserIdsByNicknameContaining(null)).isEmpty();
            verifyNoInteractions(userRepository);
        }

        @Test
        @DisplayName("키워드가 공백이면 조회 없이 빈 목록")
        void blankKeyword_empty() {
            assertThat(facadeService.findUserIdsByNicknameContaining("   ")).isEmpty();
            verifyNoInteractions(userRepository);
        }

        @Test
        @DisplayName("키워드를 trim 하고 상한 200 으로 조회한다")
        void keyword_trimmedAndLimited() {
            when(userRepository.findIdsByNicknameContaining("rumi", PageRequest.of(0, 200)))
                    .thenReturn(List.of("u1"));

            assertThat(facadeService.findUserIdsByNicknameContaining("  rumi "))
                    .containsExactly("u1");
        }
    }

    @Test
    @DisplayName("LUT-632: 탑 자동 착석 — 저장값 없음·켬은 true, 끔만 false")
    void isTowerAutoSeatEnabled() {
        org.mockito.Mockito.when(userUiPreferenceRepository.findByUserId("none"))
                .thenReturn(java.util.Optional.empty());
        org.mockito.Mockito.when(userUiPreferenceRepository.findByUserId("on"))
                .thenReturn(
                        java.util.Optional.of(
                                io.pinkspider.leveluptogethermvp.userservice.preference.domain
                                        .entity.UserUiPreference.createDefault("on")));
        org.mockito.Mockito.when(userUiPreferenceRepository.findByUserId("off"))
                .thenReturn(
                        java.util.Optional.of(
                                io.pinkspider.leveluptogethermvp.userservice.preference.domain
                                        .entity.UserUiPreference.builder()
                                        .userId("off")
                                        .towerAutoSeat(false)
                                        .build()));

        org.assertj.core.api.Assertions.assertThat(facadeService.isTowerAutoSeatEnabled("none"))
                .isTrue();
        org.assertj.core.api.Assertions.assertThat(facadeService.isTowerAutoSeatEnabled("on"))
                .isTrue();
        org.assertj.core.api.Assertions.assertThat(facadeService.isTowerAutoSeatEnabled("off"))
                .isFalse();
    }

    @Test
    @DisplayName("LUT-904: getPublicCountryCode 는 프로필 캐시 서비스의 users 한 행 조회에 맡긴다")
    void getPublicCountryCode_delegates() {
        org.mockito.Mockito.when(userProfileCacheService.getPublicCountryCode("u1"))
                .thenReturn("KR");

        org.assertj.core.api.Assertions.assertThat(facadeService.getPublicCountryCode("u1"))
                .isEqualTo("KR");
    }
}
