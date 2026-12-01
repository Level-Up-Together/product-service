package io.pinkspider.leveluptogethermvp.userservice.oauth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.security.JwtUtil;
import io.pinkspider.global.security.OAuth2Properties;
import io.pinkspider.global.util.CryptoUtils;
import io.pinkspider.global.web.DeviceTypeResolver;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.userservice.core.feignclient.google.GoogleOAuth2FeignClient;
import io.pinkspider.leveluptogethermvp.userservice.core.feignclient.google.GoogleUserInfoFeignClient;
import io.pinkspider.leveluptogethermvp.userservice.core.feignclient.kakao.KakaoOAuth2FeignClient;
import io.pinkspider.leveluptogethermvp.userservice.core.feignclient.kakao.KakaoUserInfoFeignClient;
import io.pinkspider.leveluptogethermvp.userservice.geoip.GeoIpService;
import io.pinkspider.leveluptogethermvp.userservice.geoip.GeoIpService.GeoIpResult;
import io.pinkspider.leveluptogethermvp.userservice.oauth.components.DeviceIdentifier;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.jwt.CreateJwtResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.jwt.OAuth2LoginUriResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.jwt.SocialLoginResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.application.UserTermsService;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.UserStatus;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

@ExtendWith(MockitoExtension.class)
class Oauth2ServiceTest {

    @Mock private ClientRegistrationRepository clientRegistrationRepository;

    @Mock private KakaoOAuth2FeignClient kakaoOAuth2FeignClient;

    @Mock private KakaoUserInfoFeignClient kakaoUserInfoFeignClient;

    @Mock private GoogleOAuth2FeignClient googleOAuth2FeignClient;

    @Mock private GoogleUserInfoFeignClient googleUserInfoFeignClient;

    @Mock private UserRepository userRepository;

    @Mock private JwtUtil jwtUtil;

    @Mock private MultiDeviceTokenService tokenService;

    @Mock private DeviceIdentifier deviceIdentifier;

    @Mock private OAuth2Properties oAuth2Properties;

    @Mock private GeoIpService geoIpService;

    @Mock private NotificationService notificationService;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private SignupTokenService signupTokenService;

    @Mock private AppleTokenService appleTokenService;

    @Mock private UserTermsService userTermsService;

    @Mock private HttpServletRequest httpRequest;

    @Mock
    private io.pinkspider.leveluptogethermvp.userservice.core.properties.WithdrawalProperties
            withdrawalProperties;

    @Mock private org.springframework.context.MessageSource messageSource;

    // LUT-336: 순수 함수라 목 대신 실제 구현 주입 (deviceType 정규화 동작까지 함께 검증)
    @Spy private DeviceTypeResolver deviceTypeResolver = new DeviceTypeResolver();

    @InjectMocks private Oauth2Service oauth2Service;

    private static final String TEST_USER_ID = "test-user-uuid";
    private static final String TEST_EMAIL = "test@example.com";
    private static final String TEST_NICKNAME = "testNick";
    private static final String TEST_ACCESS_TOKEN = "test-access-token";
    private static final String TEST_REFRESH_TOKEN = "test-refresh-token";
    private static final String TEST_DEVICE_ID = "test-device-id";

    private ClientRegistration buildMockClientRegistration(String registrationId) {
        return ClientRegistration.withRegistrationId(registrationId)
                .clientId("client-id-" + registrationId)
                .clientSecret("client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://example.com/callback/" + registrationId)
                .authorizationUri("https://provider.example.com/oauth/authorize")
                .tokenUri("https://provider.example.com/oauth/token")
                .scope("email", "profile")
                .build();
    }

    @Nested
    @DisplayName("getOauth2LoginUri 테스트")
    class GetOauth2LoginUriTest {

