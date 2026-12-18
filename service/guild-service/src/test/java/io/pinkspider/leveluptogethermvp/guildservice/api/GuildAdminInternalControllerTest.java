package io.pinkspider.leveluptogethermvp.guildservice.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.requestFields;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildAdminInternalService;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildAdminResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = GuildAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("GuildAdminInternalController 테스트 (LUT-962)")
class GuildAdminInternalControllerTest {

    private static final String TAG = "Guild - Admin Internal";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private GuildAdminInternalService guildAdminInternalService;

    /** 레벨 3(레벨 정원 12) 길드에 추가 정원 40 을 얹은 상태 — 정원 52 */
    private static GuildAdminResponse guild(int extraMaxMembers) {
        return new GuildAdminResponse(
                7L,
                "새벽 러닝 크루",
                "매일 아침 함께 달려요",
                "PUBLIC",
                "master-1",
                "마스터",
                12 + extraMaxMembers,
                extraMaxMembers,
                12,
                12,
                "https://cdn.example.com/guild/7.png",
                true,
                false,
                null,
                null,
                3,
                120,
                8200,
                64,
                4,
                1L,
                "운동",
                "dumbbell",
                "서울 마포구",
                37.55,
                126.91,
                LocalDateTime.of(2026, 11, 1, 9, 0),
                LocalDateTime.of(2026, 12, 17, 10, 30));
    }

