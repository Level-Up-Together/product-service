package io.pinkspider.leveluptogethermvp.towerservice.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.requestFields;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.towerservice.application.TowerSettingService;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerSettingException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorView;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsResponse;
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

@WebMvcTest(
        controllers = TowerSettingAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("TowerSettingAdminInternalController 테스트 (LUT-635)")
class TowerSettingAdminInternalControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private TowerSettingService settingService;

    @Test
    @DisplayName("GET /api/internal/tower/settings : 동시 접속 상한 (null = 제한 없음)")
    void get() throws Exception {
        when(settingService.get())
                .thenReturn(
                        new TowerSettingsResponse(
                                300, 100, new TowerAutoSeatFloorView(12L, 1, "시작의 정원", true)));

        mockMvc.perform(RestDocumentationRequestBuilders.get("/api/internal/tower/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.max_concurrent_users").value(300))
                .andExpect(jsonPath("$.value.auto_seat_floor.floor_id").value(12))
                .andExpect(jsonPath("$.value.auto_seat_floor.floor_number").value(1))
                .andExpect(jsonPath("$.value.auto_seat_floor.floor_name").value("시작의 정원"))
                .andExpect(jsonPath("$.value.auto_seat_floor.is_public").value(true))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-tower-settings-get",
                                ResourceSnippetParameters.builder()
                                        .tag("Tower - Admin Internal")
                                        .description(
                                                "탑 공통 설정 조회 (LUT-635) — 동시 접속 상한(null = 제한 없음)·NPC"
                                                        + " 노출 비율(LUT-693)·자동 착석 지정 층(null = 지정"
                                                        + " 없음)"),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value").description("탑 공통 설정"),
                                        fieldWithPath("value.max_concurrent_users")
                                                .description(
                                                        "탑 전체 동시 접속 상한 (null = 제한 없음, 대기열 LUT-701"
                                                                + " 기준)")
                                                .optional(),
                                        fieldWithPath("value.npc_exposure_percent")
                                                .description(
                                                        "NPC 를 보여 줄 유저 비율 0~100 (A/B, 기본 100 —"
                                                                + " LUT-693)"),
                                        fieldWithPath("value.auto_seat_floor")
                                                .type(JsonFieldType.OBJECT)
                                                .description(
                                                        "미션 시작으로 자동 착석할 층으로 지정한 층 (null = 지정"
                                                                + " 없음 — 들어갈 수 있는 공개 층 중 사람이 가장"
                                                                + " 적은 층. 지정한 층이 지워졌어도 null)")
                                                .optional(),
                                        fieldWithPath("value.auto_seat_floor.floor_id")
                                                .description("지정한 층 ID"),
                                        fieldWithPath("value.auto_seat_floor.floor_number")
                                                .description("지정한 층의 지금 층 번호"),
                                        fieldWithPath("value.auto_seat_floor.floor_name")
                                                .description("지정한 층 이름 (한국어)"),
                                        fieldWithPath("value.auto_seat_floor.is_public")
                                                .description(
                                                        "지정한 층이 지금 공개인가 — false 면 지정은 남아 있지만"
                                                                + " 쓰이지 않는다(사람이 가장 적은 층으로 앉힌다)"))));

        // 지정이 없으면 auto_seat_floor 는 null
        when(settingService.get()).thenReturn(new TowerSettingsResponse(null, 100, null));
        mockMvc.perform(RestDocumentationRequestBuilders.get("/api/internal/tower/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.auto_seat_floor").doesNotExist());
    }

    @Test
    @DisplayName("PUT /api/internal/tower/settings : 저장 즉시 반영, 0 이하는 400")
    void update() throws Exception {
        when(settingService.update(any(TowerSettingsRequest.class)))
                .thenReturn(
                        new TowerSettingsResponse(
                                500, 40, new TowerAutoSeatFloorView(12L, 1, "시작의 정원", false)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"max_concurrent_users\":500,\"npc_exposure_percent\":40,"
                                                + "\"auto_seat_floor\":{\"floor_id\":12}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.max_concurrent_users").value(500))
                .andExpect(jsonPath("$.value.npc_exposure_percent").value(40))
                .andExpect(jsonPath("$.value.auto_seat_floor.floor_id").value(12))
                .andExpect(jsonPath("$.value.auto_seat_floor.is_public").value(false))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-tower-settings-update",
                                ResourceSnippetParameters.builder()
                                        .tag("Tower - Admin Internal")
                                        .description(
                                                "탑 공통 설정 저장 (LUT-635/693) — 저장 즉시 반영. 값이 없을 때의 뜻이"
                                                    + " 항목마다 다르다: max_concurrent_users null = 제한"
                                                    + " 없음, npc_exposure_percent null = 그대로,"
                                                    + " auto_seat_floor 없음(null) = 그대로"),
                                requestFields(
                                        fieldWithPath("max_concurrent_users")
                                                .description("탑 전체 동시 접속 상한 (1 이상, null 이면 제한 없음)")
                                                .optional(),
                                        fieldWithPath("npc_exposure_percent")
                                                .description(
                                                        "NPC 노출 유저 비율 0~100 (LUT-693, null 이면 바꾸지"
                                                                + " 않음)")
                                                .optional(),
                                        fieldWithPath("auto_seat_floor")
                                                .type(JsonFieldType.OBJECT)
                                                .description(
                                                        "미션 시작으로 자동 착석할 층. 없으면(null) 바꾸지 않는다."
                                                                + " 있으면 floor_id 로 바꾼다")
                                                .optional(),
                                        fieldWithPath("auto_seat_floor.floor_id")
                                                .type(JsonFieldType.NUMBER)
                                                .description(
                                                        "지정할 층 ID (비공개 층도 된다, 없는 층이면 400"
                                                                + " 150701). null 이면 지정 해제 — 사람이 가장"
                                                                + " 적은 층으로")
                                                .optional()),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value").description("탑 공통 설정"),
                                        fieldWithPath("value.max_concurrent_users")
                                                .description("저장된 값")
                                                .optional(),
                                        fieldWithPath("value.npc_exposure_percent")
                                                .description("저장된 NPC 노출 비율"),
                                        fieldWithPath("value.auto_seat_floor")
                                                .type(JsonFieldType.OBJECT)
                                                .description("저장된 자동 착석 지정 층 (null = 지정 없음)")
                                                .optional(),
                                        fieldWithPath("value.auto_seat_floor.floor_id")
                                                .description("지정한 층 ID"),
                                        fieldWithPath("value.auto_seat_floor.floor_number")
                                                .description("지정한 층의 지금 층 번호"),
                                        fieldWithPath("value.auto_seat_floor.floor_name")
                                                .description("지정한 층 이름 (한국어)"),
                                        fieldWithPath("value.auto_seat_floor.is_public")
                                                .description("지정한 층이 지금 공개인가"))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"max_concurrent_users\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"npc_exposure_percent\":101}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "PUT auto_seat_floor: 없으면 그대로(null) · floor_id null 은 지정 해제 · 응답을 되돌려 보내도 받는다 · 0 이하는"
                    + " 400 · 없는 층은 400 150701")
    void updateAutoSeatFloor() throws Exception {
        when(settingService.update(any(TowerSettingsRequest.class)))
                .thenReturn(new TowerSettingsResponse(300, 100, null));

        // 구 어드민 — 새 필드를 보내지 않는다
        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"max_concurrent_users\":300,\"npc_exposure_percent\":null}"))
                .andExpect(status().isOk());
        // 지정 해제
        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"max_concurrent_users\":300,"
                                                + "\"auto_seat_floor\":{\"floor_id\":null}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.auto_seat_floor").doesNotExist());
        // 조회 응답의 auto_seat_floor 를 그대로 되돌려 보냄 — 모르는 값은 무시
        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"max_concurrent_users\":300,\"auto_seat_floor\":"
                                                + "{\"floor_id\":12,\"floor_number\":1,"
                                                + "\"floor_name\":\"시작의 정원\",\"is_public\":true}}"))
                .andExpect(status().isOk());

        ArgumentCaptor<TowerSettingsRequest> captor =
                ArgumentCaptor.forClass(TowerSettingsRequest.class);
        verify(settingService, org.mockito.Mockito.times(3)).update(captor.capture());
        assertThat(captor.getAllValues().get(0).autoSeatFloor()).isNull();
        assertThat(captor.getAllValues().get(1).autoSeatFloor())
                .isEqualTo(new TowerAutoSeatFloorRequest(null));
        assertThat(captor.getAllValues().get(2).autoSeatFloor())
                .isEqualTo(new TowerAutoSeatFloorRequest(12L));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"auto_seat_floor\":{\"floor_id\":0}}"))
                .andExpect(status().isBadRequest());

        when(settingService.update(any(TowerSettingsRequest.class)))
                .thenThrow(TowerSettingException.autoSeatFloorNotFound());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/internal/tower/settings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"auto_seat_floor\":{\"floor_id\":999}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("150701"));
    }
}