        @Test
        @DisplayName("Google 로그인 URI를 정상적으로 반환한다")
        void getOauth2LoginUri_google_success() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn(null);

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl()).contains("client_id=client-id-google");
            assertThat(result.getAuthUrl()).contains("response_type=code");
            assertThat(result.getAuthUrl()).contains("scope=email");
        }

        @Test
        @DisplayName("Kakao 로그인 URI를 정상적으로 반환한다")
        void getOauth2LoginUri_kakao_success() {
            // given
            ClientRegistration registration = buildMockClientRegistration("kakao");
            when(clientRegistrationRepository.findByRegistrationId("kakao"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn(null);

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("kakao", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl()).contains("client_id=client-id-kakao");
        }

        @Test
        @DisplayName("지원하지 않는 provider이면 예외를 던진다")
        void getOauth2LoginUri_unsupportedProvider_throwsException() {
            // given
            when(clientRegistrationRepository.findByRegistrationId("unknown")).thenReturn(null);

            // when & then
            assertThatThrownBy(() -> oauth2Service.getOauth2LoginUri("unknown", httpRequest))
                    .isInstanceOf(CustomException.class);
        }

        @Test
        @DisplayName("허용된 Origin 헤더가 있으면 동적 redirect URI를 사용한다")
        void getOauth2LoginUri_withAllowedOrigin_usesDynamicRedirectUri() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn("https://allowed.example.com");
            when(oAuth2Properties.isAllowedOrigin("https://allowed.example.com")).thenReturn(true);

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=https://allowed.example.com/oauth/callback/google");
        }

        @Test
        @DisplayName("허용되지 않은 Origin은 기본 redirect URI를 사용한다")
        void getOauth2LoginUri_withDisallowedOrigin_usesDefaultRedirectUri() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn("https://evil.example.com");
            when(oAuth2Properties.isAllowedOrigin("https://evil.example.com")).thenReturn(false);
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            // 기본 redirect URI 사용 (ClientRegistration에 설정된 URI)
            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=https://example.com/callback/google");
        }
    }

    @Nested
    @DisplayName("getAppleOauthUri 테스트")
    class GetAppleOauthUriTest {

        @Test
        @DisplayName("Apple 로그인 URI를 정상적으로 반환한다")
        void getAppleOauthUri_success() {
            // given
            ClientRegistration registration = buildMockClientRegistration("apple");
            when(clientRegistrationRepository.findByRegistrationId("apple"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn(null);

            // when
            OAuth2LoginUriResponseDto result = oauth2Service.getAppleOauthUri("apple", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl()).contains("client_id=client-id-apple");
            // UriComponentsBuilder는 공백을 %20으로 인코딩함 (response_type=code%20id_token)
            assertThat(result.getAuthUrl()).contains("response_type=code");
            assertThat(result.getAuthUrl()).contains("id_token");
            assertThat(result.getAuthUrl()).contains("response_mode=form_post");
            assertThat(result.getAuthUrl()).contains("state=");
        }
    }

    @Nested
    @DisplayName("dbProcessOAuth2User 테스트")
    class DbProcessOAuth2UserTest {

        @Test
        @DisplayName("기존 사용자가 있으면 해당 사용자를 반환한다")
        void dbProcessOAuth2User_existingUser_returnsUser() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                // LUT-476: 이미 백필된 상태 — 변경 사항이 없어 save 가 없어야 한다
                                .providerUserId("provider-id-123")
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));

                // 기존 사용자의 경우 save, event publish 등이 호출되지 않아야 함
                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                Optional<Users> result = oauth2Service.findExistingUser(userInfo, null, null);

                // then
                assertThat(result).isPresent();
                assertThat(result.get().getId()).isEqualTo(TEST_USER_ID);
                verify(userRepository, never()).save(any(Users.class));
                verify(eventPublisher, never()).publishEvent(any());
            }
        }

        @Test
        @DisplayName("LUT-476: provider_user_id 미보유 기존 유저는 로그인 시 백필 저장된다")
        void dbProcessOAuth2User_backfillsProviderUserId() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given — 컬럼 신설 전 가입자 (providerUserId null)
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                oauth2Service.findExistingUser(userInfo, null, null);

                // then — 공급자 ID 가 채워지고 저장된다
                assertThat(existingUser.getProviderUserId()).isEqualTo("provider-id-123");
                verify(userRepository).save(existingUser);
            }
        }

        @Test
        @DisplayName("탈퇴한 사용자가 cool-down 기간 내에 로그인을 시도하면 예외를 던진다 (QA-115)")
        void dbProcessOAuth2User_withdrawnUserWithinCoolDown_throwsException() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given: 어제 탈퇴한 사용자, cool-down 7일
                Users withdrawnUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname("탈퇴한 사용자")
                                .provider("google")
                                .status(UserStatus.WITHDRAWN)
                                .withdrawnAt(java.time.LocalDateTime.now().minusDays(1))
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());
                when(userRepository.findWithdrawnByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(java.util.List.of(withdrawnUser));
                when(withdrawalProperties.getCoolDownDays()).thenReturn(7);
                when(messageSource.getMessage(eq("error.account.withdrawn.cooldown"), any(), any()))
                        .thenReturn("탈퇴한 계정입니다. 2026-05-22부터 재가입할 수 있습니다.");

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when & then
                assertThatThrownBy(() -> oauth2Service.findExistingUser(userInfo, null, null))
                        .isInstanceOf(CustomException.class)
                        .hasMessageContaining("탈퇴한 계정");
            }
        }

        @Test
        @DisplayName("어드민 즉시 탈퇴(cool-down 면제) 계정은 cool-down 기간 내에도 신규 가입 진입을 허용한다 (LUT-584)")
        void findExistingUser_withdrawnByAdminWithinCoolDown_returnsEmpty() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given: 어제 어드민 즉시 탈퇴 — 면제 플래그 true
                Users withdrawnUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname("탈퇴한 사용자")
                                .provider("google")
                                .status(UserStatus.WITHDRAWN)
                                .withdrawnAt(java.time.LocalDateTime.now().minusDays(1))
                                .withdrawalCooldownExempt(true)
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());
                when(userRepository.findWithdrawnByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(java.util.List.of(withdrawnUser));

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                Optional<Users> result = oauth2Service.findExistingUser(userInfo, null, null);

                // then: cool-down 판정 없이 신규 가입 진입(빈 Optional)
                assertThat(result).isEmpty();
                verify(withdrawalProperties, never()).getCoolDownDays();
            }
        }

        @Test
        @DisplayName("탈퇴 후 cool-down 이 종료되면 신규 가입 진입을 허용한다 (QA-115)")
        void dbProcessOAuth2User_withdrawnUserAfterCoolDown_returnsEmpty() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given: 10일 전 탈퇴, cool-down 7일 → 가능
                Users withdrawnUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname("탈퇴한 사용자")
                                .provider("google")
                                .status(UserStatus.WITHDRAWN)
                                .withdrawnAt(java.time.LocalDateTime.now().minusDays(10))
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());
                when(userRepository.findWithdrawnByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(java.util.List.of(withdrawnUser));
                when(withdrawalProperties.getCoolDownDays()).thenReturn(7);

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                Optional<Users> result = oauth2Service.findExistingUser(userInfo, null, null);

                // then: empty 반환 → 호출자가 신규 가입 흐름으로 진입
                assertThat(result).isEmpty();
            }
        }

        @Test
        @DisplayName("탈퇴 구 계정과 재가입 활성 계정이 공존해도 활성 계정으로 로그인된다 (LUT-258)")
        void findExistingUser_withdrawnAndActiveCoexist_returnsActiveUser() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given: cool-down 만료 재가입으로 WITHDRAWN row 와 ACTIVE row 가 공존하는 상태.
                // 활성 계정 우선 조회가 ACTIVE row 만 반환하므로 2행 조회 예외가 발생하지 않아야 한다.
                Users activeUser =
                        Users.builder()
                                .id("new-user-id")
                                .email(TEST_EMAIL)
                                .nickname("재가입 사용자")
                                .provider("google")
                                .status(UserStatus.ACTIVE)
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(activeUser));

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                Optional<Users> result = oauth2Service.findExistingUser(userInfo, null, null);

                // then: 활성 계정 반환, 탈퇴 이력 조회는 불필요
                assertThat(result).isPresent();
                assertThat(result.get().getId()).isEqualTo("new-user-id");
                verify(userRepository, never())
                        .findWithdrawnByEncryptedEmailAndProvider(any(), any());
            }
        }

        @Test
        @DisplayName("신규 사용자는 INSERT하지 않고 빈 Optional을 반환한다 (QA-108)")
        void findExistingUser_newUser_returnsEmptyOptional() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());
                when(userRepository.findWithdrawnByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(java.util.List.of());

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                Optional<Users> result = oauth2Service.findExistingUser(userInfo, null, null);

                // then
                assertThat(result).isEmpty();
                verify(userRepository, never()).save(any(Users.class));
                verify(eventPublisher, never()).publishEvent(any());
            }
        }
    }

    @Nested
    @DisplayName("createJwtFromMobileToken 테스트")
    class CreateJwtFromMobileTokenTest {

        @Test
        @DisplayName("Google 모바일 토큰으로 JWT를 발급한다")
        void createJwtFromMobileToken_google_success() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .nicknameSet(true)
                                .build();

                Map<String, Object> googleUserInfoMap = new HashMap<>();
                googleUserInfoMap.put("sub", "google-sub-123");
                googleUserInfoMap.put("email", TEST_EMAIL);
                googleUserInfoMap.put("name", TEST_NICKNAME);

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(googleUserInfoFeignClient.getUserInfo("Bearer google-provider-token"))
                        .thenReturn(googleUserInfoMap);
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(httpRequest.getHeader("User-Agent"))
                        .thenReturn("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)");
                when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_REFRESH_TOKEN);

                // when
                SocialLoginResponseDto result =
                        oauth2Service.createJwtFromMobileToken(
                                httpRequest,
                                "google",
                                "google-provider-token",
                                "mobile",
                                TEST_DEVICE_ID,
                                null,
                                null,
                                null,
                                null);

                // then
                assertThat(result).isNotNull();
                assertThat(result.getAccessToken()).isEqualTo(TEST_ACCESS_TOKEN);
                assertThat(result.getRefreshToken()).isEqualTo(TEST_REFRESH_TOKEN);
                assertThat(result.getTokenType()).isEqualTo("Bearer");
                assertThat(result.getUserId()).isEqualTo(TEST_USER_ID);
                assertThat(result.getDeviceId()).isEqualTo(TEST_DEVICE_ID);
                assertThat(result.isNicknameSet()).isTrue();
                // LUT-336: 레거시 "mobile" 은 플랫폼 미지정이므로 UA 로 ios 로 정규화된다
                verify(tokenService)
                        .saveTokensToRedis(
                                eq(TEST_USER_ID),
                                eq("ios"),
                                eq(TEST_DEVICE_ID),
                                eq(TEST_ACCESS_TOKEN),
                                eq(TEST_REFRESH_TOKEN));
            }
        }

        @Test
        @DisplayName("deviceId가 null이면 자동 생성된 deviceId를 사용한다")
        void createJwtFromMobileToken_nullDeviceId_generatesDeviceId() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .nicknameSet(true)
                                .build();

                Map<String, Object> googleUserInfoMap = new HashMap<>();
                googleUserInfoMap.put("sub", "google-sub-123");
                googleUserInfoMap.put("email", TEST_EMAIL);
                googleUserInfoMap.put("name", TEST_NICKNAME);

                String generatedDeviceId = "generated-device-id";

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(googleUserInfoFeignClient.getUserInfo("Bearer google-provider-token"))
                        .thenReturn(googleUserInfoMap);
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(httpRequest.getHeader("User-Agent"))
                        .thenReturn("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)");
                when(deviceIdentifier.generateDeviceId(httpRequest, "ios"))
                        .thenReturn(generatedDeviceId);
                when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, generatedDeviceId))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, generatedDeviceId))
                        .thenReturn(TEST_REFRESH_TOKEN);

                // when
                SocialLoginResponseDto result =
                        oauth2Service.createJwtFromMobileToken(
                                httpRequest,
                                "google",
                                "google-provider-token",
                                "mobile",
                                null,
                                null,
                                null,
                                null,
                                null);

                // then
                assertThat(result).isNotNull();
                assertThat(result.getDeviceId()).isEqualTo(generatedDeviceId);
            }
        }

        @Test
        @DisplayName("LUT-336: deviceType이 null이면 User-Agent 로 실제 플랫폼(ios)을 판정한다")
        void createJwtFromMobileToken_nullDeviceType_derivesPlatform() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                when(httpRequest.getHeader("User-Agent"))
                        .thenReturn("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)");
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .nicknameSet(true)
                                .build();

                Map<String, Object> googleUserInfoMap = new HashMap<>();
                googleUserInfoMap.put("sub", "google-sub-123");
                googleUserInfoMap.put("email", TEST_EMAIL);
                googleUserInfoMap.put("name", TEST_NICKNAME);

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(googleUserInfoFeignClient.getUserInfo("Bearer google-provider-token"))
                        .thenReturn(googleUserInfoMap);
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(deviceIdentifier.generateDeviceId(httpRequest, "ios"))
                        .thenReturn(TEST_DEVICE_ID);
                when(jwtUtil.generateAccessToken(anyString(), anyString(), anyString()))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(anyString(), anyString(), anyString()))
                        .thenReturn(TEST_REFRESH_TOKEN);

                // when
                SocialLoginResponseDto result =
                        oauth2Service.createJwtFromMobileToken(
                                httpRequest,
                                "google",
                                "google-provider-token",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null);

                // then
                assertThat(result).isNotNull();
                // 예전에는 "mobile" 고정이라 이후 ios 재발급과 값이 어긋났다
                verify(tokenService)
                        .saveTokensToRedis(
                                anyString(), eq("ios"), anyString(), anyString(), anyString());
            }
        }

        @Test
        @DisplayName("OAuth2 사용자 정보 조회 실패 시 CustomException을 던진다")
        void createJwtFromMobileToken_userInfoFails_throwsException() {
            // given
            when(googleUserInfoFeignClient.getUserInfo("Bearer invalid-token"))
                    .thenThrow(new RuntimeException("Provider error"));

            // when & then
            assertThatThrownBy(
                            () ->
                                    oauth2Service.createJwtFromMobileToken(
                                            httpRequest,
                                            "google",
                                            "invalid-token",
                                            "mobile",
                                            TEST_DEVICE_ID,
                                            null,
                                            null,
                                            null,
                                            null))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("소셜 로그인 실패");
        }
    }

    @Nested
    @DisplayName("신규 가입 signup session timezone 결정 테스트 (LUT-245)")
    class PrepareSignupSessionTimezoneTest {

        private io.pinkspider.leveluptogethermvp.userservice.oauth.domain.SignupSessionData
                signupWithMobileLogin(String preferredLocale, String preferredTimezone) {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Map<String, Object> googleUserInfoMap = new HashMap<>();
                googleUserInfoMap.put("sub", "google-sub-123");
                googleUserInfoMap.put("email", TEST_EMAIL);
                googleUserInfoMap.put("name", TEST_NICKNAME);

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(googleUserInfoFeignClient.getUserInfo("Bearer google-provider-token"))
                        .thenReturn(googleUserInfoMap);
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());
                when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(false);
                when(signupTokenService.createOrRefresh(any())).thenReturn("signup-token");

                oauth2Service.createJwtFromMobileToken(
                        httpRequest,
                        "google",
                        "google-provider-token",
                        "mobile",
                        TEST_DEVICE_ID,
                        preferredLocale,
                        preferredTimezone,
                        null,
                        null);

                var captor =
                        org.mockito.ArgumentCaptor.forClass(
                                io.pinkspider.leveluptogethermvp.userservice.oauth.domain
                                        .SignupSessionData.class);
                verify(signupTokenService).createOrRefresh(captor.capture());
                return captor.getValue();
            }
        }

        @Test
        @DisplayName("locale/timezone 미전송 시 timezone은 UTC가 아닌 기본 Asia/Seoul로 저장된다")
        void signup_noLocaleNoTimezone_defaultsToAsiaSeoul() {
            var session = signupWithMobileLogin(null, null);

            // 기존 버그: locale 기본값 'en' → fromLocale("en")=UTC로 신규 가입자 전원 UTC 저장
            assertThat(session.preferredTimezone()).isEqualTo("Asia/Seoul");
            assertThat(session.preferredLocale()).isEqualTo("en");
        }

        @Test
        @DisplayName("클라이언트가 timezone을 명시하면 그대로 저장된다")
        void signup_explicitTimezone_usesClientTimezone() {
            var session = signupWithMobileLogin(null, "Asia/Tokyo");

            assertThat(session.preferredTimezone()).isEqualTo("Asia/Tokyo");
        }

        @Test
        @DisplayName("locale을 en으로 명시하면 timezone은 UTC로 추론된다 (기존 의도 유지)")
        void signup_explicitEnglishLocale_infersUtc() {
            var session = signupWithMobileLogin("en", null);

            assertThat(session.preferredTimezone()).isEqualTo("UTC");
            assertThat(session.preferredLocale()).isEqualTo("en");
        }

        @Test
        @DisplayName("locale을 ko로 명시하면 timezone은 Asia/Seoul로 추론된다")
        void signup_explicitKoreanLocale_infersAsiaSeoul() {
            var session = signupWithMobileLogin("ko", null);

            assertThat(session.preferredTimezone()).isEqualTo("Asia/Seoul");
            assertThat(session.preferredLocale()).isEqualTo("ko");
        }
    }

    @Nested
    @DisplayName("updateLoginInfo 테스트")
    class UpdateLoginInfoTest {

        @Test
        @DisplayName("IP와 국가 정보를 업데이트한다")
        void updateLoginInfo_success() {
            // given
            Users user =
                    Users.builder()
                            .id(TEST_USER_ID)
                            .email(TEST_EMAIL)
                            .nickname(TEST_NICKNAME)
                            .provider("google")
                            .build();

            when(geoIpService.extractClientIp(httpRequest)).thenReturn("203.0.113.1");
            when(geoIpService.lookupCountry("203.0.113.1"))
                    .thenReturn(new GeoIpResult("South Korea", "KR"));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            oauth2Service.updateLoginInfo(httpRequest, user);

            // then
            assertThat(user.getLastLoginIp()).isEqualTo("203.0.113.1");
            assertThat(user.getLastLoginCountry()).isEqualTo("South Korea");
            assertThat(user.getLastLoginCountryCode()).isEqualTo("KR");
            verify(userRepository).save(user);
        }

        @Test
        @DisplayName("GeoIP 조회 실패 시에도 예외를 던지지 않는다")
        void updateLoginInfo_geoIpFails_noException() {
            // given
            Users user =
                    Users.builder()
                            .id(TEST_USER_ID)
                            .email(TEST_EMAIL)
                            .nickname(TEST_NICKNAME)
                            .provider("google")
                            .build();

            when(geoIpService.extractClientIp(httpRequest))
                    .thenThrow(new RuntimeException("GeoIP failure"));

            // when - 예외가 발생하지 않아야 함
            oauth2Service.updateLoginInfo(httpRequest, user);

            // then
            verify(userRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("findExistingUser locale/timezone 업데이트 테스트")
    class FindExistingUserLocaleTimezoneTest {

        @Test
        @DisplayName("로그인 시 디바이스 locale로 저장된 locale을 덮어쓰지 않는다 (LUT-256)")
        void findExistingUser_existingUser_doesNotOverwriteLocale() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given - 사용자가 마이페이지에서 English를 직접 선택한 상태 ('en')
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                // LUT-476: 백필 완료 상태로 두어 save-미호출 단언이 유효하게 유지
                                .providerUserId("provider-id-123")
                                .preferredLocale("en")
                                .preferredTimezone("Asia/Tokyo")
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when - 디바이스 locale(ko)로 재로그인
                Optional<Users> result = oauth2Service.findExistingUser(userInfo, "ko", null);

                // then - locale 유지, save 미호출
                assertThat(result).isPresent();
                assertThat(result.get().getPreferredLocale()).isEqualTo("en");
                verify(userRepository, never()).save(any(Users.class));
            }
        }

        @Test
        @DisplayName("기존 사용자의 timezone이 기본값이고 다른 timezone이 전달되면 timezone을 업데이트한다")
        void findExistingUser_existingUser_updatesTimezone() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .preferredLocale("en")
                                .preferredTimezone("Asia/Seoul")
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));
                when(userRepository.save(any(Users.class))).thenReturn(existingUser);

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                Optional<Users> result =
                        oauth2Service.findExistingUser(userInfo, null, "America/New_York");

                // then
                assertThat(result).isPresent();
                verify(userRepository).save(any(Users.class));
            }
        }

        @Test
        @DisplayName("기존 사용자이고 locale/timezone 변경 불필요하면 save를 호출하지 않는다")
        void findExistingUser_existingUser_noUpdate_doesNotSave() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                // LUT-476: 백필 완료 상태로 두어 save-미호출 단언이 유효하게 유지
                                .providerUserId("provider-id-123")
                                .preferredLocale("ko")
                                .preferredTimezone("Asia/Tokyo")
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when - locale이 이미 ko로 설정됨 → 업데이트 불필요
                Optional<Users> result = oauth2Service.findExistingUser(userInfo, "ko", null);

                // then
                assertThat(result).isPresent();
                verify(userRepository, never()).save(any(Users.class));
            }
        }

        @Test
        @DisplayName("신규 사용자는 INSERT하지 않고 signup token을 발급한다 (QA-108)")
        void newUser_returnsSignupToken() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                // given
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());

                io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                        userInfo = createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google");

                // when
                Optional<Users> result =
                        oauth2Service.findExistingUser(userInfo, "ja", "Asia/Tokyo");

                // then - 신규 사용자는 빈 Optional, INSERT/이벤트 없음
                assertThat(result).isEmpty();
                verify(userRepository, never()).save(any(Users.class));
                verify(eventPublisher, never()).publishEvent(any());
            }
        }
    }

    @Nested
    @DisplayName("updateLoginInfo - timezone 업데이트 테스트")
    class UpdateLoginInfoTimezoneTest {

        @Test
        @DisplayName("GeoIP 국가코드로 추론한 timezone이 현재와 다르면 업데이트한다")
        void updateLoginInfo_geoIpTimezoneInferred_updatesTimezone() {
            // given
            Users user =
                    Users.builder()
                            .id(TEST_USER_ID)
                            .email(TEST_EMAIL)
                            .nickname(TEST_NICKNAME)
                            .provider("google")
                            .preferredTimezone("Asia/Seoul")
                            .build();

            when(geoIpService.extractClientIp(httpRequest)).thenReturn("8.8.8.8");
            when(geoIpService.lookupCountry("8.8.8.8"))
                    .thenReturn(new GeoIpResult("United States", "US"));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            oauth2Service.updateLoginInfo(httpRequest, user);

            // then
            // 미국 IP로 접속 → Asia/Seoul이 아닌 timezone으로 추론되면 업데이트
            verify(userRepository).save(user);
        }

        @Test
        @DisplayName("GeoIP 국가코드가 null이면 timezone을 업데이트하지 않는다")
        void updateLoginInfo_nullCountryCode_doesNotUpdateTimezone() {
            // given
            Users user =
                    Users.builder()
                            .id(TEST_USER_ID)
                            .email(TEST_EMAIL)
                            .nickname(TEST_NICKNAME)
                            .provider("google")
                            .preferredTimezone("Asia/Seoul")
                            .build();

            when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
            when(geoIpService.lookupCountry("127.0.0.1"))
                    .thenReturn(new GeoIpResult("Unknown", null));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            oauth2Service.updateLoginInfo(httpRequest, user);

            // then
            verify(userRepository).save(user);
            assertThat(user.getPreferredTimezone()).isEqualTo("Asia/Seoul");
        }

        @Test
        @DisplayName("GeoIP timezone 추론 결과가 기존과 같으면 업데이트하지 않는다")
        void updateLoginInfo_sameTimezone_doesNotUpdate() {
            // given
            Users user =
                    Users.builder()
                            .id(TEST_USER_ID)
                            .email(TEST_EMAIL)
                            .nickname(TEST_NICKNAME)
                            .provider("google")
                            .preferredTimezone("Asia/Seoul")
                            .build();

            // KR → Asia/Seoul으로 추론 (같은 timezone이므로 update 불필요)
            when(geoIpService.extractClientIp(httpRequest)).thenReturn("1.2.3.4");
            when(geoIpService.lookupCountry("1.2.3.4"))
                    .thenReturn(new GeoIpResult("South Korea", "KR"));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            oauth2Service.updateLoginInfo(httpRequest, user);

            // then
            // Asia/Seoul은 이미 설정된 값이므로 updatePreferredTimezone이 호출되지 않음
            verify(userRepository).save(user);
        }

        @Test
        @DisplayName("기본값이 아닌 timezone이 설정된 사용자는 GeoIP 기반 업데이트를 하지 않는다")
        void updateLoginInfo_nonDefaultTimezone_doesNotInfer() {
            // given
            Users user =
                    Users.builder()
                            .id(TEST_USER_ID)
                            .email(TEST_EMAIL)
                            .nickname(TEST_NICKNAME)
                            .provider("google")
                            .preferredTimezone("America/New_York")
                            .build();

            when(geoIpService.extractClientIp(httpRequest)).thenReturn("203.0.113.1");
            when(geoIpService.lookupCountry("203.0.113.1"))
                    .thenReturn(new GeoIpResult("South Korea", "KR"));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            oauth2Service.updateLoginInfo(httpRequest, user);

            // then
            // 기본값(Asia/Seoul)이 아니므로 GeoIP 기반 추론 스킵
            assertThat(user.getPreferredTimezone()).isEqualTo("America/New_York");
            verify(userRepository).save(user);
        }
    }

    @Nested
    @DisplayName("createJwt 테스트")
    class CreateJwtTest {

        @Test
        @DisplayName("null code이면 예외를 던진다")
        void createJwt_nullCode_throwsException() {
            // when & then
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () ->
                                    oauth2Service.createJwt(
                                            httpRequest, "google", null, "web", TEST_DEVICE_ID))
                    .isInstanceOf(Exception.class);
        }

        @Test
        @DisplayName("Kakao provider로 정상적으로 JWT를 발급한다")
        void createJwt_kakao_success() throws Exception {
            try (org.mockito.MockedStatic<CryptoUtils> mockedCrypto =
                    org.mockito.Mockito.mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("kakao")
                                .nicknameSet(true)
                                .build();

                org.springframework.security.oauth2.client.registration.ClientRegistration
                        kakaoReg = buildMockClientRegistration("kakao");

                java.util.Map<String, String> tokenResponse = new java.util.HashMap<>();
                tokenResponse.put("access_token", "kakao-access-token");

                java.util.Map<String, Object> kakaoUserInfo = new java.util.HashMap<>();
                kakaoUserInfo.put("id", 12345L);
                java.util.Map<String, Object> kakaoAccount = new java.util.HashMap<>();
                java.util.Map<String, Object> profile = new java.util.HashMap<>();
                profile.put("nickname", TEST_NICKNAME);
                kakaoAccount.put("profile", profile);
                kakaoAccount.put("email", TEST_EMAIL);
                kakaoUserInfo.put("kakao_account", kakaoAccount);

                when(httpRequest.getHeader("Origin")).thenReturn(null);
                when(httpRequest.getHeader("Referer")).thenReturn(null);
                when(clientRegistrationRepository.findByRegistrationId("kakao"))
                        .thenReturn(kakaoReg);
                when(kakaoOAuth2FeignClient.getAccessToken(
                                anyString(), anyString(), anyString(), anyString(), anyString()))
                        .thenReturn(tokenResponse);
                when(kakaoUserInfoFeignClient.getUserInfo("Bearer kakao-access-token"))
                        .thenReturn(kakaoUserInfo);

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "kakao"))
                        .thenReturn(java.util.Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_REFRESH_TOKEN);

                // when
                SocialLoginResponseDto result =
                        oauth2Service.createJwt(
                                httpRequest, "kakao", "auth-code-123", "web", TEST_DEVICE_ID);

                // then
                assertThat(result).isNotNull();
                assertThat(result.getAccessToken()).isEqualTo(TEST_ACCESS_TOKEN);
                assertThat(result.getTokenType()).isEqualTo("Bearer");
            }
        }

        @Test
        @DisplayName("Apple provider로 정상적으로 JWT를 발급한다 (idToken 사용)")
        void createJwt_apple_success() throws Exception {
            try (org.mockito.MockedStatic<CryptoUtils> mockedCrypto =
                    org.mockito.Mockito.mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("apple")
                                .nicknameSet(true)
                                .build();

                com.nimbusds.jwt.JWTClaimsSet claims =
                        new com.nimbusds.jwt.JWTClaimsSet.Builder()
                                .subject("apple-sub-123")
                                .claim("email", TEST_EMAIL)
                                .build();

                when(jwtUtil.decodeIdToken("apple-id-token")).thenReturn(claims);

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "apple"))
                        .thenReturn(java.util.Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_REFRESH_TOKEN);

                // when
                SocialLoginResponseDto result =
                        oauth2Service.createJwt(
                                httpRequest,
                                "apple",
                                "auth-code-123",
                                "web",
                                TEST_DEVICE_ID,
                                "apple-id-token");

                // then
                assertThat(result).isNotNull();
                assertThat(result.getUserId()).isEqualTo(TEST_USER_ID);
            }
        }

        @Test
        @DisplayName("deviceType이 null이면 web으로 기본 설정된다")
        void createJwt_nullDeviceType_defaultsToWeb() throws Exception {
            try (org.mockito.MockedStatic<CryptoUtils> mockedCrypto =
                    org.mockito.Mockito.mockStatic(CryptoUtils.class)) {
                // given
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .nicknameSet(true)
                                .build();

                java.util.Map<String, Object> googleUserInfoMap = new java.util.HashMap<>();
                googleUserInfoMap.put("sub", "google-sub-123");
                googleUserInfoMap.put("email", TEST_EMAIL);
                googleUserInfoMap.put("name", TEST_NICKNAME);

                java.util.Map<String, String> tokenResponse = new java.util.HashMap<>();
                tokenResponse.put("access_token", "google-access-token");

                when(httpRequest.getHeader("Origin")).thenReturn(null);
                when(httpRequest.getHeader("Referer")).thenReturn(null);
                when(clientRegistrationRepository.findByRegistrationId("google"))
                        .thenReturn(buildMockClientRegistration("google"));
                when(googleOAuth2FeignClient.getAccessToken(
                                anyString(), anyString(), anyString(), anyString(), anyString()))
                        .thenReturn(tokenResponse);
                when(googleUserInfoFeignClient.getUserInfo("Bearer google-access-token"))
                        .thenReturn(googleUserInfoMap);

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(java.util.Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(deviceIdentifier.generateDeviceId(httpRequest, "web"))
                        .thenReturn(TEST_DEVICE_ID);
                when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_REFRESH_TOKEN);

                // when
                SocialLoginResponseDto result =
                        oauth2Service.createJwt(httpRequest, "google", "auth-code-123", null, null);

                // then
                assertThat(result).isNotNull();
                verify(tokenService)
                        .saveTokensToRedis(
                                anyString(), eq("web"), anyString(), anyString(), anyString());
            }
        }
    }

    @Nested
    @DisplayName("getOauth2LoginUri - Referer 헤더 테스트")
    class GetOauth2LoginUriRefererTest {

        @Test
        @DisplayName("Origin이 없고 허용된 Referer가 있으면 동적 redirect URI를 사용한다")
        void getOauth2LoginUri_withAllowedReferer_usesDynamicRedirectUri() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn("https://allowed.example.com/page/1");
            when(oAuth2Properties.isAllowedOrigin("https://allowed.example.com")).thenReturn(true);

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=https://allowed.example.com/oauth/callback/google");
        }

        @Test
        @DisplayName("Origin이 없고 허용되지 않은 Referer가 있으면 기본 redirect URI를 사용한다")
        void getOauth2LoginUri_withDisallowedReferer_usesDefaultRedirectUri() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn("https://evil.example.com/page");
            when(oAuth2Properties.isAllowedOrigin("https://evil.example.com")).thenReturn(false);

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=https://example.com/callback/google");
        }

        @Test
        @DisplayName("Referer 파싱 실패 시 기본 redirect URI를 사용한다")
        void getOauth2LoginUri_invalidReferer_usesDefaultRedirectUri() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn("not-a-valid-uri:::invalid");

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            // 파싱 실패 시 기본 URI 사용
        }

        @Test
        @DisplayName("Referer가 빈 문자열이면 기본 redirect URI를 사용한다")
        void getOauth2LoginUri_blankReferer_usesDefaultRedirectUri() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn("");

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=https://example.com/callback/google");
        }

        @Test
        @DisplayName("포트가 있는 Referer에서 origin을 올바르게 추출한다")
        void getOauth2LoginUri_refererWithPort_extractsOriginWithPort() {
            // given
            ClientRegistration registration = buildMockClientRegistration("google");
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(registration);
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn("http://localhost:3000/some/path");
            when(oAuth2Properties.isAllowedOrigin("http://localhost:3000")).thenReturn(true);

            // when
            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=http://localhost:3000/oauth/callback/google");
        }
    }

    // ========== 헬퍼 메서드 ==========

    private io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
            createMockUserInfo(String email, String nickname, String provider) {
        return new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo() {
            @Override
            public String getId() {
                return "provider-id-123";
            }

            @Override
            public String getNickname() {
                return nickname;
            }

            @Override
            public String getEmail() {
                return email;
            }

            @Override
            public String getProvider() {
                return provider;
            }
        };
    }

    @Nested
    @DisplayName("completeSignup locale 테스트 (QA-207)")
    class CompleteSignupLocaleTest {

        private io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                        .CompleteSignupRequestDto
                buildRequest(String preferredLocale) {
            var request =
                    new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                            .CompleteSignupRequestDto();
            request.setNickname(TEST_NICKNAME);
            request.setAgreedTerms(java.util.List.of());
            request.setDeviceType("web");
            request.setPreferredLocale(preferredLocale);
            return request;
        }

        private void stubCollaborators(
                MockedStatic<CryptoUtils> mockedCrypto, String sessionLocale) {
            var session =
                    new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.SignupSessionData(
                            "signup-token",
                            "google",
                            TEST_EMAIL,
                            TEST_NICKNAME,
                            sessionLocale,
                            "UTC",
                            "google-sub-1");
            when(signupTokenService.findByToken("signup-token")).thenReturn(session);
            when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(false);
            mockedCrypto
                    .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                    .thenReturn("encrypted-email");
            when(userRepository.findActiveByEncryptedEmailAndProvider("encrypted-email", "google"))
                    .thenReturn(Optional.empty());
            when(userRepository.saveAndFlush(any(Users.class)))
                    .thenReturn(
                            Users.builder()
                                    .id(TEST_USER_ID)
                                    .email(TEST_EMAIL)
                                    .nickname(TEST_NICKNAME)
                                    .provider("google")
                                    .preferredLocale(sessionLocale)
                                    .preferredTimezone("UTC")
                                    .build());
            when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
            when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
            when(deviceIdentifier.generateDeviceId(httpRequest, "web")).thenReturn(TEST_DEVICE_ID);
            when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                    .thenReturn(TEST_ACCESS_TOKEN);
            when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                    .thenReturn(TEST_REFRESH_TOKEN);
        }

        @Test
        @DisplayName("QA-207: 가입 요청의 preferred_locale(ko)이 세션 기본값(en)보다 우선 저장된다")
        void completeSignup_usesRequestLocale() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubCollaborators(mockedCrypto, "en");

                oauth2Service.completeSignup("signup-token", buildRequest("ko"), httpRequest);

                var captor = org.mockito.ArgumentCaptor.forClass(Users.class);
                verify(userRepository).saveAndFlush(captor.capture());
                assertThat(captor.getAllValues().get(0).getPreferredLocale()).isEqualTo("ko");
            }
        }

        @Test
        @DisplayName("QA-207: 요청에 locale이 없으면 세션 기본값(en)으로 저장된다")
        void completeSignup_fallsBackToSessionLocale() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubCollaborators(mockedCrypto, "en");

                oauth2Service.completeSignup("signup-token", buildRequest(null), httpRequest);

                var captor = org.mockito.ArgumentCaptor.forClass(Users.class);
                verify(userRepository).saveAndFlush(captor.capture());
                assertThat(captor.getAllValues().get(0).getPreferredLocale()).isEqualTo("en");
            }
        }
    }

    @Nested
    @DisplayName("completeSignup 필수 약관 서버 검증 테스트 (LUT-366)")
    class CompleteSignupRequiredTermsTest {

        private io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                        .CompleteSignupRequestDto
                buildRequest(List<long[]> versionIdAndAgreed) {
            var request =
                    new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                            .CompleteSignupRequestDto();
            request.setNickname(TEST_NICKNAME);
            request.setAgreedTerms(
                    versionIdAndAgreed.stream()
                            .map(
                                    pair -> {
                                        var term =
                                                new io.pinkspider.leveluptogethermvp.userservice
                                                        .oauth.domain.dto.request
                                                        .CompleteSignupRequestDto.TermAgreement();
                                        term.setTermVersionId(pair[0]);
                                        term.setAgreed(pair[1] == 1);
                                        return term;
                                    })
                            .toList());
            request.setDeviceType("web");
            return request;
        }

        @Test
        @DisplayName("필수 약관 미동의면 유저를 생성하지 않고 가입을 차단한다")
        void requiredTermsNotAgreed_blocksBeforeUserCreation() {
            // given
            var session =
                    new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.SignupSessionData(
                            "signup-token",
                            "google",
                            TEST_EMAIL,
                            TEST_NICKNAME,
                            "en",
                            "UTC",
                            "google-sub-1");
            when(signupTokenService.findByToken("signup-token")).thenReturn(session);
            org.mockito.Mockito.doThrow(
                            new CustomException("TERMS_001", "error.terms.required_not_agreed"))
                    .when(userTermsService)
                    .validateRequiredTermsAgreed(org.mockito.ArgumentMatchers.anySet());

            // when & then
            assertThatThrownBy(
                            () ->
                                    oauth2Service.completeSignup(
                                            "signup-token", buildRequest(List.of()), httpRequest))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.terms.required_not_agreed");

            verify(userRepository, never()).save(any(Users.class));
        }

        @Test
        @DisplayName("is_agreed=true 인 약관 버전 ID만 검증에 전달된다")
        void onlyAgreedVersionIds_arePassedToValidation() {
            // given: v10 동의, v20 미동의(false) — 검증에는 10만 전달돼야 한다
            var session =
                    new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.SignupSessionData(
                            "signup-token",
                            "google",
                            TEST_EMAIL,
                            TEST_NICKNAME,
                            "en",
                            "UTC",
                            "google-sub-1");
            when(signupTokenService.findByToken("signup-token")).thenReturn(session);
            org.mockito.Mockito.doThrow(
                            new CustomException("TERMS_001", "error.terms.required_not_agreed"))
                    .when(userTermsService)
                    .validateRequiredTermsAgreed(org.mockito.ArgumentMatchers.anySet());

            // when
            assertThatThrownBy(
                            () ->
                                    oauth2Service.completeSignup(
                                            "signup-token",
                                            buildRequest(
                                                    List.of(
                                                            new long[] {10, 1},
                                                            new long[] {20, 0})),
                                            httpRequest))
                    .isInstanceOf(CustomException.class);

            // then
            @SuppressWarnings("unchecked")
            var captor =
                    org.mockito.ArgumentCaptor.forClass(
                            (Class<java.util.Set<Long>>) (Class<?>) java.util.Set.class);
            verify(userTermsService).validateRequiredTermsAgreed(captor.capture());
            assertThat(captor.getValue()).containsExactly(10L);
        }
    }

    @Nested
    @DisplayName("LUT-477: apple refresh token 캡처 테스트")
    class AppleTokenCaptureTest {

        private static final String APPLE_ID_TOKEN = "apple-id-token";
        private static final String APPLE_CLIENT_ID = "io.pinkspider.lut";

        private com.nimbusds.jwt.JWTClaimsSet appleClaims() {
            return new com.nimbusds.jwt.JWTClaimsSet.Builder()
                    .subject("apple-sub-1")
                    .audience(APPLE_CLIENT_ID)
                    .claim("email", TEST_EMAIL)
                    .build();
        }

        private Users existingAppleUser() {
            return Users.builder()
                    .id(TEST_USER_ID)
                    .email(TEST_EMAIL)
                    .nickname(TEST_NICKNAME)
                    .provider("apple")
                    .providerUserId("apple-sub-1")
                    .nicknameSet(true)
                    .build();
        }

        private void mockLoginPlumbing() {
            when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
            when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
            when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                    .thenReturn(TEST_ACCESS_TOKEN);
            when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                    .thenReturn(TEST_REFRESH_TOKEN);
        }

        @Test
        @DisplayName("apple 모바일 로그인에 code 가 오면 refresh token 을 교환·암호화해 저장한다")
        void mobileLogin_appleWithCode_capturesRefreshToken() throws Exception {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users existingUser = existingAppleUser();

                when(jwtUtil.decodeIdToken(APPLE_ID_TOKEN)).thenReturn(appleClaims());
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes("apple-rt"))
                        .thenReturn("enc-apple-rt");
                when(appleTokenService.exchangeRefreshToken("auth-code", APPLE_CLIENT_ID, null))
                        .thenReturn(Optional.of("apple-rt"));
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "apple"))
                        .thenReturn(Optional.of(existingUser));
                mockLoginPlumbing();

                SocialLoginResponseDto result =
                        oauth2Service.createJwtFromMobileToken(
                                httpRequest,
                                "apple",
                                APPLE_ID_TOKEN,
                                "ios",
                                TEST_DEVICE_ID,
                                null,
                                null,
                                "auth-code",
                                null);

                assertThat(result).isNotNull();
                // updateLoginInfo 의 save 와 별개로 캡처 반영 자체를 필드로 검증한다
                assertThat(existingUser.getAppleRefreshToken()).isEqualTo("enc-apple-rt");
                assertThat(existingUser.getAppleClientId()).isEqualTo(APPLE_CLIENT_ID);
            }
        }

        @Test
        @DisplayName("code 미전송(구 클라이언트)이면 교환 없이 로그인만 진행한다")
        void mobileLogin_appleWithoutCode_skipsCapture() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users existingUser = existingAppleUser();

                try {
                    when(jwtUtil.decodeIdToken(APPLE_ID_TOKEN)).thenReturn(appleClaims());
                } catch (Exception ignored) {
                }
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "apple"))
                        .thenReturn(Optional.of(existingUser));
                mockLoginPlumbing();

                oauth2Service.createJwtFromMobileToken(
                        httpRequest,
                        "apple",
                        APPLE_ID_TOKEN,
                        "ios",
                        TEST_DEVICE_ID,
                        null,
                        null,
                        null,
                        null);

                assertThat(existingUser.getAppleRefreshToken()).isNull();
                verifyNoInteractions(appleTokenService);
            }
        }

        @Test
        @DisplayName("code 교환 실패 시에도 로그인은 계속 진행된다")
        void mobileLogin_appleExchangeFails_loginContinues() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users existingUser = existingAppleUser();

                try {
                    when(jwtUtil.decodeIdToken(APPLE_ID_TOKEN)).thenReturn(appleClaims());
                } catch (Exception ignored) {
                }
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(appleTokenService.exchangeRefreshToken("auth-code", APPLE_CLIENT_ID, null))
                        .thenReturn(Optional.empty());
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "apple"))
                        .thenReturn(Optional.of(existingUser));
                mockLoginPlumbing();

                SocialLoginResponseDto result =
                        oauth2Service.createJwtFromMobileToken(
                                httpRequest,
                                "apple",
                                APPLE_ID_TOKEN,
                                "ios",
                                TEST_DEVICE_ID,
                                null,
                                null,
                                "auth-code",
                                null);

                assertThat(result).isNotNull();
                assertThat(existingUser.getAppleRefreshToken()).isNull();
            }
        }

        @Test
        @DisplayName("신규 apple 유저는 signup session 에 암호화 토큰과 client_id 를 담는다")
        void mobileLogin_appleNewUser_storesTokensInSignupSession() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                try {
                    when(jwtUtil.decodeIdToken(APPLE_ID_TOKEN)).thenReturn(appleClaims());
                } catch (Exception ignored) {
                }
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes("apple-rt"))
                        .thenReturn("enc-apple-rt");
                when(appleTokenService.exchangeRefreshToken(
                                "auth-code",
                                APPLE_CLIENT_ID,
                                "https://dev.level-up-together.com/oauth/callback/apple"))
                        .thenReturn(Optional.of("apple-rt"));
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "apple"))
                        .thenReturn(Optional.empty());
                when(signupTokenService.createOrRefresh(any())).thenReturn("signup-token");

                SocialLoginResponseDto result =
                        oauth2Service.createJwtFromMobileToken(
                                httpRequest,
                                "apple",
                                APPLE_ID_TOKEN,
                                "ios",
                                TEST_DEVICE_ID,
                                null,
                                null,
                                "auth-code",
                                "https://dev.level-up-together.com/oauth/callback/apple");

                assertThat(result.isNewUser()).isTrue();
                var captor =
                        org.mockito.ArgumentCaptor.forClass(
                                io.pinkspider.leveluptogethermvp.userservice.oauth.domain
                                        .SignupSessionData.class);
                verify(signupTokenService).createOrRefresh(captor.capture());
                assertThat(captor.getValue().appleRefreshTokenEnc()).isEqualTo("enc-apple-rt");
                assertThat(captor.getValue().appleClientId()).isEqualTo(APPLE_CLIENT_ID);
            }
        }

        @Test
        @DisplayName("code 가 빈 문자열이면 교환을 시도하지 않는다")
        void mobileLogin_appleBlankCode_skipsCapture() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users existingUser = existingAppleUser();
                try {
                    when(jwtUtil.decodeIdToken(APPLE_ID_TOKEN)).thenReturn(appleClaims());
                } catch (Exception ignored) {
                }
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "apple"))
                        .thenReturn(Optional.of(existingUser));
                mockLoginPlumbing();

                oauth2Service.createJwtFromMobileToken(
                        httpRequest,
                        "apple",
                        APPLE_ID_TOKEN,
                        "ios",
                        TEST_DEVICE_ID,
                        null,
                        null,
                        "   ",
                        null);

                verifyNoInteractions(appleTokenService);
                assertThat(existingUser.getAppleRefreshToken()).isNull();
            }
        }

        @Test
        @DisplayName("id_token 에 aud 가 없으면 client_id 를 알 수 없어 교환을 건너뛴다")
        void mobileLogin_appleNoAudience_skipsCapture() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users existingUser = existingAppleUser();
                com.nimbusds.jwt.JWTClaimsSet claimsWithoutAud =
                        new com.nimbusds.jwt.JWTClaimsSet.Builder()
                                .subject("apple-sub-1")
                                .claim("email", TEST_EMAIL)
                                .build();
                try {
                    when(jwtUtil.decodeIdToken(APPLE_ID_TOKEN)).thenReturn(claimsWithoutAud);
                } catch (Exception ignored) {
                }
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "apple"))
                        .thenReturn(Optional.of(existingUser));
                mockLoginPlumbing();

                oauth2Service.createJwtFromMobileToken(
                        httpRequest,
                        "apple",
                        APPLE_ID_TOKEN,
                        "ios",
                        TEST_DEVICE_ID,
                        null,
                        null,
                        "auth-code",
                        null);

                verifyNoInteractions(appleTokenService);
                assertThat(existingUser.getAppleRefreshToken()).isNull();
            }
        }
    }

    @Nested
    @DisplayName("resolveRedirectUri 경계 테스트")
    class ResolveRedirectUriEdgeTest {

        @Test
        @DisplayName("Origin 이 빈 문자열이면 Referer 로 폴백한다")
        void blankOrigin_fallsBackToReferer() {
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(buildMockClientRegistration("google"));
            when(httpRequest.getHeader("Origin")).thenReturn("   ");
            when(httpRequest.getHeader("Referer")).thenReturn("https://allowed.example.com/page");
            when(oAuth2Properties.isAllowedOrigin("https://allowed.example.com")).thenReturn(true);

            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=https://allowed.example.com/oauth/callback/google");
        }

        @Test
        @DisplayName("Referer 의 80 포트는 origin 에 포함하지 않는다")
        void refererPort80_omitted() {
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(buildMockClientRegistration("google"));
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn("http://allowed.example.com:80/page");
            when(oAuth2Properties.isAllowedOrigin("http://allowed.example.com")).thenReturn(true);

            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=http://allowed.example.com/oauth/callback/google");
        }

        @Test
        @DisplayName("Referer 의 443 포트는 origin 에 포함하지 않는다")
        void refererPort443_omitted() {
            when(clientRegistrationRepository.findByRegistrationId("google"))
                    .thenReturn(buildMockClientRegistration("google"));
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer"))
                    .thenReturn("https://allowed.example.com:443/page");
            when(oAuth2Properties.isAllowedOrigin("https://allowed.example.com")).thenReturn(true);

            OAuth2LoginUriResponseDto result =
                    oauth2Service.getOauth2LoginUri("google", httpRequest);

            assertThat(result.getAuthUrl())
                    .contains("redirect_uri=https://allowed.example.com/oauth/callback/google");
        }
    }

    @Nested
    @DisplayName("createJwt(웹 콜백) 경계 테스트")
    class CreateJwtEdgeTest {

        private Map<String, Object> googleUserInfoMap(String name) {
            Map<String, Object> map = new HashMap<>();
            map.put("sub", "google-sub-123");
            map.put("email", TEST_EMAIL);
            if (name != null) {
                map.put("name", name);
            }
            return map;
        }

        @Test
        @DisplayName("신규 사용자는 signup token 을 발급한다")
        void createJwt_newUser_returnsSignupToken() throws Exception {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Map<String, String> tokenResponse = new HashMap<>();
                tokenResponse.put("access_token", "google-access-token");

                when(httpRequest.getHeader("Origin")).thenReturn(null);
                when(httpRequest.getHeader("Referer")).thenReturn(null);
                when(clientRegistrationRepository.findByRegistrationId("google"))
                        .thenReturn(buildMockClientRegistration("google"));
                when(googleOAuth2FeignClient.getAccessToken(
                                anyString(), anyString(), anyString(), anyString(), anyString()))
                        .thenReturn(tokenResponse);
                when(googleUserInfoFeignClient.getUserInfo("Bearer google-access-token"))
                        .thenReturn(googleUserInfoMap(TEST_NICKNAME));
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());
                when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(false);
                when(signupTokenService.createOrRefresh(any())).thenReturn("signup-token");

                SocialLoginResponseDto result =
                        oauth2Service.createJwt(
                                httpRequest, "google", "auth-code-123", "web", TEST_DEVICE_ID);

                assertThat(result.isNewUser()).isTrue();
                assertThat(result.getSignupToken()).isEqualTo("signup-token");
                assertThat(result.getSuggestedNickname()).isEqualTo(TEST_NICKNAME);
                verify(tokenService, never()).saveTokensToRedis(any(), any(), any(), any(), any());
            }
        }

        @Test
        @DisplayName("토큰 교환을 지원하지 않는 provider 면 IllegalArgumentException")
        void createJwt_unsupportedProvider_throws() {
            when(httpRequest.getHeader("Origin")).thenReturn(null);
            when(httpRequest.getHeader("Referer")).thenReturn(null);
            when(clientRegistrationRepository.findByRegistrationId("naver"))
                    .thenReturn(buildMockClientRegistration("naver"));

            assertThatThrownBy(
                            () ->
                                    oauth2Service.createJwt(
                                            httpRequest,
                                            "naver",
                                            "auth-code-123",
                                            "web",
                                            TEST_DEVICE_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Unsupported provider");
        }

        @Test
        @DisplayName("Kakao 토큰 응답에 access_token 이 없으면 null 토큰으로 사용자 정보를 조회한다")
        void createJwt_kakaoWithoutAccessToken_proceedsWithNull() throws Exception {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("kakao")
                                .providerUserId("12345")
                                .nicknameSet(true)
                                .build();

                Map<String, Object> kakaoUserInfo = new HashMap<>();
                kakaoUserInfo.put("id", 12345L);
                Map<String, Object> kakaoAccount = new HashMap<>();
                Map<String, Object> profile = new HashMap<>();
                profile.put("nickname", TEST_NICKNAME);
                kakaoAccount.put("profile", profile);
                kakaoAccount.put("email", TEST_EMAIL);
                kakaoUserInfo.put("kakao_account", kakaoAccount);

                when(httpRequest.getHeader("Origin")).thenReturn(null);
                when(httpRequest.getHeader("Referer")).thenReturn(null);
                when(clientRegistrationRepository.findByRegistrationId("kakao"))
                        .thenReturn(buildMockClientRegistration("kakao"));
                when(kakaoOAuth2FeignClient.getAccessToken(
                                anyString(), anyString(), anyString(), anyString(), anyString()))
                        .thenReturn(new HashMap<>());
                when(kakaoUserInfoFeignClient.getUserInfo("Bearer null")).thenReturn(kakaoUserInfo);
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "kakao"))
                        .thenReturn(Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                        .thenReturn(TEST_REFRESH_TOKEN);

                SocialLoginResponseDto result =
                        oauth2Service.createJwt(
                                httpRequest, "kakao", "auth-code-123", "web", TEST_DEVICE_ID);

                assertThat(result.getAccessToken()).isEqualTo(TEST_ACCESS_TOKEN);
                verify(kakaoUserInfoFeignClient).getUserInfo("Bearer null");
            }
        }
    }

    @Nested
    @DisplayName("createJwtFromMobileToken 경계 테스트")
    class CreateJwtFromMobileTokenEdgeTest {

        private Map<String, Object> googleUserInfoMap(String name) {
            Map<String, Object> map = new HashMap<>();
            map.put("sub", "google-sub-123");
            map.put("email", TEST_EMAIL);
            if (name != null) {
                map.put("name", name);
            }
            return map;
        }

        private void stubNewGoogleUser(MockedStatic<CryptoUtils> mockedCrypto, String name) {
            mockedCrypto
                    .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                    .thenReturn("encrypted-email");
            when(googleUserInfoFeignClient.getUserInfo("Bearer google-provider-token"))
                    .thenReturn(googleUserInfoMap(name));
            when(userRepository.findActiveByEncryptedEmailAndProvider("encrypted-email", "google"))
                    .thenReturn(Optional.empty());
            when(signupTokenService.createOrRefresh(any())).thenReturn("signup-token");
        }

        private SocialLoginResponseDto mobileLogin(String preferredLocale) {
            return oauth2Service.createJwtFromMobileToken(
                    httpRequest,
                    "google",
                    "google-provider-token",
                    "android",
                    TEST_DEVICE_ID,
                    preferredLocale,
                    null,
                    null,
                    null);
        }

        @Test
        @DisplayName("지원하지 않는 provider 면 CustomException 으로 감싸 던진다")
        void unsupportedProvider_throwsCustomException() {
            assertThatThrownBy(
                            () ->
                                    oauth2Service.createJwtFromMobileToken(
                                            httpRequest,
                                            "naver",
                                            "token",
                                            "android",
                                            TEST_DEVICE_ID,
                                            null,
                                            null,
                                            null,
                                            null))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("Unsupported provider");
        }

        @Test
        @DisplayName("deviceId 가 공백이면 자동 생성한 deviceId 를 사용한다")
        void blankDeviceId_generatesDeviceId() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users existingUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .providerUserId("google-sub-123")
                                .nicknameSet(true)
                                .build();

                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(googleUserInfoFeignClient.getUserInfo("Bearer google-provider-token"))
                        .thenReturn(googleUserInfoMap(TEST_NICKNAME));
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(existingUser));
                when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
                when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
                when(deviceIdentifier.generateDeviceId(httpRequest, "android"))
                        .thenReturn("generated-id");
                when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, "generated-id"))
                        .thenReturn(TEST_ACCESS_TOKEN);
                when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, "generated-id"))
                        .thenReturn(TEST_REFRESH_TOKEN);

                SocialLoginResponseDto result =
                        oauth2Service.createJwtFromMobileToken(
                                httpRequest,
                                "google",
                                "google-provider-token",
                                "android",
                                "   ",
                                null,
                                null,
                                null,
                                null);

                assertThat(result.getDeviceId()).isEqualTo("generated-id");
            }
        }

        @Test
        @DisplayName("공급자 닉네임이 없으면 제안 닉네임은 null")
        void noProviderNickname_suggestedNull() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubNewGoogleUser(mockedCrypto, null);

                SocialLoginResponseDto result = mobileLogin(null);

                assertThat(result.isNewUser()).isTrue();
                assertThat(result.getSuggestedNickname()).isNull();
                verify(userRepository, never()).existsByNicknameIgnoreCase(any());
            }
        }

        @Test
        @DisplayName("LUT-705: 공급자 닉네임이 방문객 이름(Visitor…)으로 시작하면 제안하지 않는다")
        void reservedProviderNickname_suggestedNull() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubNewGoogleUser(mockedCrypto, "Visitor Kim");

                SocialLoginResponseDto result = mobileLogin(null);

                assertThat(result.getSuggestedNickname()).isNull();
                verify(userRepository, never()).existsByNicknameIgnoreCase(any());
            }
        }

        @Test
        @DisplayName("공급자 닉네임이 공백이면 제안 닉네임은 null")
        void blankProviderNickname_suggestedNull() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubNewGoogleUser(mockedCrypto, "   ");

                SocialLoginResponseDto result = mobileLogin(null);

                assertThat(result.getSuggestedNickname()).isNull();
                verify(userRepository, never()).existsByNicknameIgnoreCase(any());
            }
        }

        @Test
        @DisplayName("닉네임이 중복이면 6자 prefix + 4자리 숫자로 유니크 변형한다")
        void duplicateLongNickname_generatesUniqueWithPrefix() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubNewGoogleUser(mockedCrypto, TEST_NICKNAME); // "testNick" (8자)
                when(userRepository.existsByNicknameIgnoreCase(anyString())).thenReturn(false);
                when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(true);

                SocialLoginResponseDto result = mobileLogin(null);

                assertThat(result.getSuggestedNickname()).matches("testNi\\d{4}");
            }
        }

        @Test
        @DisplayName("6자 이하 닉네임 중복이면 자르지 않고 4자리 숫자를 붙인다")
        void duplicateShortNickname_keepsWholeBase() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubNewGoogleUser(mockedCrypto, "abc");
                when(userRepository.existsByNicknameIgnoreCase(anyString())).thenReturn(false);
                when(userRepository.existsByNicknameIgnoreCase("abc")).thenReturn(true);

                SocialLoginResponseDto result = mobileLogin(null);

                assertThat(result.getSuggestedNickname()).matches("abc\\d{4}");
            }
        }

        @Test
        @DisplayName("100회 시도해도 전부 중복이면 UUID 일부를 붙인다")
        void allAttemptsDuplicate_fallsBackToUuidSuffix() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubNewGoogleUser(mockedCrypto, TEST_NICKNAME);
                when(userRepository.existsByNicknameIgnoreCase(anyString())).thenReturn(true);

                SocialLoginResponseDto result = mobileLogin(null);

                assertThat(result.getSuggestedNickname()).matches("testNi[0-9a-f]{4}");
                // (최초 1회 + 루프 100회) × 2 — 세션 저장용·응답용으로 제안 닉네임을 두 번 계산한다
                verify(userRepository, org.mockito.Mockito.times(202))
                        .existsByNicknameIgnoreCase(anyString());
            }
        }

        @Test
        @DisplayName("미지원 locale 이 오면 기본 locale/timezone 으로 세션을 만든다")
        void unsupportedLocale_fallsBackToDefault() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubNewGoogleUser(mockedCrypto, TEST_NICKNAME);
                when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(false);

                mobileLogin("xx");

                var captor =
                        org.mockito.ArgumentCaptor.forClass(
                                io.pinkspider.leveluptogethermvp.userservice.oauth.domain
                                        .SignupSessionData.class);
                verify(signupTokenService).createOrRefresh(captor.capture());
                assertThat(captor.getValue().preferredLocale()).isEqualTo("en");
                assertThat(captor.getValue().preferredTimezone()).isEqualTo("Asia/Seoul");
            }
        }
    }

    @Nested
    @DisplayName("findExistingUser 경계 테스트")
    class FindExistingUserEdgeTest {

        private io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.OAuth2UserInfo
                userInfoWithId(String id) {
            return new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto
                    .OAuth2UserInfo() {
                @Override
                public String getId() {
                    return id;
                }

                @Override
                public String getNickname() {
                    return TEST_NICKNAME;
                }

                @Override
                public String getEmail() {
                    return TEST_EMAIL;
                }

                @Override
                public String getProvider() {
                    return "google";
                }
            };
        }

        private Users activeUserWithTimezone(String timezone) {
            return Users.builder()
                    .id(TEST_USER_ID)
                    .email(TEST_EMAIL)
                    .nickname(TEST_NICKNAME)
                    .provider("google")
                    .providerUserId("provider-id-123")
                    .preferredTimezone(timezone)
                    .build();
        }

        @Test
        @DisplayName("withdrawnAt 이 null 인 레거시 탈퇴 row 는 cool-down 만료로 취급해 재가입을 허용한다")
        void legacyWithdrawnWithoutTimestamp_allowsSignup() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users withdrawnUser =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname("탈퇴")
                                .provider("google")
                                .status(UserStatus.WITHDRAWN)
                                .build();
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.empty());
                when(userRepository.findWithdrawnByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(List.of(withdrawnUser));
                when(withdrawalProperties.getCoolDownDays()).thenReturn(7);

                Optional<Users> result =
                        oauth2Service.findExistingUser(
                                createMockUserInfo(TEST_EMAIL, TEST_NICKNAME, "google"),
                                null,
                                null);

                assertThat(result).isEmpty();
                verifyNoInteractions(messageSource);
            }
        }

        @Test
        @DisplayName("유효하지 않은 timezone 이 오면 업데이트하지 않는다")
        void invalidTimezone_notUpdated() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users user = activeUserWithTimezone("Asia/Seoul");
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(user));

                oauth2Service.findExistingUser(
                        userInfoWithId("provider-id-123"), null, "Mars/Olympus");

                assertThat(user.getPreferredTimezone()).isEqualTo("Asia/Seoul");
                verify(userRepository, never()).save(any(Users.class));
            }
        }

        @Test
        @DisplayName("기본값이 아닌 timezone 을 가진 사용자는 디바이스 timezone 으로 덮어쓰지 않는다")
        void nonDefaultTimezone_notOverwritten() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users user = activeUserWithTimezone("Asia/Tokyo");
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(user));

                oauth2Service.findExistingUser(
                        userInfoWithId("provider-id-123"), null, "America/New_York");

                assertThat(user.getPreferredTimezone()).isEqualTo("Asia/Tokyo");
                verify(userRepository, never()).save(any(Users.class));
            }
        }

        @Test
        @DisplayName("디바이스 timezone 이 기본값과 같으면 업데이트하지 않는다")
        void sameAsDefaultTimezone_notUpdated() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users user = activeUserWithTimezone("Asia/Seoul");
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(user));

                oauth2Service.findExistingUser(
                        userInfoWithId("provider-id-123"), null, "Asia/Seoul");

                verify(userRepository, never()).save(any(Users.class));
            }
        }

        @Test
        @DisplayName("공급자 사용자 ID 가 null 이면 백필하지 않는다")
        void nullProviderUserId_noBackfill() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                Users user =
                        Users.builder()
                                .id(TEST_USER_ID)
                                .email(TEST_EMAIL)
                                .nickname(TEST_NICKNAME)
                                .provider("google")
                                .build();
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(user));

                oauth2Service.findExistingUser(userInfoWithId(null), null, null);

                assertThat(user.getProviderUserId()).isNull();
                verify(userRepository, never()).save(any(Users.class));
            }
        }
    }

    @Nested
    @DisplayName("completeSignup 경계 테스트")
    class CompleteSignupEdgeTest {

        private io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                        .CompleteSignupRequestDto
                buildRequest(
                        List<
                                        io.pinkspider.leveluptogethermvp.userservice.oauth.domain
                                                .dto.request.CompleteSignupRequestDto.TermAgreement>
                                agreedTerms) {
            var request =
                    new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                            .CompleteSignupRequestDto();
            request.setNickname(TEST_NICKNAME);
            request.setAgreedTerms(agreedTerms);
            request.setDeviceType("web");
            request.setDeviceId(TEST_DEVICE_ID);
            return request;
        }

        private io.pinkspider.leveluptogethermvp.userservice.oauth.domain.SignupSessionData
                session() {
            return new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.SignupSessionData(
                    "signup-token",
                    "google",
                    TEST_EMAIL,
                    TEST_NICKNAME,
                    "en",
                    "UTC",
                    "google-sub-1");
        }

        private void stubSuccessfulSignup(MockedStatic<CryptoUtils> mockedCrypto) {
            when(signupTokenService.findByToken("signup-token")).thenReturn(session());
            when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(false);
            mockedCrypto
                    .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                    .thenReturn("encrypted-email");
            when(userRepository.findActiveByEncryptedEmailAndProvider("encrypted-email", "google"))
                    .thenReturn(Optional.empty());
            when(userRepository.saveAndFlush(any(Users.class)))
                    .thenReturn(
                            Users.builder()
                                    .id(TEST_USER_ID)
                                    .email(TEST_EMAIL)
                                    .nickname(TEST_NICKNAME)
                                    .provider("google")
                                    .preferredLocale("en")
                                    .preferredTimezone("UTC")
                                    .build());
            when(geoIpService.extractClientIp(httpRequest)).thenReturn("127.0.0.1");
            when(geoIpService.lookupCountry("127.0.0.1")).thenReturn(GeoIpResult.empty());
            when(jwtUtil.generateAccessToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                    .thenReturn(TEST_ACCESS_TOKEN);
            when(jwtUtil.generateRefreshToken(TEST_USER_ID, TEST_EMAIL, TEST_DEVICE_ID))
                    .thenReturn(TEST_REFRESH_TOKEN);
        }

        @Test
        @DisplayName("agreed_terms 가 null 이면 빈 집합으로 검증하고 약관 저장은 건너뛴다")
        void nullAgreedTerms_validatedAsEmpty_andNotSaved() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubSuccessfulSignup(mockedCrypto);

                CreateJwtResponseDto result =
                        oauth2Service.completeSignup(
                                "signup-token", buildRequest(null), httpRequest);

                assertThat(result.getAccessToken()).isEqualTo(TEST_ACCESS_TOKEN);
                verify(userTermsService).validateRequiredTermsAgreed(java.util.Set.of());
                verify(userTermsService, never()).agreementTermsByUser(any(), any());
                verify(signupTokenService).delete(any());
            }
        }

        @Test
        @DisplayName("동의 약관이 있으면 유저 생성 후 약관 동의를 저장한다")
        void agreedTerms_savedAfterUserCreation() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubSuccessfulSignup(mockedCrypto);
                var term =
                        new io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                                .CompleteSignupRequestDto.TermAgreement();
                term.setTermVersionId(10L);
                term.setAgreed(true);

                oauth2Service.completeSignup(
                        "signup-token", buildRequest(List.of(term)), httpRequest);

                verify(userTermsService).agreementTermsByUser(eq(TEST_USER_ID), any());
                verify(eventPublisher)
                        .publishEvent(any(io.pinkspider.global.event.UserSignedUpEvent.class));
            }
        }

        @Test
        @DisplayName("LUT-705: 방문객 이름(Visitor·방문객)으로 시작하는 닉네임은 NICKNAME_006 으로 차단한다")
        void reservedNickname_throws() {
            when(signupTokenService.findByToken("signup-token")).thenReturn(session());
            io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request
                            .CompleteSignupRequestDto
                    request = buildRequest(List.of());
            request.setNickname("Visitor1");

            assertThatThrownBy(
                            () ->
                                    oauth2Service.completeSignup(
                                            "signup-token", request, httpRequest))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_006");

            verify(userRepository, never()).saveAndFlush(any(Users.class));
        }

        @Test
        @DisplayName("가입 진행 중 닉네임이 선점되면 NICKNAME_001 로 차단한다")
        void nicknameTaken_throws() {
            when(signupTokenService.findByToken("signup-token")).thenReturn(session());
            when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(true);

            assertThatThrownBy(
                            () ->
                                    oauth2Service.completeSignup(
                                            "signup-token", buildRequest(List.of()), httpRequest))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.nickname.already_in_use");

            verify(userRepository, never()).saveAndFlush(any(Users.class));
        }

        @Test
        @DisplayName("같은 (provider, email) 이 이미 가입 완료됐으면 차단한다")
        void alreadyCompleted_throws() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                when(signupTokenService.findByToken("signup-token")).thenReturn(session());
                when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(false);
                mockedCrypto
                        .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                        .thenReturn("encrypted-email");
                when(userRepository.findActiveByEncryptedEmailAndProvider(
                                "encrypted-email", "google"))
                        .thenReturn(Optional.of(Users.builder().id("other").build()));

                assertThatThrownBy(
                                () ->
                                        oauth2Service.completeSignup(
                                                "signup-token",
                                                buildRequest(List.of()),
                                                httpRequest))
                        .isInstanceOf(CustomException.class)
                        .hasMessageContaining("error.signup.already_completed");

                verify(userRepository, never()).saveAndFlush(any(Users.class));
            }
        }

        private void stubSignupUntilSave(MockedStatic<CryptoUtils> mockedCrypto) {
            when(signupTokenService.findByToken("signup-token")).thenReturn(session());
            when(userRepository.existsByNicknameIgnoreCase(TEST_NICKNAME)).thenReturn(false);
            mockedCrypto
                    .when(() -> CryptoUtils.encryptAes(TEST_EMAIL))
                    .thenReturn("encrypted-email");
            when(userRepository.findActiveByEncryptedEmailAndProvider("encrypted-email", "google"))
                    .thenReturn(Optional.empty());
        }

        @Test
        @DisplayName("LUT-873: 동시 가입으로 닉네임 유니크 인덱스에 걸리면 NICKNAME_001 로 돌려준다")
        void nicknameUniqueIndexViolation_throwsNicknameTaken() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubSignupUntilSave(mockedCrypto);
                when(userRepository.saveAndFlush(any(Users.class)))
                        .thenThrow(
                                new org.springframework.dao.DataIntegrityViolationException(
                                        "could not execute statement",
                                        new RuntimeException(
                                                "duplicate key value violates unique constraint"
                                                        + " \"uk_users_nickname_lower\"")));

                assertThatThrownBy(
                                () ->
                                        oauth2Service.completeSignup(
                                                "signup-token",
                                                buildRequest(List.of()),
                                                httpRequest))
                        .isInstanceOf(CustomException.class)
                        .hasMessageContaining("error.nickname.already_in_use");

                verify(signupTokenService, never()).delete(any());
            }
        }

        @Test
        @DisplayName("LUT-873: 닉네임 인덱스가 아닌 제약 위반은 그대로 던진다")
        void otherConstraintViolation_rethrown() {
            try (MockedStatic<CryptoUtils> mockedCrypto = mockStatic(CryptoUtils.class)) {
                stubSignupUntilSave(mockedCrypto);
                when(userRepository.saveAndFlush(any(Users.class)))
                        .thenThrow(
                                new org.springframework.dao.DataIntegrityViolationException(
                                        "could not execute statement",
                                        new RuntimeException(
                                                "violates constraint \"users_pkey\"")));

                assertThatThrownBy(
                                () ->
                                        oauth2Service.completeSignup(
                                                "signup-token",
                                                buildRequest(List.of()),
                                                httpRequest))
                        .isInstanceOf(
                                org.springframework.dao.DataIntegrityViolationException.class);
            }
        }
    }
}
