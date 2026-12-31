package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.subsectionWithPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteListResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteReplaceRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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
        controllers = AvatarPaletteAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("AvatarPaletteAdminInternalController 테스트")
class AvatarPaletteAdminInternalControllerTest {

    private static final String TAG = "Avatar - Admin Internal";
    private static final String BASE = "/api/internal/avatar/palettes";

    @Autowired MockMvc mockMvc;
    @MockitoBean AvatarPaletteAdminService avatarPaletteAdminService;

    private static AvatarPaletteListResponse palettes() {
        Map<AvatarPaletteType, List<AvatarPaletteColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(
                AvatarPaletteType.SKIN,
                List.of(
                        new AvatarPaletteColorResponse(1L, "#f6d7c3", 0, 12),
                        new AvatarPaletteColorResponse(4L, "#c98f6b", 1, 0)));
        palettes.put(AvatarPaletteType.HAIR, List.of());
        palettes.put(AvatarPaletteType.EYE, List.of());
        return new AvatarPaletteListResponse(palettes);
    }

    private static FieldDescriptor[] responseFields() {
        return new FieldDescriptor[] {
            fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"),
            fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"),
            subsectionWithPath("value.palettes")
                    .type(JsonFieldType.OBJECT)
                    .description(
                            "종류별 색 목록 — 키는 색 종류이고 모든 종류(SKIN·HAIR·EYE)가 늘 있다(쓰지 않는 종류·빈 목록은 빈"
                                    + " 배열)"),
            fieldWithPath("value.palettes.SKIN")
                    .type(JsonFieldType.ARRAY)
                    .description("피부색 — 보이는 순서대로. 몸 그림(tint: SKIN)에 입히는 색"),
            fieldWithPath("value.palettes.SKIN[].id")
                    .type(JsonFieldType.NUMBER)
                    .description("색 ID — 유저의 아바타가 이 값으로 색을 가리킨다"),
            fieldWithPath("value.palettes.SKIN[].color")
                    .type(JsonFieldType.STRING)
                    .description("색 (#rrggbb 소문자)"),
            fieldWithPath("value.palettes.SKIN[].sort_order")
                    .type(JsonFieldType.NUMBER)
                    .description("보이는 순서 (0부터 — 저장할 때 보낸 목록의 순서)"),
            fieldWithPath("value.palettes.SKIN[].in_use_count")
                    .type(JsonFieldType.NUMBER)
                    .description("그 색을 쓰는 유저 수 — 0 이 아니면 지울 수 없다(409 121136)"),
            fieldWithPath("value.palettes.HAIR")
                    .type(JsonFieldType.ARRAY)
                    .description("머리카락 색 — 아직 쓰지 않는다(늘 빈 배열)"),
            fieldWithPath("value.palettes.EYE")
                    .type(JsonFieldType.ARRAY)
                    .description("눈 색 — 아직 쓰지 않는다(늘 빈 배열)")
        };
    }

