package io.pinkspider.leveluptogethermvp.missionservice.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.headerWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.epages.restdocs.apispec.SimpleType;
import com.fasterxml.jackson.core.type.TypeReference;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.missionservice.api.exception.MissionIdempotencyException;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionCommentService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionIdempotencyService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionCommentRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionCommentResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionCreateRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionReorderRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionTemplateResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest;
import io.pinkspider.util.MockUtil;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = MissionController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MissionControllerTest {

    @Autowired protected MockMvc mockMvc;

    private final LmObjectMapper objectMapper = new LmObjectMapper();

    @MockitoBean private MissionService missionService;

    @MockitoBean private MissionIdempotencyService missionIdempotencyService;

    @MockitoBean private MissionCommentService missionCommentService;

    private static final String MOCK_USER_ID = "test-user-123";

    // LUT-577: 미션 생성 멱등 키 (UUID)
    private static final String IDEMPOTENCY_KEY = "11111111-2222-4333-8444-555555555555";

    @Test
    @DisplayName("POST /api/v1/missions : 미션 생성")
    void createMissionTest() throws Exception {
        // given
        MissionCreateRequest request =
                MissionCreateRequest.builder()
                        .title("30일 운동 챌린지")
                        .description("매일 30분 이상 운동하기")
                        .visibility(
                                io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                        .MissionVisibility.PUBLIC)
                        .type(
                                io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                        .MissionType.PERSONAL)
                        .maxParticipants(50)
                        .build();

        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponse.json", MissionResponse.class);

        // LUT-577: 컨트롤러는 Idempotency-Key 헤더를 멱등 서비스로 넘긴다
        when(missionIdempotencyService.createMission(
                        anyString(), eq(IDEMPOTENCY_KEY), any(MissionCreateRequest.class)))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post("/api/v1/missions")
                                        .with(user(MOCK_USER_ID))
                                        .header("Idempotency-Key", IDEMPOTENCY_KEY)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "01. 미션 생성",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 생성 (JWT 토큰 인증 필요). LUT-577:"
                                                                    + " Idempotency-Key 헤더(UUID)를"
                                                                    + " 보내면 같은 유저의 같은 키 재요청에 새로 만들지"
                                                                    + " 않고 저장된 응답(같은 id)을 돌려준다"
                                                                    + " (24시간). 처리 중이면 409(050402)"
                                                                    + " — 같은 키로 재시도. UUID 가 아니면"
                                                                    + " 400(050401). 헤더가 없으면 매번"
                                                                    + " 생성.")
                                                        .requestHeaders(
                                                                headerWithName("Idempotency-Key")
                                                                        .description(
                                                                                "멱등 키 (UUID, 클라이언트"
                                                                                    + " 생성). 같은 시도의"
                                                                                    + " 재전송에 같은 값을"
                                                                                    + " 보낸다")
                                                                        .optional())
                                                        .requestFields(
                                                                fieldWithPath("title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath("visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "공개 여부 (PUBLIC,"
                                                                                    + " PRIVATE)"),
                                                                fieldWithPath("type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 타입 (PERSONAL,"
                                                                                    + " GUILD)"),
                                                                fieldWithPath("guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "길드 ID (GUILD 타입일"
                                                                                        + " 경우 필수)")
                                                                        .optional(),
                                                                fieldWithPath("category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "카테고리 ID (기존 카테고리"
                                                                                        + " 선택 시)")
                                                                        .optional(),
                                                                fieldWithPath("custom_category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "사용자 정의 카테고리 (직접 입력"
                                                                                        + " 시)")
                                                                        .optional(),
                                                                fieldWithPath("max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath("mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 인터벌 (DAILY,"
                                                                                    + " EVERY_OTHER_DAY,"
                                                                                    + " EVERY_THREE_DAYS,"
                                                                                    + " WEEKLY,"
                                                                                    + " BIWEEKLY,"
                                                                                    + " MONTHLY)")
                                                                        .optional(),
                                                                fieldWithPath("duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath("duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath("exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath("reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath("execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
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
                                                                        .description("미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/missions : Idempotency-Key 없이 보내면 null 로 전달돼 기존처럼 생성된다 (구버전 앱 호환)")
    void createMission_withoutIdempotencyKey() throws Exception {
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponse.json", MissionResponse.class);
        when(missionIdempotencyService.createMission(
                        eq(MOCK_USER_ID), isNull(), any(MissionCreateRequest.class)))
                .thenReturn(response);

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/missions")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(minimalCreateRequest())))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.id").value(1));

        verify(missionIdempotencyService)
                .createMission(eq(MOCK_USER_ID), isNull(), any(MissionCreateRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/missions : 같은 키 재요청은 저장된 응답(같은 id)을 200 으로 돌려준다 (LUT-577)")
    void createMission_sameKey_replays() throws Exception {
        MissionResponse stored =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponse.json", MissionResponse.class);
        when(missionIdempotencyService.createMission(
                        eq(MOCK_USER_ID), eq(IDEMPOTENCY_KEY), any(MissionCreateRequest.class)))
                .thenReturn(stored);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post("/api/v1/missions")
                                    .with(user(MOCK_USER_ID))
                                    .header("Idempotency-Key", IDEMPOTENCY_KEY)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    minimalCreateRequest())))
                    .andExpect(MockMvcResultMatchers.status().isOk())
                    .andExpect(MockMvcResultMatchers.jsonPath("$.value.id").value(1));
        }
    }

    @Test
    @DisplayName("POST /api/v1/missions : Idempotency-Key 가 UUID 가 아니면 400 + 050401 (LUT-577)")
    void createMission_invalidIdempotencyKey_400() throws Exception {
        when(missionIdempotencyService.createMission(
                        eq(MOCK_USER_ID), eq("not-a-uuid"), any(MissionCreateRequest.class)))
                .thenThrow(MissionIdempotencyException.invalidKey());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/missions")
                                .with(user(MOCK_USER_ID))
                                .header("Idempotency-Key", "not-a-uuid")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(minimalCreateRequest())))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("050401"));
    }

    @Test
    @DisplayName("POST /api/v1/missions : 같은 키가 처리 중이면 409 + 050402 (LUT-577)")
    void createMission_inProgress_409() throws Exception {
        when(missionIdempotencyService.createMission(
                        eq(MOCK_USER_ID), eq(IDEMPOTENCY_KEY), any(MissionCreateRequest.class)))
                .thenThrow(MissionIdempotencyException.inProgress());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/missions")
                                .with(user(MOCK_USER_ID))
                                .header("Idempotency-Key", IDEMPOTENCY_KEY)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(minimalCreateRequest())))
                .andExpect(MockMvcResultMatchers.status().isConflict())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("050402"));
    }

    private static MissionCreateRequest minimalCreateRequest() {
        return MissionCreateRequest.builder()
                .title("30일 운동 챌린지")
                .visibility(
                        io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                .MissionVisibility.PUBLIC)
                .type(
                        io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                .PERSONAL)
                .maxParticipants(50)
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/missions/{missionId} : 미션 조회")
    void getMissionTest() throws Exception {
        // given
        Long missionId = 1L;
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponse.json", MissionResponse.class);

        // LUT-894: 다른 사람이 만든 미션은 읽는 사람 언어로 번역해 내린다
        response.setTranslation(
                TranslationInfo.translated(
                        "Morning run", "Run 30 minutes every morning", "ko", "en"));
        when(missionService.getMission(anyLong(), any(), any())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/{missionId}", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .header("Accept-Language", "en")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "02. 미션 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description("미션 상세 조회")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional(),
                                                                fieldWithPath("value.translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "LUT-894:"
                                                                                    + " 제목(title)·설명(content)"
                                                                                    + " 번역 — 피드와 같은"
                                                                                    + " 모양. 내가 만든"
                                                                                    + " 미션·어드민이 그"
                                                                                    + " 언어 문구를 채운"
                                                                                    + " 미션은 is_translated"
                                                                                    + " false")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.translation.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역한 제목 (제목이 있을"
                                                                                        + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.translation.content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역한 본문 (번역했을 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.translation.source_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "원문 언어 (모르면 없음)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.translation.target_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "읽는 사람 언어 (번역했을"
                                                                                        + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.translation.is_translated")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("번역했는가")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/my : 내 미션 목록 조회")
    void getMyMissionsTest() throws Exception {
        // given
        List<MissionResponse> responses =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionResponseList.json",
                        new TypeReference<List<MissionResponse>>() {});

        when(missionService.getMyMissions(anyString(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/missions/my")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "03. 내 미션 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "내가 생성한 미션 목록 조회 (JWT 토큰 인증 필요)")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("미션 목록"),
                                                                fieldWithPath("value[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value[].title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value[].title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value[].title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value[].title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value[].status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value[].type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value[].creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value[].guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value[].start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value[].is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/my/reorder : 내 미션 순서 일괄 변경 (QA-71)")
    void reorderMyMissionsTest() throws Exception {
        // given
        MissionReorderRequest request =
                MissionReorderRequest.builder()
                        .orderedMissionIds(java.util.List.of(3L, 1L, 2L))
                        .build();

        List<MissionResponse> responses =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionResponseList.json",
                        new TypeReference<List<MissionResponse>>() {});

        doNothing().when(missionService).reorderMyMissions(anyString(), any());
        when(missionService.getMyMissions(anyString(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/my/reorder")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "03-1. 내 미션 순서 일괄 변경",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "내 미션 목록 드래그앤드롭 순서 일괄 변경 (QA-71)."
                                                                    + " ordered_mission_ids 의 순서대로"
                                                                    + " 0..N-1 로 저장.")
                                                        .requestFields(
                                                                fieldWithPath("ordered_mission_ids")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "새 순서대로 정렬된 미션 ID"
                                                                                        + " 배열"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/public : 공개 미션 목록 조회")
    void getPublicOpenMissionsTest() throws Exception {
        // given
        List<MissionResponse> missionList =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionResponseList.json",
                        new TypeReference<List<MissionResponse>>() {});
        Page<MissionResponse> responses =
                new PageImpl<>(missionList, PageRequest.of(0, 20), missionList.size());

        when(missionService.getPublicOpenMissions(any(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/missions/public")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "04. 공개 미션 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description("공개된 모집중 미션 목록 조회 (페이징)")
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "페이지 번호 (0부터 시작)")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 크기")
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
                                                                        .description("페이징된 미션 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("미션 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath(
                                                                                "value.content[].creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.pageable.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.offset")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("오프셋"),
                                                                fieldWithPath(
                                                                                "value.pageable.paged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.unpaged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수"),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수"),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부"),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath("value.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath("value.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath("value.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath("value.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부"),
                                                                fieldWithPath(
                                                                                "value.number_of_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 요소 수"),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비어있음 여부"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/guild/{guildId} : 길드 미션 목록 조회")
    void getGuildMissionsTest() throws Exception {
        // given
        String guildId = "guild-123";
        List<MissionResponse> responses =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionResponseList.json",
                        new TypeReference<List<MissionResponse>>() {});

        // LUT-849: 요청자 기준 나의 미션 여부·다시하기 가능 여부
        responses.forEach(
                r -> {
                    r.setInMyMissions(false);
                    r.setCanRejoin(true);
                    // LUT-894: 마스터가 만든 미션을 길드원 언어로
                    r.setTranslation(
                            TranslationInfo.translated(
                                    "Morning run", "Run 30 minutes every morning", "ko", "en"));
                });
        when(missionService.getGuildMissions(anyString(), any(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/guild/{guildId}", guildId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "05. 길드 미션 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description("특정 길드의 미션 목록 조회")
                                                        .pathParameters(
                                                                parameterWithName("guildId")
                                                                        .type(SimpleType.STRING)
                                                                        .description("길드 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("미션 목록"),
                                                                fieldWithPath("value[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value[].title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value[].title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value[].title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value[].title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value[].status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value[].type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value[].creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value[].guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value[].start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value[].is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].in_my_missions")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "LUT-849: 요청자의 나의"
                                                                                    + " 미션에 있는가 (참여"
                                                                                    + " PENDING·ACCEPTED·IN_PROGRESS)")
                                                                        .optional(),
                                                                fieldWithPath("value[].can_rejoin")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "LUT-849: 길드 미션 상세에"
                                                                                    + " '다시하기' 를 보여"
                                                                                    + " 줄지 — 열린·진행중"
                                                                                    + " 길드 미션 + 길드원"
                                                                                    + " + 참여"
                                                                                    + " 없음·철회·실패"
                                                                                    + " (완료한 일반 미션은"
                                                                                    + " false)")
                                                                        .optional(),
                                                                fieldWithPath("value[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "LUT-894:"
                                                                                    + " 제목(title)·설명(content)"
                                                                                    + " 번역 — 피드와 같은"
                                                                                    + " 모양. 내가 만든"
                                                                                    + " 미션·어드민이 그"
                                                                                    + " 언어 문구를 채운"
                                                                                    + " 미션은 is_translated"
                                                                                    + " false")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].translation.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역한 제목 (제목이 있을"
                                                                                        + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].translation.content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역한 본문 (번역했을 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].translation.source_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "원문 언어 (모르면 없음)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].translation.target_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "읽는 사람 언어 (번역했을"
                                                                                        + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].translation.is_translated")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("번역했는가")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PUT /api/v1/missions/{missionId} : 미션 수정")
    void updateMissionTest() throws Exception {
        // given
        Long missionId = 1L;
        MissionUpdateRequest request =
                MissionUpdateRequest.builder()
                        .title("30일 운동 챌린지 (수정)")
                        .description("매일 1시간 이상 운동하기")
                        .visibility(
                                io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                        .MissionVisibility.PUBLIC)
                        .maxParticipants(100)
                        .build();

        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponse.json", MissionResponse.class);

        when(missionService.updateMission(anyLong(), anyString(), any(MissionUpdateRequest.class)))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.put(
                                                "/api/v1/missions/{missionId}", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "06. 미션 수정",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 정보 수정 (DRAFT 상태일 때만 가능) (JWT 토큰"
                                                                        + " 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .requestFields(
                                                                fieldWithPath("title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath("description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath("visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부")
                                                                        .optional(),
                                                                fieldWithPath("category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "카테고리 ID (기존 카테고리"
                                                                                        + " 선택 시)")
                                                                        .optional(),
                                                                fieldWithPath("custom_category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "사용자 정의 카테고리 (직접 입력"
                                                                                        + " 시)")
                                                                        .optional(),
                                                                fieldWithPath("clear_category")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("카테고리 삭제 여부")
                                                                        .optional(),
                                                                fieldWithPath("max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath("mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath("duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath("exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath("reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("clear_reminder")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "LUT-282: true면"
                                                                                    + " 리마인더 해제")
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
                                                                        .description("미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/open : 미션 모집 시작")
    void openMissionTest() throws Exception {
        // given
        Long missionId = 1L;
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponseOpen.json", MissionResponse.class);

        when(missionService.openMission(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/open", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "07. 미션 모집 시작",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 상태를 OPEN으로 변경하여 참여자 모집 시작 (JWT"
                                                                        + " 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/start : 미션 진행 시작")
    void startMissionTest() throws Exception {
        // given
        Long missionId = 1L;
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponseInProgress.json",
                        MissionResponse.class);

        when(missionService.startMission(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/start", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "08. 미션 진행 시작",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 상태를 IN_PROGRESS로 변경하여 미션 진행 시작"
                                                                        + " (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/complete : 미션 완료")
    void completeMissionTest() throws Exception {
        // given
        Long missionId = 1L;
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponseCompleted.json",
                        MissionResponse.class);

        when(missionService.completeMission(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/complete", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "09. 미션 완료",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 상태를 COMPLETED로 변경 (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/cancel : 미션 취소")
    void cancelMissionTest() throws Exception {
        // given
        Long missionId = 1L;
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponseCancelled.json",
                        MissionResponse.class);

        when(missionService.cancelMission(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/cancel", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "10. 미션 취소",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 상태를 CANCELLED로 변경 (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("DELETE /api/v1/missions/{missionId} : 미션 삭제")
    void deleteMissionTest() throws Exception {
        // given
        Long missionId = 1L;

        doNothing().when(missionService).deleteMission(anyLong(), anyString());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.delete(
                                                "/api/v1/missions/{missionId}", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "11. 미션 삭제",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 삭제 (IN_PROGRESS 상태가 아닐 때만 가능)"
                                                                        + " (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/system : 시스템 미션(미션북) 목록 조회")
    void getSystemMissionsTest() throws Exception {
        // given
        List<MissionTemplateResponse> templateList =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionTemplateResponseList.json",
                        new TypeReference<List<MissionTemplateResponse>>() {});
        Page<MissionTemplateResponse> responses =
                new PageImpl<>(templateList, PageRequest.of(0, 20), templateList.size());

        when(missionService.getSystemMissions(any(), any(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/missions/system")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "12. 시스템 미션(미션북) 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "시스템이 제공하는 미션북 템플릿 목록 조회 (페이징)")
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "페이지 번호 (0부터 시작)")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 크기")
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
                                                                                "페이징된 미션 템플릿 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("미션 템플릿 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("템플릿 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].has_achieved_target")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "목표시간 달성 여부 (로그인"
                                                                                        + " 시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.pageable.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.offset")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("오프셋"),
                                                                fieldWithPath(
                                                                                "value.pageable.paged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.unpaged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수"),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수"),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부"),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath("value.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath("value.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath("value.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath("value.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부"),
                                                                fieldWithPath(
                                                                                "value.number_of_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 요소 수"),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비어있음 여부"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("LUT-255: Accept-Language 헤더가 미션북 목록 조회 locale로 전달된다")
    void getSystemMissions_acceptLanguageForwarded() throws Exception {
        // given
        List<MissionTemplateResponse> templateList =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionTemplateResponseList.json",
                        new TypeReference<List<MissionTemplateResponse>>() {});
        Page<MissionTemplateResponse> responses =
                new PageImpl<>(templateList, PageRequest.of(0, 20), templateList.size());

        when(missionService.getSystemMissions(any(), any(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/missions/system")
                                .header("Accept-Language", "en")
                                .contentType(MediaType.APPLICATION_JSON));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
        verify(missionService).getSystemMissions(any(), any(), eq("en"));
    }

    @Test
    @DisplayName("LUT-255: Accept-Language 헤더가 내 미션 목록 조회 locale로 전달된다")
    void getMyMissions_acceptLanguageForwarded() throws Exception {
        // given
        List<MissionResponse> responses =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionResponseList.json",
                        new TypeReference<List<MissionResponse>>() {});

        when(missionService.getMyMissions(anyString(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/missions/my")
                                .with(user(MOCK_USER_ID))
                                .header("Accept-Language", "en")
                                .contentType(MediaType.APPLICATION_JSON));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
        verify(missionService).getMyMissions(anyString(), eq("en"));
    }

    @Test
    @DisplayName("LUT-255: Accept-Language 헤더가 미션 상세 조회 locale로 전달된다")
    void getMission_acceptLanguageForwarded() throws Exception {
        // given
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponse.json", MissionResponse.class);

        when(missionService.getMission(anyLong(), any(), any())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/missions/{missionId}", 1L)
                                .header("Accept-Language", "en")
                                .contentType(MediaType.APPLICATION_JSON));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
        verify(missionService).getMission(eq(1L), eq("en"), any());
    }

    @Test
    @DisplayName("POST /api/v1/missions/templates/{templateId}/add : 미션북에서 미션 추가")
    void addMissionFromTemplateTest() throws Exception {
        // given
        Long templateId = 10L;
        MissionResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionResponse.json", MissionResponse.class);

        when(missionService.createMissionFromTemplate(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/missions/templates/{templateId}/add",
                                                templateId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "13. 미션북에서 미션 추가",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 템플릿으로부터 개인 미션 추가 (미션북) (JWT 토큰"
                                                                        + " 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("templateId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 템플릿 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("생성된 미션 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath("value.title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath("value.title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 상태"),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부"),
                                                                fieldWithPath("value.type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입"),
                                                                fieldWithPath("value.creator_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성자 ID"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.max_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.current_participants")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 참여 인원")
                                                                        .optional(),
                                                                fieldWithPath("value.start_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작일시")
                                                                        .optional(),
                                                                fieldWithPath("value.end_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("종료일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath("value.duration_days")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 기간 (일)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.exp_per_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 당 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath("value.reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_customizable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("커스터마이징 가능 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_mode")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "수행 방식 (TIMED,"
                                                                                    + " SIMPLE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 누적 EXP (탈퇴자 기여"
                                                                                        + " 포함)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/system/category/{categoryId} : 카테고리별 시스템 미션 조회")
    void getSystemMissionsByCategoryTest() throws Exception {
        // given
        Long categoryId = 2L;
        List<MissionTemplateResponse> templateList =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionTemplateResponseList.json",
                        new TypeReference<List<MissionTemplateResponse>>() {});
        Page<MissionTemplateResponse> responses =
                new PageImpl<>(templateList, PageRequest.of(0, 20), templateList.size());

        when(missionService.getSystemMissionsByCategory(any(), anyLong(), any(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/system/category/{categoryId}",
                                                categoryId)
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "14. 카테고리별 시스템 미션 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description("카테고리별 시스템 미션 템플릿 목록 조회 (페이징)")
                                                        .pathParameters(
                                                                parameterWithName("categoryId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("카테고리 ID"))
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "페이지 번호 (0부터 시작)")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 크기")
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
                                                                                "페이징된 미션 템플릿 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("미션 템플릿 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("템플릿 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].title_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].title_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_en")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (영어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_ar")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (아랍어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_ja")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 설명 (일본어)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].description_zh")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 설명 (중국어(간체))")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].source")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 출처")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].participation_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참여 유형")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_interval")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수행 인터벌")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].bonus_exp_on_full_completion")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "전체 완료 시 보너스 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_pinned")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("고정 미션 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].target_duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("목표 수행 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].daily_execution_limit")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("일일 수행 제한")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_hour")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 시각 (0-23시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_minute")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-295: 푸시 리마인더 분"
                                                                                    + " (0 또는 30)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reminder_days_of_week")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-282: 푸시 리마인더"
                                                                                    + " 요일 (MONDAY~SUNDAY)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].has_achieved_target")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "목표시간 달성 여부 (로그인"
                                                                                        + " 시)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.pageable.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.offset")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("오프셋"),
                                                                fieldWithPath(
                                                                                "value.pageable.paged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.unpaged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수"),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수"),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부"),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath("value.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath("value.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath("value.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath("value.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부"),
                                                                fieldWithPath(
                                                                                "value.number_of_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 요소 수"),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비어있음 여부"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/{missionId}/comments : 미션 댓글 목록 조회")
    void getCommentsTest() throws Exception {
        // given
        Long missionId = 1L;
        List<MissionCommentResponse> commentList =
                MockUtil.readJsonFileToClassList(
                        "fixture/missionservice/missionCommentResponseList.json",
                        new TypeReference<List<MissionCommentResponse>>() {});
        Page<MissionCommentResponse> responses =
                new PageImpl<>(commentList, PageRequest.of(0, 20), commentList.size());

        when(missionCommentService.getComments(anyLong(), any(), any(int.class), any(int.class)))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/{missionId}/comments", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "15. 미션 댓글 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description("미션 댓글 목록 조회 (페이징)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "페이지 번호 (0부터 시작)")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 크기")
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
                                                                        .description("페이징된 댓글 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("댓글 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 닉네임")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "LUT-905: 댓글 작성자"
                                                                                    + " 닉네임 옆 국기 —"
                                                                                    + " 국기 표시를 켠"
                                                                                    + " 유저만 ISO"
                                                                                    + " alpha-2,"
                                                                                    + " 아니면 null")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 프로필 이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("작성자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("댓글 내용"),
                                                                fieldWithPath(
                                                                                "value.content[].is_deleted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("삭제 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].is_my_comment")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내 댓글 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath(
                                                                                "value.pageable.page_size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.pageable.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.offset")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("오프셋"),
                                                                fieldWithPath(
                                                                                "value.pageable.paged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.pageable.unpaged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비페이징 여부"),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수"),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수"),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부"),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath("value.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보"),
                                                                fieldWithPath("value.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음 여부"),
                                                                fieldWithPath("value.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 여부"),
                                                                fieldWithPath("value.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬 여부"),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부"),
                                                                fieldWithPath(
                                                                                "value.number_of_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 요소 수"),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비어있음 여부"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/missions/{missionId}/comments : 미션 댓글 작성")
    void addCommentTest() throws Exception {
        // given
        Long missionId = 1L;
        MissionCommentRequest request =
                MissionCommentRequest.builder().content("같이 열심히 해봐요!").build();

        MissionCommentResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/missionservice/missionCommentResponse.json",
                        MissionCommentResponse.class);

        when(missionCommentService.addComment(
                        anyLong(), anyString(), any(MissionCommentRequest.class)))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/missions/{missionId}/comments", missionId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "16. 미션 댓글 작성",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description("미션에 댓글 작성 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .requestFields(
                                                                fieldWithPath("content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "댓글 내용 (최대 500자)"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("작성된 댓글 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 ID"),
                                                                fieldWithPath("value.user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 닉네임")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "LUT-905: 댓글 작성자"
                                                                                    + " 닉네임 옆 국기 —"
                                                                                    + " 국기 표시를 켠"
                                                                                    + " 유저만 ISO"
                                                                                    + " alpha-2,"
                                                                                    + " 아니면 null")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 프로필 이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath("value.user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("작성자 레벨")
                                                                        .optional(),
                                                                fieldWithPath("value.content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("댓글 내용"),
                                                                fieldWithPath("value.is_deleted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("삭제 여부"),
                                                                fieldWithPath("value.is_my_comment")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내 댓글 여부"),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("DELETE /api/v1/missions/{missionId}/comments/{commentId} : 미션 댓글 삭제")
    void deleteCommentTest() throws Exception {
        // given
        Long missionId = 1L;
        Long commentId = 1L;

        doNothing().when(missionCommentService).deleteComment(anyLong(), anyLong(), anyString());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.delete(
                                                "/api/v1/missions/{missionId}/comments/{commentId}",
                                                missionId,
                                                commentId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "17. 미션 댓글 삭제",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission")
                                                        .description(
                                                                "미션 댓글 삭제 (본인 댓글만 가능) (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("commentId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("댓글 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }
}
