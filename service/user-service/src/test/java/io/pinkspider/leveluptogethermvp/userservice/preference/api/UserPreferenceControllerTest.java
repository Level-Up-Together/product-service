package io.pinkspider.leveluptogethermvp.userservice.preference.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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

    @Autowired protected MockMvc mockMvc;

    @Autowired protected ObjectMapper objectMapper;

    @MockitoBean private UserUiPreferenceService preferenceService;

    @Test
    @DisplayName("GET /api/v1/users/me/preferences : UI 환경설정 조회")
    void getPreferencesTest() throws Exception {
        // given
        when(preferenceService.getPreferences(anyString()))
                .thenReturn(new UserUiPreferenceResponse(true, List.of(3L, 7L)));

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
                                                                                AUTO_TRANSLATE_RESPONSE_DESC))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                // LUT-893: 저장값이 없으면 자동 번역은 켬
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.auto_translate").value(true));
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
                        .build();

        when(preferenceService.updatePreferences(anyString(), any(UserUiPreferenceRequest.class)))
                .thenReturn(
                        new UserUiPreferenceResponse(
                                true, List.of(3L, 7L), true, false, List.of(12L, 30L), false));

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
                                                                                AUTO_TRANSLATE_RESPONSE_DESC))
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
