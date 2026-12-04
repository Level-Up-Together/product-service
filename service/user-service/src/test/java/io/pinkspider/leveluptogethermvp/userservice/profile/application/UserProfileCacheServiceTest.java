package io.pinkspider.leveluptogethermvp.userservice.profile.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.TitleInfoDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserProfileCacheService 테스트")
class UserProfileCacheServiceTest {

    @Mock private UserRepository userRepository;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @InjectMocks private UserProfileCacheService userProfileCacheService;

    @Nested
    @DisplayName("getUserProfile 테스트")
    class GetUserProfileTest {

        @Test
        @DisplayName("모든 정보가 있는 경우 프로필 조회 성공")
        void shouldReturnFullProfileWhenAllDataExists() {
            // given
            String userId = "user-123";
            Users user =
                    Users.builder()
                            .nickname("테스트유저")
                            .picture("http://example.com/photo.jpg")
                            .build();
            setId(user, userId);

            TitleInfoDto titleInfo = new TitleInfoDto("전설적인 모험가", TitleRarity.LEGENDARY, "#FFD700");

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getUserLevel(userId)).thenReturn(15);
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(userId))
                    .thenReturn(titleInfo);

            // when
            UserProfileInfo result = userProfileCacheService.getUserProfile(userId);

            // then
            assertThat(result.userId()).isEqualTo(userId);
            assertThat(result.nickname()).isEqualTo("테스트유저");
            assertThat(result.picture()).isEqualTo("http://example.com/photo.jpg");
            assertThat(result.level()).isEqualTo(15);
            assertThat(result.titleName()).isEqualTo("전설적인 모험가");
            assertThat(result.titleRarity()).isEqualTo(TitleRarity.LEGENDARY);
        }

        @Test
        @DisplayName("사용자가 없는 경우 기본 프로필 반환")
        void shouldReturnDefaultProfileWhenUserNotFound() {
            // given
            String userId = "non-existent-user";
            when(userRepository.findById(userId)).thenReturn(Optional.empty());

            // when
            UserProfileInfo result = userProfileCacheService.getUserProfile(userId);

            // then
            assertThat(result.userId()).isEqualTo(userId);
            assertThat(result.nickname()).isEqualTo("사용자");
            assertThat(result.picture()).isNull();
            assertThat(result.level()).isEqualTo(1);
            assertThat(result.titleName()).isNull();
            assertThat(result.titleRarity()).isNull();
        }

        @Test
        @DisplayName("레벨 정보가 없는 경우 기본 레벨 1 반환")
        void shouldReturnDefaultLevelWhenNoExperience() {
            // given
            String userId = "user-new";
            Users user = Users.builder().nickname("신규유저").build();
            setId(user, userId);

            TitleInfoDto titleInfo = new TitleInfoDto(null, null, null);

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getUserLevel(userId)).thenReturn(1);
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(userId))
                    .thenReturn(titleInfo);

            // when
            UserProfileInfo result = userProfileCacheService.getUserProfile(userId);

            // then
            assertThat(result.level()).isEqualTo(1);
        }

        @Test
        @DisplayName("칭호가 없는 경우 null 반환")
        void shouldReturnNullTitleWhenNoTitle() {
            // given
            String userId = "user-no-title";
            Users user = Users.builder().nickname("칭호없는유저").build();
            setId(user, userId);

            TitleInfoDto titleInfo = new TitleInfoDto(null, null, null);

            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getUserLevel(userId)).thenReturn(5);
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(userId))
                    .thenReturn(titleInfo);

            // when
            UserProfileInfo result = userProfileCacheService.getUserProfile(userId);

            // then
            assertThat(result.titleName()).isNull();
            assertThat(result.titleRarity()).isNull();
        }
    }

    @Nested
    @DisplayName("evictUserProfileCache 테스트")
    class EvictUserProfileInfoTest {

        @Test
        @DisplayName("캐시 무효화 호출 성공")
        void shouldEvictCacheSuccessfully() {
            // given
            String userId = "user-123";

            // when & then - 예외 없이 호출 성공
            userProfileCacheService.evictUserProfileCache(userId);
        }
    }

    @Nested
    @DisplayName("LUT-904: 공개 국가")
    class PublicCountryTest {

        private Users userWithCountry(String userId, String code, boolean show) {
            Users user = Users.builder().nickname("닉").build();
            setId(user, userId);
            user.updateCountry(code, show);
            return user;
        }

        @Test
        @DisplayName("프로필에는 표시를 켠 경우에만 국가가 담긴다")
        void profileCarriesOnlyShownCountry() {
            when(userRepository.findById("shown"))
                    .thenReturn(Optional.of(userWithCountry("shown", "KR", true)));
            when(userRepository.findById("hidden"))
                    .thenReturn(Optional.of(userWithCountry("hidden", "KR", false)));
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(
                            org.mockito.ArgumentMatchers.anyString()))
                    .thenReturn(new TitleInfoDto(null, null, null));

            assertThat(userProfileCacheService.getUserProfile("shown").countryCode())
                    .isEqualTo("KR");
            assertThat(userProfileCacheService.getUserProfile("hidden").countryCode()).isNull();
        }

        @Test
        @DisplayName("getPublicCountryCode: 켠 유저는 코드, 끈 유저·없는 유저는 null")
        void publicCountryCode() {
            when(userRepository.findById("shown"))
                    .thenReturn(Optional.of(userWithCountry("shown", "JP", true)));
            when(userRepository.findById("hidden"))
                    .thenReturn(Optional.of(userWithCountry("hidden", "JP", false)));
            when(userRepository.findById("none")).thenReturn(Optional.empty());

            assertThat(userProfileCacheService.getPublicCountryCode("shown")).isEqualTo("JP");
            assertThat(userProfileCacheService.getPublicCountryCode("hidden")).isNull();
            assertThat(userProfileCacheService.getPublicCountryCode("none")).isNull();
        }
    }
}
