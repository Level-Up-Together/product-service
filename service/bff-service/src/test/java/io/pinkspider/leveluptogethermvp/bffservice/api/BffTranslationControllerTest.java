package io.pinkspider.leveluptogethermvp.bffservice.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.headerWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationRequest;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationResponse;
import io.pinkspider.leveluptogethermvp.bffservice.application.BffMessageTranslationService;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = BffTranslationController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("BffTranslationController 테스트 (LUT-894)")
class BffTranslationControllerTest {

    private static final String MOCK_USER_ID = "test-user-123";
    private static final String TAG = "Translation";

    @Autowired MockMvc mockMvc;
    @MockitoBean BffMessageTranslationService messageTranslationService;

    @Test
    @DisplayName("POST /api/v1/translations : 길드 채팅 묶음 번역")
    void translateGuildChat() throws Exception {
        when(messageTranslationService.translate(any(), eq(MOCK_USER_ID), eq("ko")))
                .thenReturn(
                        new MessageTranslationResponse(
                                List.of(
                                        new MessageTranslationResponse.Item(
                                                "456",
                                                TranslationInfo.translated(
                                                        "오늘도 같이 달려요!", "ja", "ko")),
                                        new MessageTranslationResponse.Item(
                                                "457", TranslationInfo.notTranslated("ko")))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/translations")
                                .with(user(MOCK_USER_ID))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
{"type":"GUILD_CHAT","scope_id":123,"ids":["456","457","999"]}
"""))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "번역-01. 채팅 묶음 번역",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "LUT-894: 길드 채팅·DM·탑 채팅 메시지를 읽는 사람"
                                                            + " 언어(Accept-Language)로 묶어 번역한다 — 실시간"
                                                            + " 전송은 원문 그대로, 화면에 보이는 메시지(DM 은 '번역"
                                                            + " 보기' 를 누른 메시지)만 웹이 모아 부른다. 권한: 길드 채팅"
                                                            + " = 그 길드 활성 멤버, DM = 그 대화 당사자(길드원), 탑"
                                                            + " 채팅 = 그 방 점유자(방문객은 visitor_key)."
                                                            + " 비로그인은 탑 채팅만(나머지 401 000202), 권한 없음"
                                                            + " 403 000203, 형식 오류·ids 50개 초과 400"
                                                            + " 000201, 로그인 유저 1분 60회 초과 429. 그 방에"
                                                            + " 없거나 삭제됐거나 이력에서 사라진 메시지는 그 항목만 빠진다."
                                                            + " 번역 규칙(같은 언어 건너뛰기·글자 2개 기준·캐시)은 피드와"
                                                            + " 같다")
                                                .requestHeaders(
                                                        headerWithName(HttpHeaders.ACCEPT_LANGUAGE)
                                                                .description(
                                                                        "읽는 사람 언어 (ko·en·ja·ar, 없거나"
                                                                                + " 모르는 언어면 en)")
                                                                .optional(),
                                                        headerWithName("X-Content-Language")
                                                                .description(
                                                                        "LUT-895: 4개 밖 기기·브라우저 언어"
                                                                            + " (BCP-47, 예"
                                                                            + " es·es-MX·zh-TW) —"
                                                                            + " 있으면 Accept-Language"
                                                                            + " 대신 이 언어로 번역한다(es-MX"
                                                                            + " → es, zh-Hant →"
                                                                            + " zh-TW). 형식이 틀렸거나"
                                                                            + " Google 이 지원하지 않는"
                                                                            + " 언어면 무시. 피드·길드·미션"
                                                                            + " 조회에도 같다")
                                                                .optional())
                                                .requestFields(
                                                        fieldWithPath("type")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "GUILD_CHAT · DM ·"
                                                                                + " TOWER_CHAT"),
                                                        fieldWithPath("scope_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "GUILD_CHAT = 길드 ID, DM ="
                                                                            + " 대화방 ID, TOWER_CHAT"
                                                                            + " = 탑 인스턴스 ID"),
                                                        fieldWithPath("ids")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "메시지 ID (문자열 — 탑 채팅 ID 가"
                                                                            + " 문자열이라 통일), 1~50개"),
                                                        fieldWithPath("visitor_key")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "탑 방문객(비로그인)의 세션 키 —"
                                                                                + " TOWER_CHAT 에서만")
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
                                                                .description("번역 결과"),
                                                        fieldWithPath("value.items[]")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "메시지별 번역 — 요청한 ID 순서, 없는"
                                                                                + " 메시지는 빠진다"),
                                                        fieldWithPath("value.items[].id")
                                                                .type(JsonFieldType.STRING)
                                                                .description("메시지 ID"),
                                                        fieldWithPath("value.items[].translation")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description(
                                                                        "번역 (피드와 같은 모양, 제목 없음)"),
                                                        fieldWithPath(
                                                                        "value.items[].translation.content")
                                                                .type(JsonFieldType.STRING)
                                                                .description("번역문 (번역했을 때만)")
                                                                .optional(),
                                                        fieldWithPath(
                                                                        "value.items[].translation.source_locale")
                                                                .type(JsonFieldType.STRING)
                                                                .description("원문 언어 (모르면 없음)")
                                                                .optional(),
                                                        fieldWithPath(
                                                                        "value.items[].translation.target_locale")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "번역한 언어 —"
                                                                            + " X-Content-Language"
                                                                            + " 가 있으면 그 언어, 없으면"
                                                                            + " Accept-Language"
                                                                            + " (번역했을 때만)")
                                                                .optional(),
                                                        fieldWithPath(
                                                                        "value.items[].translation.is_translated")
                                                                .type(JsonFieldType.BOOLEAN)
                                                                .description(
                                                                        "번역했는가 — 같은 언어·글자 2개"
                                                                            + " 미만·사진만이면 false"))
                                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.items[0].id").value("456"))
                .andExpect(jsonPath("$.value.items[0].translation.is_translated").value(true))
                .andExpect(jsonPath("$.value.items[1].translation.is_translated").value(false));
    }

    @Test
    @DisplayName("LUT-895: X-Content-Language 가 있으면 번역 대상 언어가 그 언어가 된다 (요청이 끝나면 비운다)")
    void contentLanguageHeader() throws Exception {
        AtomicReference<String> target = new AtomicReference<>();
        when(messageTranslationService.translate(any(), eq(MOCK_USER_ID), eq("en")))
                .thenAnswer(
                        inv -> {
                            target.set(ContentLocaleContextHolder.targetLocale(inv.getArgument(2)));
                            return new MessageTranslationResponse(List.of());
                        });

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/translations")
                                .with(user(MOCK_USER_ID))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                                .header("X-Content-Language", "es-MX")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
{"type":"GUILD_CHAT","scope_id":123,"ids":["456"]}
"""))
                .andExpect(status().isOk());

        assertThat(target.get()).isEqualTo("es");
        assertThat(ContentLocaleContextHolder.getRequested()).isNull();
    }

