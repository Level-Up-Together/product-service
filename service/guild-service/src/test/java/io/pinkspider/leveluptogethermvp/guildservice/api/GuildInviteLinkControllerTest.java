package io.pinkspider.leveluptogethermvp.guildservice.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.subsectionWithPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.epages.restdocs.apispec.SimpleType;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildInviteLinkService;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteLinkResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInvitePreviewResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = GuildInviteLinkController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import({ControllerTestConfig.class, GuildErrorMessageTestConfig.class})
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GuildInviteLinkControllerTest {

    @Autowired protected MockMvc mockMvc;

    @MockitoBean private GuildInviteLinkService guildInviteLinkService;

    private static final String MOCK_USER_ID = "test-user-123";

    // =========================================================================
    // GET /api/v1/guilds/{guildId}/invite-link - 초대 링크 조회
    // =========================================================================

    @Test
    @DisplayName("GET /api/v1/guilds/{guildId}/invite-link : 초대 링크 조회 (길드원)")
    void getInviteLinkTest() throws Exception {
        // given
        GuildInviteLinkResponse response =
                GuildInviteLinkResponse.builder()
                        .code("ABC23XYZ90")
                        .invitePath("/guild/invite/ABC23XYZ90")
                        .requiresApproval(true)
                        .build();
        when(guildInviteLinkService.getOrCreateInviteLink(anyLong(), anyString()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/guilds/{guildId}/invite-link", 10L)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "길드초대링크-01. 초대 링크 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("GuildInviteLink")
                                                        .description(
                                                                "길드원이 길드당 1개·불변인 초대 링크 코드를"
                                                                    + " 조회합니다(없으면 지연 발급)."
                                                                    + " requires_approval 이 true 면"
                                                                    + " 이 링크로 온 사람은 바로 가입되지 않고 마스터"
                                                                    + " 승인을 거칩니다.")
                                                        .pathParameters(
                                                                parameterWithName("guildId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("길드 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("초대 링크 정보"),
                                                                fieldWithPath("value.code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "초대 코드 (길드당"
                                                                                    + " 1개·불변)"),
                                                                fieldWithPath("value.invite_path")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "초대 링크 상대 경로 (프론트가"
                                                                                    + " origin 을"
                                                                                    + " 붙임)"),
                                                                fieldWithPath(
                                                                                "value.requires_approval")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "이 링크로 참여하면 마스터 승인을"
                                                                                    + " 거치는가 (공개 +"
                                                                                    + " 승인 가입 길드만"
                                                                                    + " true, 늘"
                                                                                    + " 싣는다)"))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.requires_approval").value(true));
    }

    @Test
    @DisplayName(
            "GET /api/v1/guilds/{guildId}/invite-link : 바로 가입되는 길드도 requires_approval 을 false 로"
                    + " 싣는다")
    void getInviteLink_requiresApprovalFalseIsPresent() throws Exception {
        when(guildInviteLinkService.getOrCreateInviteLink(anyLong(), anyString()))
                .thenReturn(
                        GuildInviteLinkResponse.builder()
                                .code("ABC23XYZ90")
                                .invitePath("/guild/invite/ABC23XYZ90")
                                .build());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                        "/api/v1/guilds/{guildId}/invite-link", 10L)
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.requires_approval").value(false));
    }

    // =========================================================================
    // GET /api/v1/guild-invite-links/{code} - 초대 링크 미리보기 (비로그인 허용)
    // =========================================================================

    @Test
    @DisplayName("GET /api/v1/guild-invite-links/{code} : 초대 링크 미리보기")
    void getPreviewTest() throws Exception {
        // given
        GuildInvitePreviewResponse response =
                GuildInvitePreviewResponse.builder()
                        .valid(true)
                        .joinable(false)
                        .alreadyMember(false)
                        .requiresApproval(true)
                        .joinRequestPending(true)
                        .reason("FULL")
                        .guild(
                                GuildResponse.builder()
                                        .name("테스트 길드")
                                        .description("함께 달리는 길드")
                                        .translation(
                                                TranslationInfo.translated(
                                                        "Test Guild",
                                                        "A guild that runs together",
                                                        "ko",
                                                        "en"))
                                        .build())
                        .build();
        when(guildInviteLinkService.getPreview(anyString(), anyString(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/guild-invite-links/{code}", "ABC23XYZ90")
                                        .with(user(MOCK_USER_ID))
                                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "길드초대링크-02. 초대 링크 미리보기",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("GuildInviteLink")
                                                        .description(
                                                                "초대 링크 미리보기(비로그인 허용). 잘못된/삭제된 코드는"
                                                                    + " valid=false 로 응답합니다."
                                                                    + " requires_approval 이 true 면"
                                                                    + " 참여해도 바로 가입되지 않고 승인 대기가 됩니다."
                                                                    + " 길드 이름·소개 번역은 읽는 사람"
                                                                    + " 언어(Accept-Language,"
                                                                    + " X-Content-Language)로"
                                                                    + " guild.translation 에 싣습니다.")
                                                        .pathParameters(
                                                                parameterWithName("code")
                                                                        .type(SimpleType.STRING)
                                                                        .description("초대 코드"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미리보기 정보"),
                                                                fieldWithPath("value.valid")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "코드가 활성 길드로 해석됨"),
                                                                fieldWithPath("value.joinable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "합류 가능(정원 여유). 이미"
                                                                                    + " 멤버면 true"),
                                                                fieldWithPath(
                                                                                "value.already_member")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "뷰어가 이미 길드원 (비로그인이면"
                                                                                    + " false)"),
                                                                fieldWithPath(
                                                                                "value.requires_approval")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "이 링크로 참여하면 마스터 승인을"
                                                                                    + " 거치는가 (공개 +"
                                                                                    + " 승인 가입 길드만"
                                                                                    + " true. 늘 싣고,"
                                                                                    + " 유효하지 않은 링크는"
                                                                                    + " false)"),
                                                                fieldWithPath(
                                                                                "value.join_request_pending")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "로그인한 뷰어가 이 길드에 승인"
                                                                                    + " 대기 중인 가입"
                                                                                    + " 신청이 있는가 (늘"
                                                                                    + " 싣고, 비로그인·길드원·유효하지"
                                                                                    + " 않은 링크는"
                                                                                    + " false)"),
                                                                fieldWithPath("value.reason")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "합류 불가 사유: FULL |"
                                                                                    + " INVALID (합류"
                                                                                    + " 가능하면 생략)")
                                                                        .optional(),
                                                                subsectionWithPath("value.guild")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "길드 카드"
                                                                                    + " 정보(GuildResponse)."
                                                                                    + " valid=false"
                                                                                    + " 면 생략."
                                                                                    + " translation{title"
                                                                                    + " = 이름,"
                                                                                    + " content ="
                                                                                    + " 소개, source_locale,"
                                                                                    + " target_locale,"
                                                                                    + " is_translated}"
                                                                                    + " 는 번역이 있을"
                                                                                    + " 때만")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.guild.translation.title")
                                .value("Test Guild"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.guild.translation.is_translated")
                                .value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.requires_approval").value(true))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.join_request_pending").value(true));
        verify(guildInviteLinkService).getPreview("ABC23XYZ90", MOCK_USER_ID, "en");
    }

    @Test
    @DisplayName("GET /api/v1/guild-invite-links/{code} : Accept-Language 가 없어도 미리보기를 준다")
    void getPreviewWithoutAcceptLanguageTest() throws Exception {
        // given
        GuildInvitePreviewResponse response =
                GuildInvitePreviewResponse.builder()
                        .valid(true)
                        .joinable(true)
                        .alreadyMember(false)
                        .guild(GuildResponse.builder().name("테스트 길드").build())
                        .build();
        when(guildInviteLinkService.getPreview(anyString(), anyString(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                        "/api/v1/guild-invite-links/{code}", "ABC23XYZ90")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.guild.translation").doesNotExist())
                // 바로 가입되는 길드·대기 신청 없음 — 두 필드는 false 로도 늘 싣는다
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.requires_approval").value(false))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.join_request_pending")
                                .value(false));
        verify(guildInviteLinkService).getPreview("ABC23XYZ90", MOCK_USER_ID, null);
    }

    @Test
    @DisplayName("GET /api/v1/guild-invite-links/{code} : 유효하지 않은 링크도 새 두 필드를 false 로 싣는다")
    void getPreview_invalidLinkCarriesFalseFlags() throws Exception {
        when(guildInviteLinkService.getPreview(anyString(), anyString(), any()))
                .thenReturn(GuildInvitePreviewResponse.invalid());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                        "/api/v1/guild-invite-links/{code}", "BADCODE")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.valid").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.reason").value("INVALID"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.requires_approval").value(false))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.join_request_pending").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.guild").doesNotExist());
    }

    // =========================================================================
    // POST /api/v1/guild-invite-links/{code}/join - 초대 링크 합류
    // =========================================================================

    @Test
    @DisplayName(
            "POST /api/v1/guild-invite-links/{code}/join : 초대 링크 참여 — 승인 가입 길드는 승인 대기(PENDING)")
    void joinTest() throws Exception {
        // given
        GuildInviteJoinResponse response = GuildInviteJoinResponse.pending(10L, 77L);
        when(guildInviteLinkService.join(anyString(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/guild-invite-links/{code}/join",
                                                "ABC23XYZ90")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "길드초대링크-03. 초대 링크 합류",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("GuildInviteLink")
                                                        .description(
                                                                "초대 링크로 길드에 참여합니다(멱등). 공개 + 자유 가입"
                                                                    + " 길드와 비공개 길드는 바로 가입됩니다(status"
                                                                    + " JOINED). 공개 + 승인 가입 길드는"
                                                                    + " 가입되지 않고 승인 대기 신청이"
                                                                    + " 만들어져(status PENDING)"
                                                                    + " 마스터·부길드마스터에게 가입 신청 알림이 갑니다"
                                                                    + " — 이미 대기 중인 신청이 있으면 새로 만들지"
                                                                    + " 않고 그 신청으로 PENDING. 이미 길드원이면"
                                                                    + " 어떤 길드든 JOINED. 길드 인원이 정원에 차"
                                                                    + " 있으면 400 040104 — message 는"
                                                                    + " 요청 언어(Accept-Language) 문구")
                                                        .pathParameters(
                                                                parameterWithName("code")
                                                                        .type(SimpleType.STRING)
                                                                        .description("초대 코드"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("합류 결과"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "링크가 가리키는 길드 ID"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "참여 결과 (늘 싣는다):"
                                                                                    + " JOINED = 바로"
                                                                                    + " 가입됐거나 이미"
                                                                                    + " 길드원 |"
                                                                                    + " PENDING ="
                                                                                    + " 승인 대기"),
                                                                fieldWithPath(
                                                                                "value.join_request_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "승인 대기 중인 가입 신청 ID"
                                                                                    + " (PENDING 일"
                                                                                    + " 때만)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.guild_id").value(10))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.status").value("PENDING"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.join_request_id").value(77));
    }

    @Test
    @DisplayName(
            "POST /api/v1/guild-invite-links/{code}/join : 바로 가입되면 status JOINED 이고 join_request_id"
                    + " 는 없다")
    void join_joined() throws Exception {
        when(guildInviteLinkService.join(anyString(), anyString()))
                .thenReturn(GuildInviteJoinResponse.joined(10L));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/guild-invite-links/{code}/join", "ABC23XYZ90")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.guild_id").value(10))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.status").value("JOINED"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.join_request_id").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/v1/guild-invite-links/{code}/join : 정원이 차면 400 040104 — 문구는 요청 언어")
    void join_guildFull() throws Exception {
        // 정원 검사는 GuildMemberService.joinByInviteLink 가 하고(바로 가입·승인 대기 두 길 모두), 그 예외가 초대 링크 서비스를 거쳐
        // 그대로 올라온다
        when(guildInviteLinkService.join(anyString(), anyString()))
                .thenThrow(GuildCapacityException.guildFull());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/guild-invite-links/{code}/join", "ABC23XYZ90")
                                .with(user(MOCK_USER_ID))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko")
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpectAll(
                        GuildErrorMessageTestConfig.guildFull(
                                GuildErrorMessageTestConfig.GUILD_FULL_KO));
    }
}
