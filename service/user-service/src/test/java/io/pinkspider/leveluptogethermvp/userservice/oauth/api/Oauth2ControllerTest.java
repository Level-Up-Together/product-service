package io.pinkspider.leveluptogethermvp.userservice.oauth.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.headerWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.userservice.oauth.application.Oauth2Service;
import io.pinkspider.leveluptogethermvp.userservice.oauth.application.SignupTokenService;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.jwt.CreateJwtResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.jwt.OAuth2LoginUriResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.jwt.SocialLoginResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request.CompleteSignupRequestDto;
import io.pinkspider.leveluptogethermvp.userservice.oauth.domain.dto.request.MobileLoginRequestDto;
import io.pinkspider.util.MockUtil;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = Oauth2Controller.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class Oauth2ControllerTest {

    @Autowired protected MockMvc mockMvc;

    @Autowired protected ObjectMapper objectMapper;

    @MockitoBean Oauth2Service oauth2Service;

    @MockitoBean SignupTokenService signupTokenService;

    @Test
    @DisplayName("GET /oauth/uri/{provider} : 소셜로그인사의 로그인 페이지 uri 얻기")
    void getOauth2LoginUri() throws Exception {
        // given
        String mockProvider = "kakao";
        OAuth2LoginUriResponseDto mockOAuth2LoginUriResponseDto =
                MockUtil.readJsonFileToClass(
                        "fixture/userservice/oauth/mockOAuth2LoginUriResponseDto.json",
                        OAuth2LoginUriResponseDto.class);

        when(oauth2Service.getAppleOauthUri(any(), any()))
                .thenReturn(mockOAuth2LoginUriResponseDto);

        when(oauth2Service.getOauth2LoginUri(any(), any()))
                .thenReturn(mockOAuth2LoginUriResponseDto);

        // then
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/oauth/uri/{provider}", mockProvider)
                                        .header("Origin", "https://local.level-up-together.com")
                                        .contentType("application/json;charset=UTF-8"))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "01. provider별 oauth login url",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .description(
                                                                "01. provider별 oauth login url")
                                                        .requestHeaders(
                                                                headerWithName(
                                                                                HttpHeaders
                                                                                        .CONTENT_TYPE)
                                                                        .description(
                                                                                "application/json;"
                                                                                    + " charset=UTF-8"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("code"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("message"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("value"),
                                                                fieldWithPath("value.auth_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("auth_url"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName(
            "POST /oauth/callback/{provider} : 소셜로그인사에서 로그인 완료하면 callback하는 uri, callback되면 자체 jwt"
                    + " 발행")
    void createJwt() throws Exception {
        // given
        String mockProvider = "kakao";
        CreateJwtResponseDto mockCreateJwtResponseDto =
                MockUtil.readJsonFileToClass(
                        "fixture/userservice/oauth/mockCreateJwtResponseDto.json",
                        CreateJwtResponseDto.class);
        SocialLoginResponseDto mockResponse =
                SocialLoginResponseDto.existingUser(mockCreateJwtResponseDto);

        when(oauth2Service.createJwt(any(), any(), any(), any(), any(), any()))
                .thenReturn(mockResponse);

        // then
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/oauth/callback/{provider}", mockProvider)
                                        .contentType("application/json;charset=UTF-8")
                                        .param("code", "code")
                                        .param("id_token", "id_token")
                                        .param("device_type", "device_type")
                                        .param("device_id", "device_id"))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "02. 소셜로그인 인증 후 자체 jwt 만들기",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .description("02. 소셜로그인 인증 후 자체 jwt 만들기")
                                                        .requestHeaders(
                                                                headerWithName(
                                                                                HttpHeaders
                                                                                        .CONTENT_TYPE)
                                                                        .description(
                                                                                "application/json;"
                                                                                    + " charset=UTF-8"))
                                                        .queryParameters(
                                                                parameterWithName("code")
                                                                        .description(
                                                                                "provider로 부터 받은"
                                                                                        + " code")
                                                                        .optional(),
                                                                parameterWithName("id_token")
                                                                        .description(
                                                                                "apple의 경우 id"
                                                                                        + " token")
                                                                        .optional(),
                                                                parameterWithName("device_type")
                                                                        .description(
                                                                                "디바이스 타입 (web, ios,"
                                                                                    + " android")
                                                                        .optional(),
                                                                parameterWithName("device_id")
                                                                        .description(
                                                                                "휴대폰인경우 device id")
                                                                        .optional())
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("code"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("message"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("value"),
                                                                fieldWithPath("value.new_user")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "신규 사용자 여부 (true면"
                                                                                    + " signup_token으로"
                                                                                    + " complete-signup"
                                                                                    + " 호출 필요)"),
                                                                fieldWithPath("value.signup_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "신규 사용자 가입용 임시 토큰"),
                                                                fieldWithPath(
                                                                                "value.suggested_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "OAuth provider에서"
                                                                                    + " 받은 추천 닉네임"),
                                                                fieldWithPath("value.access_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "기존 사용자 JWT access"
                                                                                        + " token"),
                                                                fieldWithPath("value.refresh_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "기존 사용자 JWT refresh"
                                                                                        + " token"),
                                                                fieldWithPath("value.token_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description("token_type"),
                                                                fieldWithPath("value.expires_in")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("expires_in"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description("user_id"),
                                                                fieldWithPath("value.device_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description("device_id"),
                                                                fieldWithPath("value.nickname_set")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("닉네임 설정 여부"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /oauth/mobile/login : 모바일 앱용 소셜 로그인 JWT 발급")
    void mobileLogin() throws Exception {
        // given
        MobileLoginRequestDto requestDto =
                MobileLoginRequestDto.builder()
                        .provider("google")
                        .accessToken("mock_access_token_from_native_sdk")
                        .deviceType("ios")
                        .deviceId("device_uuid_12345")
                        .build();

        CreateJwtResponseDto mockCreateJwtResponseDto =
                MockUtil.readJsonFileToClass(
                        "fixture/userservice/oauth/mockCreateJwtResponseDto.json",
                        CreateJwtResponseDto.class);
        SocialLoginResponseDto mockResponse =
                SocialLoginResponseDto.existingUser(mockCreateJwtResponseDto);

        when(oauth2Service.createJwtFromMobileToken(
                        any(),
                        eq("google"),
                        eq("mock_access_token_from_native_sdk"),
                        eq("ios"),
                        eq("device_uuid_12345"),
                        any(),
                        any(),
                        any(),
                        any()))
                .thenReturn(mockResponse);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post("/oauth/mobile/login")
                                        .contentType("application/json;charset=UTF-8")
                                        .content(objectMapper.writeValueAsString(requestDto)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "03. 모바일 앱용 소셜 로그인 JWT 발급",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .description(
                                                                "03. 모바일 앱용 소셜 로그인 JWT 발급 - 네이티브"
                                                                    + " SDK에서 받은"
                                                                    + " access_token/id_token을 직접"
                                                                    + " 전달받아 JWT 발급")
                                                        .requestHeaders(
                                                                headerWithName(
                                                                                HttpHeaders
                                                                                        .CONTENT_TYPE)
                                                                        .description(
                                                                                "application/json;"
                                                                                    + " charset=UTF-8"))
                                                        .requestFields(
                                                                fieldWithPath("provider")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "OAuth 제공자 (google,"
                                                                                    + " kakao,"
                                                                                    + " apple)"),
                                                                fieldWithPath("access_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "네이티브 SDK에서 받은"
                                                                                    + " access_token"
                                                                                    + " (Apple의 경우"
                                                                                    + " id_token)"),
                                                                fieldWithPath("device_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "디바이스 타입 (ios,"
                                                                                    + " android)")
                                                                        .optional(),
                                                                fieldWithPath("device_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("디바이스 고유 ID")
                                                                        .optional(),
                                                                fieldWithPath("preferred_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "선호 언어 (ko, en, ar,"
                                                                                        + " ja)")
                                                                        .optional(),
                                                                fieldWithPath("preferred_timezone")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "선호 타임존 IANA ID"
                                                                                    + " (e.g.,"
                                                                                    + " Asia/Seoul,"
                                                                                    + " Asia/Tokyo)")
                                                                        .optional(),
                                                                fieldWithPath("authorization_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "Apple 전용 -"
                                                                                    + " authorization"
                                                                                    + " code (서버가"
                                                                                    + " refresh"
                                                                                    + " token 교환 후"
                                                                                    + " 탈퇴 시"
                                                                                    + " revoke에 사용,"
                                                                                    + " LUT-477)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "authorization_code_redirect_uri")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "Apple Android 전용 -"
                                                                                    + " code 발급 시"
                                                                                    + " 사용한 redirect_uri"
                                                                                    + " (iOS 네이티브는"
                                                                                    + " 미전송,"
                                                                                    + " LUT-477)")
                                                                        .optional())
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("응답 데이터"),
                                                                fieldWithPath("value.new_user")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "신규 사용자 여부 (true면"
                                                                                    + " signup_token으로"
                                                                                    + " complete-signup"
                                                                                    + " 호출 필요)"),
                                                                fieldWithPath("value.signup_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "신규 사용자 가입용 임시 토큰"),
                                                                fieldWithPath(
                                                                                "value.suggested_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "OAuth provider에서"
                                                                                    + " 받은 추천 닉네임"),
                                                                fieldWithPath("value.access_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "JWT Access Token"
                                                                                    + " (기존 사용자)"),
                                                                fieldWithPath("value.refresh_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "JWT Refresh Token"
                                                                                    + " (기존 사용자)"),
                                                                fieldWithPath("value.token_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "토큰 타입 (Bearer)"),
                                                                fieldWithPath("value.expires_in")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "만료까지 남은 시간 (초)"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description("사용자 ID"),
                                                                fieldWithPath("value.device_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description("디바이스 ID"),
                                                                fieldWithPath("value.nickname_set")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("닉네임 설정 여부"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /oauth/complete-signup : 회원가입 최종 완료 (닉네임·약관·유입 채널 → users INSERT, JWT 발급)")
    void completeSignup() throws Exception {
        // given
        CompleteSignupRequestDto requestDto = new CompleteSignupRequestDto();
        requestDto.setNickname("새유저");
        CompleteSignupRequestDto.TermAgreement term = new CompleteSignupRequestDto.TermAgreement();
        term.setTermVersionId(1L);
        term.setAgreed(true);
        requestDto.setAgreedTerms(List.of(term));
        requestDto.setDeviceType("web");
        requestDto.setDeviceId("device_uuid_12345");
        requestDto.setPreferredLocale("ko");
        // LUT-599: 유입 채널 원천 (optional)
        requestDto.setUtmSource("insta");
        requestDto.setUtmMedium("cpc");
        requestDto.setUtmCampaign("oct");
        requestDto.setInviteCode("ABC123");

        CreateJwtResponseDto mockResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/userservice/oauth/mockCreateJwtResponseDto.json",
                        CreateJwtResponseDto.class);
        when(oauth2Service.completeSignup(
                        eq("signup-token-123"), any(CompleteSignupRequestDto.class), any()))
                .thenReturn(mockResponse);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post("/oauth/complete-signup")
                                        .header("X-Signup-Token", "signup-token-123")
                                        .contentType("application/json;charset=UTF-8")
                                        .content(objectMapper.writeValueAsString(requestDto)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "04. 회원가입 최종 완료",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .description(
                                                                "04. 회원가입 최종 완료 - signup token +"
                                                                    + " 닉네임 + 약관 동의(+ 유입 채널"
                                                                    + " LUT-599)를 받아 users INSERT,"
                                                                    + " JWT 발급")
                                                        .requestHeaders(
                                                                headerWithName("X-Signup-Token")
                                                                        .description(
                                                                                "OAuth 콜백에서 받은"
                                                                                        + " signup"
                                                                                        + " token"),
                                                                headerWithName(
                                                                                HttpHeaders
                                                                                        .CONTENT_TYPE)
                                                                        .description(
                                                                                "application/json;"
                                                                                    + " charset=UTF-8"))
                                                        .requestFields(
                                                                fieldWithPath("nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("닉네임 (2~10자)"),
                                                                fieldWithPath("agreed_terms")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("약관 동의 목록"),
                                                                fieldWithPath(
                                                                                "agreed_terms[].term_version_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("약관 버전 ID"),
                                                                fieldWithPath(
                                                                                "agreed_terms[].is_agreed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("동의 여부"),
                                                                fieldWithPath(
                                                                                "agreed_terms[].locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "LUT-950 (선택): 동의할"
                                                                                    + " 때 보여 준 약관"
                                                                                    + " 언어 — 약관 목록의"
                                                                                    + " content_locale")
                                                                        .optional(),
                                                                fieldWithPath("device_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "디바이스 타입 (web, ios,"
                                                                                    + " ipad,"
                                                                                    + " android)")
                                                                        .optional(),
                                                                fieldWithPath("device_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("디바이스 고유 ID")
                                                                        .optional(),
                                                                fieldWithPath("preferred_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "디바이스 언어 (ko, en,"
                                                                                    + " ja, ar)")
                                                                        .optional(),
                                                                fieldWithPath("utm_source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "LUT-599"
                                                                                    + " first-touch"
                                                                                    + " utm_source"
                                                                                    + " (100자, 채널"
                                                                                    + " 결정에 사용)")
                                                                        .optional(),
                                                                fieldWithPath("utm_medium")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "LUT-599 utm_medium"
                                                                                        + " (100자)")
                                                                        .optional(),
                                                                fieldWithPath("utm_campaign")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "LUT-599"
                                                                                    + " utm_campaign"
                                                                                    + " (100자)")
                                                                        .optional(),
                                                                fieldWithPath("invite_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "LUT-599 길드 초대 코드"
                                                                                    + " (50자, 있으면"
                                                                                    + " 채널 invite)")
                                                                        .optional())
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("JWT 발급 결과"),
                                                                fieldWithPath("value.access_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("액세스 토큰"),
                                                                fieldWithPath("value.refresh_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("리프레시 토큰"),
                                                                fieldWithPath("value.token_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "토큰 타입 (Bearer)"),
                                                                fieldWithPath("value.expired_time")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("만료 시각")
                                                                        .optional(),
                                                                fieldWithPath("value.expires_in")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("만료까지 초"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("유저 ID"),
                                                                fieldWithPath("value.device_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("디바이스 ID"),
                                                                fieldWithPath("value.nickname_set")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("닉네임 설정 여부"))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.user_id").value("userId"));
    }

    @Test
    @DisplayName("POST /oauth/mobile/login : 필수 파라미터 누락 시 400 에러")
    void mobileLogin_missingRequiredFields() throws Exception {
        // given - provider 누락
        MobileLoginRequestDto requestDto =
                MobileLoginRequestDto.builder().accessToken("mock_access_token").build();

        // when & then
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/oauth/mobile/login")
                                .contentType("application/json;charset=UTF-8")
                                .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());
    }

    @Test
    @DisplayName("POST /oauth/mobile/login : accessToken 누락 시 400 에러")
    void mobileLogin_missingAccessToken() throws Exception {
        // given - accessToken 누락
        MobileLoginRequestDto requestDto =
                MobileLoginRequestDto.builder().provider("google").build();

        // when & then
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/oauth/mobile/login")
                                .contentType("application/json;charset=UTF-8")
                                .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("LUT-652: 콜백의 인가 code·id_token 은 로그에 남기지 않는다 (공급자만 기록)")
    void createJwt_doesNotLogCodeOrIdToken(CapturedOutput output) throws Exception {
        when(oauth2Service.createJwt(any(), any(), any(), any(), any(), any()))
                .thenReturn(
                        SocialLoginResponseDto.existingUser(
                                MockUtil.readJsonFileToClass(
                                        "fixture/userservice/oauth/mockCreateJwtResponseDto.json",
                                        CreateJwtResponseDto.class)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/oauth/callback/{provider}", "kakao")
                                .param("code", "LUT652-SECRET-CODE")
                                .param("id_token", "LUT652-SECRET-ID-TOKEN"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        // 같은 로거의 INFO 가 실제로 찍히는 환경임을 먼저 확인 — 아니면 아래 단언이 무의미하다
        assertThat(output).contains("provider=kakao");
        assertThat(output).doesNotContain("LUT652-SECRET-CODE");
        assertThat(output).doesNotContain("LUT652-SECRET-ID-TOKEN");
    }
}