    @Test
    @DisplayName("탑 방문객은 로그인 없이 visitor_key 로 부른다")
    void towerVisitor() throws Exception {
        when(messageTranslationService.translate(any(), isNull(), isNull()))
                .thenReturn(new MessageTranslationResponse(List.of()));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/translations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
{"type":"TOWER_CHAT","scope_id":3,"ids":["m-1"],"visitor_key":"vk"}
"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.items").isEmpty());

        verify(messageTranslationService)
                .translate(
                        eq(
                                new MessageTranslationRequest(
                                        MessageTranslationType.TOWER_CHAT,
                                        3L,
                                        List.of("m-1"),
                                        "vk")),
                        isNull(),
                        isNull());
    }

    @Test
    @DisplayName("ids 가 50개를 넘으면 400 000201 — 서비스를 부르지 않는다")
    void tooManyIds() throws Exception {
        String ids =
                String.join(
                        ",", IntStream.rangeClosed(1, 51).mapToObj(i -> "\"" + i + "\"").toList());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/translations")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"type\":\"GUILD_CHAT\",\"scope_id\":1,\"ids\":["
                                                + ids
                                                + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.code").value(MessageTranslationException.CODE_INVALID_REQUEST));

        verify(messageTranslationService, never()).translate(any(), any(), any());
    }

    @Test
    @DisplayName("ids·scope_id 가 비었거나 모르는 종류면 400 000201")
    void invalidRequest() throws Exception {
        for (String body :
                List.of(
                        "{\"type\":\"GUILD_CHAT\",\"scope_id\":1,\"ids\":[]}",
                        "{\"type\":\"GUILD_CHAT\",\"ids\":[\"1\"]}",
                        "{\"type\":\"FEED\",\"scope_id\":1,\"ids\":[\"1\"]}",
                        "not-json")) {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post("/api/v1/translations")
                                    .with(user(MOCK_USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            jsonPath("$.code")
                                    .value(MessageTranslationException.CODE_INVALID_REQUEST));
        }
        verify(messageTranslationService, never()).translate(any(), any(), any());
    }

    @Test
    @DisplayName("길드원이 아니면 403 000203")
    void forbidden() throws Exception {
        when(messageTranslationService.translate(any(), eq(MOCK_USER_ID), any()))
                .thenThrow(MessageTranslationException.forbidden());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/translations")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"type\":\"GUILD_CHAT\",\"scope_id\":99,\"ids\":[\"1\"]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(MessageTranslationException.CODE_FORBIDDEN))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("비로그인으로 길드 채팅·DM 을 부르면 401 000202")
    void loginRequired() throws Exception {
        when(messageTranslationService.translate(any(), isNull(), any()))
                .thenThrow(MessageTranslationException.loginRequired());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/translations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"DM\",\"scope_id\":5,\"ids\":[\"1\"]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(
                        jsonPath("$.code").value(MessageTranslationException.CODE_LOGIN_REQUIRED));
    }
}