    private static FieldDescriptor[] guildResponseFields() {
        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"));
        fields.add(fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"));
        fields.add(fieldWithPath("value").type(JsonFieldType.OBJECT).description("길드"));
        fields.add(fieldWithPath("value.id").type(JsonFieldType.NUMBER).description("길드 ID"));
        fields.add(fieldWithPath("value.name").type(JsonFieldType.STRING).description("길드 이름"));
        fields.add(
                fieldWithPath("value.description")
                        .type(JsonFieldType.STRING)
                        .description("길드 소개")
                        .optional());
        fields.add(
                fieldWithPath("value.visibility")
                        .type(JsonFieldType.STRING)
                        .description("공개 여부 (PUBLIC·PRIVATE)"));
        fields.add(
                fieldWithPath("value.master_id")
                        .type(JsonFieldType.STRING)
                        .description("길드 마스터 유저 ID"));
        fields.add(
                fieldWithPath("value.master_nickname")
                        .type(JsonFieldType.STRING)
                        .description("길드 마스터 닉네임")
                        .optional());
        fields.add(
                fieldWithPath("value.max_members")
                        .type(JsonFieldType.NUMBER)
                        .description(
                                "정원 = 레벨 정원 + 추가 정원 (가입·초대가 이 값으로 막힌다. 사용자 API 의"
                                        + " max_members 와 같은 값)"));
        fields.add(
                fieldWithPath("value.extra_max_members")
                        .type(JsonFieldType.NUMBER)
                        .description("추가 정원 — 어드민이 이 길드에 얹은 값 (기본 0)"));
        fields.add(
                fieldWithPath("value.level_max_members")
                        .type(JsonFieldType.NUMBER)
                        .description("레벨 정원 — 10 + (길드 레벨 - 1), 추가 정원 제외"));
        fields.add(
                fieldWithPath("value.current_member_count")
                        .type(JsonFieldType.NUMBER)
                        .description("지금 활성 길드원 수"));
        fields.add(
                fieldWithPath("value.image_url")
                        .type(JsonFieldType.STRING)
                        .description("길드 이미지 URL")
                        .optional());
        fields.add(
                fieldWithPath("value.is_active").type(JsonFieldType.BOOLEAN).description("활성 여부"));
        fields.add(
                fieldWithPath("value.is_banned")
                        .type(JsonFieldType.BOOLEAN)
                        .description("신고 처리로 차단됐는지"));
        fields.add(
                fieldWithPath("value.banned_at")
                        .type(JsonFieldType.STRING)
                        .description("차단 시각")
                        .optional());
        fields.add(
                fieldWithPath("value.banned_reason")
                        .type(JsonFieldType.STRING)
                        .description("차단 사유")
                        .optional());
        fields.add(
                fieldWithPath("value.current_level")
                        .type(JsonFieldType.NUMBER)
                        .description("길드 레벨"));
        fields.add(
                fieldWithPath("value.current_exp")
                        .type(JsonFieldType.NUMBER)
                        .description("현재 레벨에서의 경험치 (표기용)"));
        fields.add(
                fieldWithPath("value.total_exp")
                        .type(JsonFieldType.NUMBER)
                        .description("누적 경험치 (표기용)"));
        fields.add(
                fieldWithPath("value.total_point")
                        .type(JsonFieldType.NUMBER)
                        .description("누적 활동 포인트 — 레벨·랭킹 기준"));
        fields.add(
                fieldWithPath("value.current_point")
                        .type(JsonFieldType.NUMBER)
                        .description("현재 레벨에서의 포인트"));
        fields.add(
                fieldWithPath("value.category_id")
                        .type(JsonFieldType.NUMBER)
                        .description("카테고리 ID"));
        fields.add(
                fieldWithPath("value.category_name")
                        .type(JsonFieldType.STRING)
                        .description("카테고리 이름")
                        .optional());
        fields.add(
                fieldWithPath("value.category_icon")
                        .type(JsonFieldType.STRING)
                        .description("카테고리 아이콘")
                        .optional());
        fields.add(
                fieldWithPath("value.base_address")
                        .type(JsonFieldType.STRING)
                        .description("거점 주소")
                        .optional());
        fields.add(
                fieldWithPath("value.base_latitude")
                        .type(JsonFieldType.NUMBER)
                        .description("거점 위도")
                        .optional());
        fields.add(
                fieldWithPath("value.base_longitude")
                        .type(JsonFieldType.NUMBER)
                        .description("거점 경도")
                        .optional());
        fields.add(
                fieldWithPath("value.created_at").type(JsonFieldType.STRING).description("만든 시각"));
        fields.add(
                fieldWithPath("value.modified_at").type(JsonFieldType.STRING).description("고친 시각"));
        return fields.toArray(new FieldDescriptor[0]);
    }

    @Test
    @DisplayName("GET /api/internal/guilds/{id} : 길드 상세 — 추가 정원·레벨 정원을 싣는다")
    void getGuild() throws Exception {
        when(guildAdminInternalService.getGuild(7L)).thenReturn(guild(40));

        mockMvc.perform(RestDocumentationRequestBuilders.get("/api/internal/guilds/{id}", 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.max_members").value(52))
                .andExpect(jsonPath("$.value.extra_max_members").value(40))
                .andExpect(jsonPath("$.value.level_max_members").value(12))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "길드-내부-02. 길드 상세",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description(
                                                "길드 상세 (어드민). 정원 max_members = 레벨 정원"
                                                        + " level_max_members + 추가 정원"
                                                        + " extra_max_members"),
                                pathParameters(parameterWithName("id").description("길드 ID")),
                                responseFields(guildResponseFields())));
    }

    @Test
    @DisplayName(
            "PATCH /api/internal/guilds/{id}/extra-max-members : 추가 정원을 정하면 정원이 그만큼 늘어난 길드를 돌려준다")
    void updateExtraMaxMembers() throws Exception {
        when(guildAdminInternalService.updateExtraMaxMembers(7L, 40)).thenReturn(guild(40));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/internal/guilds/{id}/extra-max-members", 7L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"extra_max_members\":40}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.id").value(7))
                .andExpect(jsonPath("$.value.max_members").value(52))
                .andExpect(jsonPath("$.value.extra_max_members").value(40))
                .andExpect(jsonPath("$.value.level_max_members").value(12))
                .andExpect(jsonPath("$.value.current_member_count").value(12))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "길드-내부-03. 길드 추가 정원 설정",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description(
                                                "길드의 추가 정원을 정한다. 정원 = 레벨 정원(10 + (길드 레벨 -"
                                                        + " 1)) + 추가 정원이고, 길드 레벨이 올라도 추가 정원은"
                                                        + " 유지된다. 응답은 길드 상세와 같다. 거절: 404 040101"
                                                        + " 길드 없음 · 400 040102 값이 비었거나 범위(0 ~ 상한,"
                                                        + " 기본 500) 밖 · 400 040103 정원이 지금 활성 길드원"
                                                        + " 수보다 작아짐(문구에 지금 인원)"),
                                pathParameters(parameterWithName("id").description("길드 ID")),
                                requestFields(
                                        fieldWithPath("extra_max_members")
                                                .type(JsonFieldType.NUMBER)
                                                .description(
                                                        "추가 정원 (0 ~ 상한. 상한은 서버 설정"
                                                                + " guild.extra-max-members.max,"
                                                                + " 기본 500)")),
                                responseFields(guildResponseFields())));

        verify(guildAdminInternalService).updateExtraMaxMembers(7L, 40);
    }

    @Test
    @DisplayName("추가 정원이 범위 밖이면 400 040102 — 값이 없는 본문도 같다")
    void updateExtraMaxMembers_outOfRange() throws Exception {
        when(guildAdminInternalService.updateExtraMaxMembers(eq(7L), any()))
                .thenThrow(GuildCapacityException.extraOutOfRange(500));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/internal/guilds/{id}/extra-max-members", 7L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"extra_max_members\":501}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("040102"))
                .andExpect(jsonPath("$.value.min_extra_max_members").value(0))
                .andExpect(jsonPath("$.value.max_extra_max_members").value(500));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/internal/guilds/{id}/extra-max-members", 7L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("040102"));

        verify(guildAdminInternalService).updateExtraMaxMembers(7L, 501);
        verify(guildAdminInternalService).updateExtraMaxMembers(7L, null);
    }

    @Test
    @DisplayName("정원이 지금 길드원 수보다 작아지면 400 040103 — value 에 지금 인원과 가장 작은 추가 정원")
    void updateExtraMaxMembers_belowMemberCount() throws Exception {
        when(guildAdminInternalService.updateExtraMaxMembers(7L, 4))
                .thenThrow(GuildCapacityException.belowMemberCount(15, 10, 4));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/internal/guilds/{id}/extra-max-members", 7L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"extra_max_members\":4}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("040103"))
                .andExpect(jsonPath("$.value.current_member_count").value(15))
                .andExpect(jsonPath("$.value.level_max_members").value(10))
                .andExpect(jsonPath("$.value.requested_max_members").value(14))
                .andExpect(jsonPath("$.value.min_extra_max_members").value(5));
    }

    @Test
    @DisplayName("길드가 없으면 404 040101")
    void updateExtraMaxMembers_notFound() throws Exception {
        when(guildAdminInternalService.updateExtraMaxMembers(999L, 10))
                .thenThrow(GuildCapacityException.guildNotFound());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/internal/guilds/{id}/extra-max-members", 999L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"extra_max_members\":10}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("040101"));
    }
}
