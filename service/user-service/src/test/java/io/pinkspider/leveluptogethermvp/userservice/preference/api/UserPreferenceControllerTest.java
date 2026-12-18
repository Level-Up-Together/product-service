package io.pinkspider.leveluptogethermvp.userservice.preference.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.userservice.preference.application.UserUiPreferenceService;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceRequest;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceResponse;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = UserPreferenceController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserPreferenceControllerTest {

    private static final String MOCK_USER_ID = "test-user-123";

    private static final String AUTO_TRANSLATE_RESPONSE_DESC =
            "자동 번역 — 사용자 글(피드·댓글·길드 글)의 번역문을 기본으로 보여 줄지 (기본 true, 화면 표시만"
                    + " 바뀌고 응답의 translation 은 이 값과 상관없이 실림, LUT-893)";

    private static final String OFFER_DISMISS_COUNT_DESC =
            "레벨업 구독 권유 — 구독 화면의 '나중에' 를 누른 횟수 (기본 0)";
    private static final String OFFER_LAST_AUTO_AT_DESC =
            "레벨업 구독 권유 — 구독 화면에 마지막으로 자동 이동한 시각 (UTC). 한 번도 없으면 null 이고, null 이어도" + " 필드는 늘 있다";
    private static final String OFFER_SHOWN_LEVELS_DESC =
            "레벨업 구독 권유 — 이미 권유한 레벨 목록, 오름차순 (기본 빈 배열)";

    private static final LocalDateTime OFFER_AUTO_AT = LocalDateTime.of(2026, 12, 18, 1, 23, 45);

    @Autowired protected MockMvc mockMvc;

    @Autowired protected ObjectMapper objectMapper;

    @MockitoBean private UserUiPreferenceService preferenceService;

    @Test
    @DisplayName("GET /api/v1/users/me/preferences : UI 환경설정 조회")
    void getPreferencesTest() throws Exception {
        // given
        when(preferenceService.getPreferences(anyString()))
                .thenReturn(
                        new UserUiPreferenceResponse(
                                true,
                                List.of(3L, 7L),
                                true,
                                false,
                                List.of(),
                                true,
                                1,
                                OFFER_AUTO_AT,
                                List.of(2L, 10L)));

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/users/me/preferences")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "UI환경설정-01. UI 환경설정 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("User Preference")
                                                        .description(
                                                                "유저 UI 환경설정 조회 — 저장값 없는 유저는 기본값으로"
                                                                    + " 응답 (LUT-437, JWT 토큰 인증 필요)")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("UI 환경설정"),
                                                                fieldWithPath(
                                                                                "value.mission_completed_section_collapsed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "나의 미션 '오늘 완료한 미션'"
                                                                                    + " 섹션 접힘 여부"
                                                                                    + " (기본 false)"),
                                                                fieldWithPath(
                                                                                "value.home_feed_category_ids")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "홈 피드 카테고리 필터 ID 목록"
                                                                                    + " — 빈 배열=전체"
                                                                                    + " (LUT-548)"),
                                                                fieldWithPath(
                                                                                "value.tower_auto_seat")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "탑 자동 착석 — 탑 밖에서"
                                                                                    + " 미션을 시작하면 탑에"
                                                                                    + " 앉힘 (기본"
                                                                                    + " true,"
                                                                                    + " LUT-632)"),
                                                                fieldWithPath(
                                                                                "value.tower_auto_seat_notice_seen")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "탑 자동 착석 첫 안내를 봤는지"
                                                                                    + " (기본 false,"
                                                                                    + " LUT-632/713)"),
                                                                fieldWithPath(
                                                                                "value.mission_collapsed_guild_ids")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "나의 미션에서 접어 둔 길드"
                                                                                    + " 묶음의 길드 ID"
                                                                                    + " (빈 배열 = 모두"
                                                                                    + " 펼침, LUT-877)"),
                                                                fieldWithPath(
                                                                                "value.auto_translate")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                AUTO_TRANSLATE_RESPONSE_DESC),
                                                                fieldWithPath(
                                                                                "value.subscription_offer_dismiss_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                OFFER_DISMISS_COUNT_DESC),
                                                                fieldWithPath(
                                                                                "value.subscription_offer_last_auto_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                OFFER_LAST_AUTO_AT_DESC)
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.subscription_offer_shown_levels")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                OFFER_SHOWN_LEVELS_DESC))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                // LUT-893: 저장값이 없으면 자동 번역은 켬
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.auto_translate").value(true))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.subscription_offer_dismiss_count")
                                .value(1))
                // 시각은 이 프로젝트의 다른 시각 필드처럼 UTC + Z 로 나간다
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.subscription_offer_last_auto_at")
                                .value("2026-12-18T01:23:45Z"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.subscription_offer_shown_levels[0]")
                                .value(2))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.subscription_offer_shown_levels[1]")
                                .value(10));
    }

    @Test
    @DisplayName(
            "GET /api/v1/users/me/preferences : 권유 기록이 없어도 세 필드를 늘 싣는다 — 횟수 0, 시각 null, 빈 목록"
                    + " (웹이 필드가 있는지로 새 서버를 알아본다)")
    void getPreferences_defaults_alwaysIncludeOfferFields() throws Exception {
        when(preferenceService.getPreferences(anyString()))
                .thenReturn(UserUiPreferenceResponse.defaults());

        String body =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/users/me/preferences")
                                        .with(user(MOCK_USER_ID)))
                        .andExpect(MockMvcResultMatchers.status().isOk())
                        .andExpect(
                                MockMvcResultMatchers.jsonPath(
                                                "$.value.subscription_offer_dismiss_count")
                                        .value(0))
                        .andExpect(
                                MockMvcResultMatchers.jsonPath(
                                                "$.value.subscription_offer_shown_levels")
                                        .isEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        // 값이 null 이어도 키가 빠지지 않는다
        assertThat(body).contains("\"subscription_offer_last_auto_at\":null");
        assertThat(body).contains("\"subscription_offer_shown_levels\":[]");
    }

    @Test
    @DisplayName(
            "PUT /api/v1/users/me/preferences : 웹의 자동 이동 기록 — 레벨 목록과 시각(UTC, 시간대 표시 없음)만 오면"
                    + " 횟수는 null(변경 없음)로 넘긴다")
    void updatePreferences_offerShownWithAutoAt() throws Exception {
        when(preferenceService.updatePreferences(anyString(), any(UserUiPreferenceRequest.class)))
                .thenReturn(
                        new UserUiPreferenceResponse(
                                false,
                                List.of(),
                                true,
                                false,
                                List.of(),
                                true,
                                0,
                                OFFER_AUTO_AT,
                                List.of(2L)));

        String body =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.put("/api/v1/users/me/preferences")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"subscription_offer_shown_levels\":[2],"
                                                        + "\"subscription_offer_last_auto_at\":"
                                                        + "\"2026-12-18T01:23:45\"}"))
                        .andExpect(MockMvcResultMatchers.status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        // PUT 응답에도 세 필드가 다 있다
        assertThat(body).contains("\"subscription_offer_dismiss_count\":0");
        assertThat(body).contains("\"subscription_offer_last_auto_at\":\"2026-12-18T01:23:45Z\"");
        assertThat(body).contains("\"subscription_offer_shown_levels\":[2]");

        ArgumentCaptor<UserUiPreferenceRequest> captor =
                ArgumentCaptor.forClass(UserUiPreferenceRequest.class);
        verify(preferenceService).updatePreferences(eq(MOCK_USER_ID), captor.capture());
        assertThat(captor.getValue().getSubscriptionOfferShownLevels()).containsExactly(2L);
        assertThat(captor.getValue().getSubscriptionOfferLastAutoAt()).isEqualTo(OFFER_AUTO_AT);
        assertThat(captor.getValue().getSubscriptionOfferDismissCount()).isNull();
        assertThat(captor.getValue().getAutoTranslate()).isNull();
    }

    @Test
    @DisplayName(
            "PUT /api/v1/users/me/preferences : 웹의 '나중에' 기록 — 횟수만 오면 레벨·시각은 null(변경 없음)로"
                    + " 넘기고, 응답의 시각이 null 이어도 필드는 있다")
    void updatePreferences_offerDismissCountOnly() throws Exception {
        when(preferenceService.updatePreferences(anyString(), any(UserUiPreferenceRequest.class)))
                .thenReturn(
                        new UserUiPreferenceResponse(
                                false, List.of(), true, false, List.of(), true, 1, null,
                                List.of()));

        String body =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.put("/api/v1/users/me/preferences")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"subscription_offer_dismiss_count\":1}"))
                        .andExpect(MockMvcResultMatchers.status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        assertThat(body).contains("\"subscription_offer_dismiss_count\":1");
        assertThat(body).contains("\"subscription_offer_last_auto_at\":null");

        ArgumentCaptor<UserUiPreferenceRequest> captor =
                ArgumentCaptor.forClass(UserUiPreferenceRequest.class);
        verify(preferenceService).updatePreferences(eq(MOCK_USER_ID), captor.capture());
        assertThat(captor.getValue().getSubscriptionOfferDismissCount()).isEqualTo(1L);
        assertThat(captor.getValue().getSubscriptionOfferShownLevels()).isNull();
        assertThat(captor.getValue().getSubscriptionOfferLastAutoAt()).isNull();
    }

    @Test
    @DisplayName("PUT /api/v1/users/me/preferences : 시각 끝에 Z 가 붙어도(서버가 내려 준 모양 그대로) UTC 로 받는다")
    void updatePreferences_offerAutoAt_acceptsUtcSuffix() throws Exception {
        when(preferenceService.updatePreferences(anyString(), any(UserUiPreferenceRequest.class)))
                .thenReturn(UserUiPreferenceResponse.defaults());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/v1/users/me/preferences")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"subscription_offer_last_auto_at\":"
                                                + "\"2026-12-18T01:23:45Z\"}"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        ArgumentCaptor<UserUiPreferenceRequest> captor =
                ArgumentCaptor.forClass(UserUiPreferenceRequest.class);
        verify(preferenceService).updatePreferences(eq(MOCK_USER_ID), captor.capture());
        assertThat(captor.getValue().getSubscriptionOfferLastAutoAt()).isEqualTo(OFFER_AUTO_AT);
    }

    @Test
    @DisplayName("PUT /api/v1/users/me/preferences : 터무니없이 큰 횟수도 형식 오류가 아니다 — 서비스가 상한으로 맞춘다")
    void updatePreferences_offerHugeDismissCount_isAccepted() throws Exception {
        when(preferenceService.updatePreferences(anyString(), any(UserUiPreferenceRequest.class)))
                .thenReturn(UserUiPreferenceResponse.defaults());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/v1/users/me/preferences")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"subscription_offer_dismiss_count\":99999999999}"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        ArgumentCaptor<UserUiPreferenceRequest> captor =
                ArgumentCaptor.forClass(UserUiPreferenceRequest.class);
        verify(preferenceService).updatePreferences(eq(MOCK_USER_ID), captor.capture());
        assertThat(captor.getValue().getSubscriptionOfferDismissCount()).isEqualTo(99_999_999_999L);
    }

    @Test
    @DisplayName("PUT /api/v1/users/me/preferences : 읽을 수 없는 시각·숫자가 아닌 횟수는 400 — 저장하지 않는다")
    void updatePreferences_offerMalformedValues_badRequest() throws Exception {
        for (String content :
                List.of(
                        "{\"subscription_offer_last_auto_at\":\"어제\"}",
                        "{\"subscription_offer_last_auto_at\":\"2026-12-18T10:23:45+09:00\"}",
                        "{\"subscription_offer_dismiss_count\":\"많이\"}")) {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put("/api/v1/users/me/preferences")
                                    .with(user(MOCK_USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(content))
                    .andExpect(MockMvcResultMatchers.status().isBadRequest());
        }

        verify(preferenceService, never())
                .updatePreferences(anyString(), any(UserUiPreferenceRequest.class));
    }

    @Test
    @DisplayName(
            "PUT /api/v1/users/me/preferences : auto_translate 를 보내지 않으면 null(변경 없음)로 서비스에 넘긴다")
    void updatePreferences_withoutAutoTranslate_passesNull() throws Exception {
        when(preferenceService.updatePreferences(anyString(), any(UserUiPreferenceRequest.class)))
                .thenReturn(
                        new UserUiPreferenceResponse(
                                true, List.of(), true, false, List.of(), false));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/v1/users/me/preferences")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"mission_completed_section_collapsed\":true}"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                // 기존에 꺼 둔 값이 그대로 응답된다
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.auto_translate").value(false));

        ArgumentCaptor<UserUiPreferenceRequest> captor =
                ArgumentCaptor.forClass(UserUiPreferenceRequest.class);
        verify(preferenceService).updatePreferences(eq(MOCK_USER_ID), captor.capture());
        assertThat(captor.getValue().getAutoTranslate()).isNull();
        assertThat(captor.getValue().getMissionCompletedSectionCollapsed()).isTrue();
    }

    @Test
    @DisplayName("PUT /api/v1/users/me/preferences : UI 환경설정 부분 업데이트")
    void updatePreferencesTest() throws Exception {
        // given
        UserUiPreferenceRequest request =
                UserUiPreferenceRequest.builder()
                        .missionCompletedSectionCollapsed(true)
                        .homeFeedCategoryIds(List.of(3L, 7L))
                        .missionCollapsedGuildIds(List.of(12L, 30L))
                        .autoTranslate(false)
                        .subscriptionOfferDismissCount(1L)
                        .subscriptionOfferLastAutoAt(OFFER_AUTO_AT)
                        .subscriptionOfferShownLevels(List.of(2L, 10L))
                        .build();

        when(preferenceService.updatePreferences(anyString(), any(UserUiPreferenceRequest.class)))
                .thenReturn(
                        new UserUiPreferenceResponse(
                                true,
                                List.of(3L, 7L),
                                true,
                                false,
                                List.of(12L, 30L),
                                false,
                                1,
                                OFFER_AUTO_AT,
                                List.of(2L, 10L)));

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.put("/api/v1/users/me/preferences")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "UI환경설정-02. UI 환경설정 수정",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("User Preference")
                                                        .description(
                                                                "유저 UI 환경설정 부분 업데이트 — 전송한 필드만 변경,"
                                                                    + " null/미전송 필드는 유지 (LUT-437,"
                                                                    + " JWT 토큰 인증 필요)")
                                                        .requestFields(
                                                                fieldWithPath(
                                                                                "mission_completed_section_collapsed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "나의 미션 '오늘 완료한 미션'"
                                                                                    + " 섹션 접힘 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "home_feed_category_ids")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "홈 피드 카테고리 필터 ID 목록"
                                                                                    + " — null=변경"
                                                                                    + " 없음, 빈"
                                                                                    + " 배열=전체, 미존재"
                                                                                    + " ID 는 무시"
                                                                                    + " (LUT-548)")
                                                                        .optional(),
                                                                fieldWithPath("tower_auto_seat")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "탑 자동 착석 (null=변경"
                                                                                    + " 없음, LUT-632)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "tower_auto_seat_notice_seen")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "탑 자동 착석 첫 안내 확인"
                                                                                    + " (null=변경"
                                                                                    + " 없음, LUT-632)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "mission_collapsed_guild_ids")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "나의 미션에서 접어 둔 길드"
                                                                                    + " 묶음의 길드 ID —"
                                                                                    + " null=변경 없음,"
                                                                                    + " 빈 배열=모두 펼침,"
                                                                                    + " 통째로 바꾼다"
                                                                                    + " (LUT-877)")
                                                                        .optional(),
                                                                fieldWithPath("auto_translate")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "자동 번역 — 사용자 글의"
                                                                                    + " 번역문을 기본으로"
                                                                                    + " 보여 줄지"
                                                                                    + " (null=변경"
                                                                                    + " 없음, LUT-893)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "subscription_offer_dismiss_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "레벨업 구독 권유 — '나중에'"
                                                                                    + " 를 누른 횟수."
                                                                                    + " null=변경 없음,"
                                                                                    + " 보낸 값으로"
                                                                                    + " 바꾼다(음수는 0,"
                                                                                    + " 9999 초과는"
                                                                                    + " 9999 로 맞춤)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "subscription_offer_last_auto_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "레벨업 구독 권유 — 마지막 자동"
                                                                                    + " 이동 시각. UTC,"
                                                                                    + " 시간대 표시 없이"
                                                                                    + " (2026-12-18T01:23:45,"
                                                                                    + " 끝의 Z 는 받음)."
                                                                                    + " null=변경 없음,"
                                                                                    + " 초 아래는 버림")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "subscription_offer_shown_levels")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "레벨업 구독 권유 — 이미 권유한"
                                                                                    + " 레벨 목록."
                                                                                    + " null=변경 없음,"
                                                                                    + " 빈 배열=없음,"
                                                                                    + " 통째로 바꾼다."
                                                                                    + " 1~99999 밖의"
                                                                                    + " 값·중복은 빼고"
                                                                                    + " 오름차순으로 저장"
                                                                                    + " (300개 초과면"
                                                                                    + " 높은 레벨 쪽을"
                                                                                    + " 남김)")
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
                                                                        .description(
                                                                                "변경 후 UI 환경설정"),
                                                                fieldWithPath(
                                                                                "value.mission_completed_section_collapsed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "나의 미션 '오늘 완료한 미션'"
                                                                                    + " 섹션 접힘 여부"),
                                                                fieldWithPath(
                                                                                "value.home_feed_category_ids")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "홈 피드 카테고리 필터 ID 목록"
                                                                                    + " — 빈 배열=전체"
                                                                                    + " (LUT-548)"),
                                                                fieldWithPath(
                                                                                "value.tower_auto_seat")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "탑 자동 착석 — 탑 밖에서"
                                                                                    + " 미션을 시작하면 탑에"
                                                                                    + " 앉힘 (기본"
                                                                                    + " true,"
                                                                                    + " LUT-632)"),
                                                                fieldWithPath(
                                                                                "value.tower_auto_seat_notice_seen")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "탑 자동 착석 첫 안내를 봤는지"
                                                                                    + " (기본 false,"
                                                                                    + " LUT-632/713)"),
                                                                fieldWithPath(
                                                                                "value.mission_collapsed_guild_ids")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "나의 미션에서 접어 둔 길드"
                                                                                    + " 묶음의 길드 ID"
                                                                                    + " (빈 배열 = 모두"
                                                                                    + " 펼침, LUT-877)"),
                                                                fieldWithPath(
                                                                                "value.auto_translate")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                AUTO_TRANSLATE_RESPONSE_DESC),
                                                                fieldWithPath(
                                                                                "value.subscription_offer_dismiss_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                OFFER_DISMISS_COUNT_DESC),
                                                                fieldWithPath(
                                                                                "value.subscription_offer_last_auto_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                OFFER_LAST_AUTO_AT_DESC)
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.subscription_offer_shown_levels")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                OFFER_SHOWN_LEVELS_DESC))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.auto_translate").value(false));

        // LUT-893: 요청의 auto_translate 가 서비스까지 그대로 간다
        ArgumentCaptor<UserUiPreferenceRequest> captor =
                ArgumentCaptor.forClass(UserUiPreferenceRequest.class);
        verify(preferenceService).updatePreferences(eq(MOCK_USER_ID), captor.capture());
        assertThat(captor.getValue().getAutoTranslate()).isFalse();
    }
}