    @Test
    @DisplayName("GET /api/internal/avatar/palettes : 색 목록")
    void list() throws Exception {
        when(avatarPaletteAdminService.list()).thenReturn(palettes());

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE))
                .andExpect(status().isOk())
                // 계약의 모양 그대로 — 종류 이름이 키, 항목은 id·color·sort_order·in_use_count
                .andExpect(
                        content()
                                .json(
                                        """
{"value": {"palettes": {
  "SKIN": [
    {"id": 1, "color": "#f6d7c3", "sort_order": 0, "in_use_count": 12},
    {"id": 4, "color": "#c98f6b", "sort_order": 1, "in_use_count": 0}],
  "HAIR": [],
  "EYE": []}}}
"""))
                // 위 비교는 순서·남는 필드를 보지 않는다 — 순서와 필드 수를 따로 본다
                .andExpect(jsonPath("$.value.palettes.SKIN[0].id").value(1))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].id").value(4))
                .andExpect(jsonPath("$.value.palettes.length()").value(3))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].length()").value(4))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타색목록-01. 조회",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 색 목록 — 유저가 아바타에 고를 수 있는 색(지금은 피부색"
                                                                + " SKIN 하나, HAIR·EYE 는 값만 잡아 둔"
                                                                + " 것)을 종류별로, 보이는 순서대로. 색마다 그"
                                                                + " 색을 쓰는 유저 수를 싣는다. 캐시에 담지"
                                                                + " 않는다 — Admin Backend 전용")
                                                .responseFields(responseFields())
                                                .build())));
    }

    @Test
    @DisplayName("PUT /api/internal/avatar/palettes : 한 종류의 목록을 통째로 바꾼다")
    void replace() throws Exception {
        when(avatarPaletteAdminService.replace(any())).thenReturn(palettes());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
{"type": "SKIN",
 "colors": [{"id": 1, "color": "#f6d7c3"}, {"color": "#C98F6B"}]}
"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.palettes.SKIN[1].id").value(4))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].color").value("#c98f6b"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타색목록-02. 저장",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "한 종류의 색 목록을 보낸 것으로 통째로 바꾼다 — 목록의 순서가 보이는"
                                                            + " 순서(sort_order 0부터). id 있는 항목 = 그 색을"
                                                            + " 고침(색 ID 는 그대로라 그 색을 고른 유저의 아바타가 함께"
                                                            + " 바뀐다), id 없는 항목 = 새 색, 목록에 없는 색 ="
                                                            + " 삭제, 빈 배열 = 모두 지움. 두 색을 서로 맞바꿔 보내도"
                                                            + " 된다. 응답은 조회와 같은 모양(저장 뒤 상태). 거절(아무것도"
                                                            + " 바꾸지 않는다): 요청 형식 400 121102 · 아직 쓰지"
                                                            + " 않는 종류(HAIR·EYE) 400 121130 · 색 형식"
                                                            + " 400 121131 · 같은 색 두 번 400 121132 ·"
                                                            + " 20개 초과 400 121133 · 그 종류에 없는 id 400"
                                                            + " 121134 · 같은 id 두 번 400 121135 · 쓰는"
                                                            + " 유저가 있는 색 삭제 409"
                                                            + " 121136(value.colors)")
                                                .requestFields(
                                                        fieldWithPath("type")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "색 종류 — 지금은 SKIN 만(HAIR·EYE"
                                                                                + " 는 400 121130)"),
                                                        fieldWithPath("colors")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "색 목록(필수 — 모두 지우려면 빈 배열, 최대"
                                                                            + " 20개). 순서가 보이는 순서다"),
                                                        fieldWithPath("colors[].id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "고칠 색의 ID — 없으면 새 색. 그"
                                                                                + " 종류에 없는 ID 는 400"
                                                                                + " 121134")
                                                                .optional(),
                                                        fieldWithPath("colors[].color")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "색 #rrggbb — 대문자로 보내도 소문자로"
                                                                                + " 저장한다. 같은 색은 한"
                                                                                + " 번만"))
                                                .responseFields(responseFields())
                                                .build())));
        verify(avatarPaletteAdminService)
                .replace(
                        new AvatarPaletteReplaceRequest(
                                AvatarPaletteType.SKIN,
                                List.of(
                                        new AvatarPaletteColorRequest(1L, "#f6d7c3"),
                                        new AvatarPaletteColorRequest(null, "#C98F6B"))));
    }

    @Nested
    @DisplayName("거절은 4xx 와 12113x 코드로 나간다")
    class Rejections {

        private static final String BODY =
                "{\"type\":\"SKIN\",\"colors\":[{\"color\":\"#f6d7c3\"}]}";

        @Test
        @DisplayName("쓰는 유저가 있는 색 삭제는 409 121136 — value.colors 에 그 색과 유저 수")
        void inUse() throws Exception {
            when(avatarPaletteAdminService.replace(any()))
                    .thenThrow(
                            AvatarException.of(
                                    AvatarError.PALETTE_IN_USE,
                                    new Object[] {"#8d5a3c"},
                                    "colors",
                                    List.of(new AvatarPaletteColorResponse(3L, "#8d5a3c", 2, 7))));

            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("121136"))
                    .andExpect(jsonPath("$.message").value("error.avatar.palette.in_use"))
                    .andExpect(jsonPath("$.value.colors[0].id").value(3))
                    .andExpect(jsonPath("$.value.colors[0].color").value("#8d5a3c"))
                    .andExpect(jsonPath("$.value.colors[0].sort_order").value(2))
                    .andExpect(jsonPath("$.value.colors[0].in_use_count").value(7));
        }

        @Test
        @DisplayName("규칙 위반은 400 — 아직 쓰지 않는 종류 121130, 색 형식 121131")
        void ruleViolations() throws Exception {
            when(avatarPaletteAdminService.replace(any()))
                    .thenThrow(
                            AvatarException.of(
                                    AvatarError.PALETTE_TYPE_NOT_OPEN,
                                    new Object[] {"HAIR"},
                                    "type",
                                    "HAIR"))
                    .thenThrow(
                            AvatarException.of(
                                    AvatarError.PALETTE_INVALID_COLOR,
                                    new Object[] {"red"},
                                    "index",
                                    0,
                                    "color",
                                    "red"));

            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"type\":\"HAIR\",\"colors\":[]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121130"))
                    .andExpect(jsonPath("$.value.type").value("HAIR"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"type\":\"SKIN\",\"colors\":[{\"color\":\"red\"}]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121131"))
                    .andExpect(jsonPath("$.value.index").value(0))
                    .andExpect(jsonPath("$.value.color").value("red"));
        }

        @Test
        @DisplayName("요청 형식 오류는 400 121102 — 종류·목록이 없음, 모르는 종류, 목록 안의 null, JSON 아님")
        void invalidRequest() throws Exception {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"colors\":[]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("type"));
            // colors 가 빠진 요청으로 목록을 지우지 않는다
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"type\":\"SKIN\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("colors"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"type\":\"NAIL\",\"colors\":[]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("type"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"type\":\"SKIN\",\"colors\":[null]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"type\":\"SKIN\",\"colors\":[{\"id\":\"x\"}]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("colors[0].id"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("nope"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"));
            verifyNoInteractions(avatarPaletteAdminService);
        }
    }
}
