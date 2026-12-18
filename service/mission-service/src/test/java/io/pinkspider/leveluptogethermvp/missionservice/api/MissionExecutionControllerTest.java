package io.pinkspider.leveluptogethermvp.missionservice.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.headerWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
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
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.missionservice.api.exception.MissionExecutionCancelException;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionCancelService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionQueryService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionCancelResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MonthlyCalendarResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MonthlyCalendarResponse.DailyMission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MonthlyCalendarResponse.DailyReward;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.WeeklyCalendarResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = MissionExecutionController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MissionExecutionControllerTest {

    @Autowired protected MockMvc mockMvc;

    @MockitoBean private MissionExecutionService executionService;

    @MockitoBean private MissionExecutionQueryService executionQueryService;

    @MockitoBean private MissionExecutionCancelService executionCancelService;

    private static final String MOCK_USER_ID = "test-user-123";

    private List<MissionExecutionResponse> createMockExecutions() {
        return List.of(
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .note("1시간 조깅 완료")
                        .completedAt(LocalDateTime.now())
                        .build(),
                MissionExecutionResponse.builder()
                        .id(2L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now().minusDays(1))
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .completedAt(LocalDateTime.now().minusDays(1))
                        .build());
    }

    @Test
    @DisplayName(
            "PATCH /api/v1/missions/{missionId}/executions/{executionDate}/complete : 미션 실행 완료 처리")
    void completeExecutionTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .note("1시간 조깅 완료")
                        .completedAt(LocalDateTime.now())
                        .milestoneBonusExp(20)
                        .milestoneCount(3)
                        .expDeducted(15)
                        .leveledUp(true)
                        .newLevel(2)
                        .build();

        when(executionService.completeExecution(
                        anyLong(),
                        anyString(),
                        any(LocalDate.class),
                        anyString(),
                        any(
                                io.pinkspider.leveluptogethermvp.feedservice.domain.enums
                                        .FeedVisibility.class),
                        anyBoolean()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/complete",
                                                1L,
                                                LocalDate.now().toString())
                                        .with(user(MOCK_USER_ID))
                                        .param("note", "1시간 조깅 완료")
                                        .param("feedVisibility", "PUBLIC")
                                        .param("autoEnded", "true")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-01. 미션 실행 완료 처리",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "특정 날짜의 미션 실행 완료 처리 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("note")
                                                                        .type(SimpleType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                parameterWithName("feedVisibility")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "피드 공개범위 (PUBLIC,"
                                                                                    + " FRIENDS,"
                                                                                    + " PRIVATE)")
                                                                        .optional(),
                                                                parameterWithName("autoEnded")
                                                                        .type(SimpleType.BOOLEAN)
                                                                        .description(
                                                                                "목표시간 도달 자동 종료 여부 —"
                                                                                    + " true 면 자동"
                                                                                    + " 종료 푸시 발송"
                                                                                    + " (LUT-551,"
                                                                                    + " 기본 false)")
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "상태 (PENDING,"
                                                                                    + " COMPLETED,"
                                                                                    + " SKIPPED)"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.milestone_bonus_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-568: 이번 완료로"
                                                                                    + " 지급된 체크 일일"
                                                                                    + " 마일스톤 보너스"
                                                                                    + " 경험치 (미도달 시"
                                                                                    + " 필드 없음)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.milestone_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-568: 도달한 마일스톤"
                                                                                    + " 수 (3/5, 미도달"
                                                                                    + " 시 필드 없음)")
                                                                        .optional(),
                                                                fieldWithPath("value.exp_deducted")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "LUT-860: 이번 완료에서"
                                                                                    + " 누적 마이너스"
                                                                                    + " 경험치(취소한 미션"
                                                                                    + " 때문에 생긴 빚)를"
                                                                                    + " 갚느라 덜 받은 양"
                                                                                    + " — 실제로 받은 양은"
                                                                                    + " exp_earned"
                                                                                    + " - exp_deducted"
                                                                                    + " (차감이 없으면 필드"
                                                                                    + " 없음)")
                                                                        .optional(),
                                                                fieldWithPath("value.leveled_up")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "이번 완료로 레벨이 올랐는가 —"
                                                                                    + " 이번 요청에서 준"
                                                                                    + " 경험치 전부(미션"
                                                                                    + " 경험치 + 일일"
                                                                                    + " 마일스톤 보너스)의"
                                                                                    + " 전후 레벨로 판정."
                                                                                    + " 완료 응답에만"
                                                                                    + " 있다(true·false)")
                                                                        .optional(),
                                                                fieldWithPath("value.new_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "leveled_up 이 true"
                                                                                    + " 일 때의 새 레벨 —"
                                                                                    + " 한 번에 두 레벨"
                                                                                    + " 이상 올랐으면 최종"
                                                                                    + " 레벨 (레벨업이"
                                                                                    + " 아니면 필드 없음)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.exp_deducted").value(15))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.leveled_up").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.new_level").value(2));
    }

    @Test
    @DisplayName("레벨이 오르지 않은 완료는 leveled_up=false 만 싣고 new_level 은 없다")
    void completeExecution_notLeveledUp_omitsNewLevel() throws Exception {
        when(executionService.completeExecution(
                        anyLong(), anyString(), any(LocalDate.class), any(), any(), anyBoolean()))
                .thenReturn(
                        MissionExecutionResponse.builder()
                                .id(1L)
                                .missionId(1L)
                                .userId(MOCK_USER_ID)
                                .executionDate(LocalDate.now())
                                .status(ExecutionStatus.COMPLETED)
                                .expEarned(10)
                                .leveledUp(false)
                                .build());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}/complete",
                                        1L,
                                        LocalDate.now().toString())
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.leveled_up").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.new_level").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/v1/missions/{missionId}/executions : 미션 실행 기록 조회")
    void getExecutionsTest() throws Exception {
        // given
        when(executionQueryService.getExecutionsForMission(anyLong(), anyString(), any()))
                .thenReturn(createMockExecutions());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/{missionId}/executions", 1L)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-02. 미션 실행 기록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "미션의 모든 실행 기록 조회 (JWT 토큰 인증 필요)")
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
                                                                fieldWithPath("value[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("실행 기록 목록"),
                                                                fieldWithPath("value[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value[].mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath(
                                                                                "value[].mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value[].execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value[].status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("상태"),
                                                                fieldWithPath("value[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value[].image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/{missionId}/executions/range : 특정 기간 실행 기록 조회")
    void getExecutionsByDateRangeTest() throws Exception {
        // given
        when(executionQueryService.getExecutionsByDateRange(
                        anyLong(), anyString(), any(LocalDate.class), any(LocalDate.class), any()))
                .thenReturn(createMockExecutions());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/{missionId}/executions/range", 1L)
                                        .with(user(MOCK_USER_ID))
                                        .param("startDate", LocalDate.now().minusDays(7).toString())
                                        .param("endDate", LocalDate.now().toString())
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-03. 특정 기간 실행 기록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "특정 기간의 미션 실행 기록 조회 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"))
                                                        .queryParameters(
                                                                parameterWithName("startDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "시작 날짜"
                                                                                    + " (yyyy-MM-dd)"),
                                                                parameterWithName("endDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "종료 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/executions/today : 오늘 실행할 미션 목록")
    void getTodayExecutionsTest() throws Exception {
        // given
        List<MissionExecutionResponse> responses =
                List.of(
                        MissionExecutionResponse.builder()
                                .id(1L)
                                .missionId(1L)
                                .missionTitle("30일 운동 챌린지")
                                .userId(MOCK_USER_ID)
                                .executionDate(LocalDate.now())
                                .status(ExecutionStatus.PENDING)
                                .build(),
                        MissionExecutionResponse.builder()
                                .id(2L)
                                .missionId(2L)
                                .missionTitle("매일 독서하기")
                                .userId(MOCK_USER_ID)
                                .executionDate(LocalDate.now())
                                .status(ExecutionStatus.COMPLETED)
                                .expEarned(30)
                                .completedAt(LocalDateTime.now())
                                .build());

        when(executionQueryService.getTodayExecutions(anyString(), any())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/executions/today")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-04. 오늘 실행할 미션 목록",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "오늘 실행해야 할 미션 목록 조회 (JWT 토큰 인증 필요)")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("오늘의 실행 목록"),
                                                                fieldWithPath("value[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value[].mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath(
                                                                                "value[].mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value[].execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value[].status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "상태 (PENDING,"
                                                                                    + " COMPLETED)"),
                                                                fieldWithPath("value[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value[].image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value[].started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/{missionId}/executions/completion-rate : 미션 완료율 조회")
    void getCompletionRateTest() throws Exception {
        // given
        when(executionQueryService.getCompletionRate(anyLong(), anyString())).thenReturn(85.5);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/{missionId}/executions/completion-rate",
                                                1L)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-05. 미션 완료율 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "미션 완료율 조회 (완료된 실행 / 전체 실행) (JWT 토큰"
                                                                        + " 인증 필요)")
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
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("완료율 (%)"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/executions/monthly : 월별 캘린더 데이터 조회")
    void getMonthlyCalendarDataTest() throws Exception {
        // given
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();
        String yesterdayStr = today.minusDays(1).toString();

        MonthlyCalendarResponse response =
                MonthlyCalendarResponse.builder()
                        .year(today.getYear())
                        .month(today.getMonthValue())
                        .totalExp(500)
                        .dailyMissions(
                                Map.of(
                                        todayStr,
                                                List.of(
                                                        DailyMission.builder()
                                                                .missionId(1L)
                                                                .missionTitle("30일 운동 챌린지")
                                                                .categoryName("운동")
                                                                .expEarned(50)
                                                                .durationMinutes(60)
                                                                .completedAt(today.atTime(9, 0))
                                                                .missionType("GUILD")
                                                                .executionDate(todayStr)
                                                                .translation(
                                                                        TranslationInfo.translated(
                                                                                "30-day workout"
                                                                                    + " challenge",
                                                                                null,
                                                                                "ko",
                                                                                "en"))
                                                                .build(),
                                                        DailyMission.builder()
                                                                .missionId(2L)
                                                                .missionTitle("매일 독서하기")
                                                                .categoryName("독서")
                                                                .expEarned(30)
                                                                .durationMinutes(45)
                                                                .completedAt(today.atTime(14, 30))
                                                                .missionType("PERSONAL")
                                                                .build()),
                                        yesterdayStr,
                                                List.of(
                                                        DailyMission.builder()
                                                                .missionId(1L)
                                                                .missionTitle("30일 운동 챌린지")
                                                                .categoryName("운동")
                                                                .expEarned(50)
                                                                .durationMinutes(55)
                                                                .completedAt(
                                                                        today.minusDays(1)
                                                                                .atTime(20, 0))
                                                                .build())))
                        .dailyExp(Map.of(todayStr, 90, yesterdayStr, 40))
                        .dailyRewards(
                                Map.of(
                                        todayStr,
                                        List.of(
                                                DailyReward.builder()
                                                        .type("ATTENDANCE")
                                                        .exp(10)
                                                        .build(),
                                                DailyReward.builder()
                                                        .type("DAILY_MISSION_MILESTONE")
                                                        .exp(20)
                                                        .milestone(3)
                                                        .build())))
                        .completedDates(List.of(yesterdayStr, todayStr))
                        .shieldedDates(List.of(today.minusDays(2).toString()))
                        .build();

        when(executionQueryService.getMonthlyCalendarData(
                        anyString(), any(Integer.class), any(Integer.class), any(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/executions/monthly")
                                        .with(user(MOCK_USER_ID))
                                        .param("year", String.valueOf(today.getYear()))
                                        .param("month", String.valueOf(today.getMonthValue()))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-06. 월별 캘린더 데이터 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "월별 캘린더 데이터 조회 - 해당 월의 완료된 미션 실행"
                                                                    + " 내역과 총 획득 경험치 반환 (JWT 토큰 인증"
                                                                    + " 필요)")
                                                        .queryParameters(
                                                                parameterWithName("year")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "조회 연도 (예: 2024)"),
                                                                parameterWithName("month")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("조회 월 (1-12)"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("월별 캘린더 데이터"),
                                                                fieldWithPath("value.year")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("조회 연도"),
                                                                fieldWithPath("value.month")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("조회 월"),
                                                                fieldWithPath("value.total_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "월별 총 획득 경험치 (출석·업적"
                                                                                    + " 보상 등 미션 외"
                                                                                    + " 경험치 포함)"),
                                                                fieldWithPath("value.daily_exp")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "날짜별 총 획득 경험치 (key:"
                                                                                    + " yyyy-MM-dd,"
                                                                                    + " 미션 외 경험치"
                                                                                    + " 포함)"),
                                                                fieldWithPath("value.daily_exp.*")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "해당 날짜 총 획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath("value.daily_rewards")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "LUT-568: 날짜별 미션 외"
                                                                                    + " 보상 내역 (key:"
                                                                                    + " yyyy-MM-dd)."
                                                                                    + " 출석·체크 미션 일일"
                                                                                    + " 마일스톤. 이력 조회"
                                                                                    + " 실패 시 빈 객체"),
                                                                fieldWithPath(
                                                                                "value.daily_rewards.*[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "해당 날짜 보상 행 목록")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_rewards.*[].type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "보상 유형 (ATTENDANCE"
                                                                                    + " / DAILY_MISSION_MILESTONE)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_rewards.*[].exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_rewards.*[].milestone")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "마일스톤 수 (3/5,"
                                                                                    + " DAILY_MISSION_MILESTONE"
                                                                                    + " 만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "날짜별 완료된 미션 목록"
                                                                                    + " (key:"
                                                                                    + " yyyy-MM-dd)"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "해당 날짜 완료 미션 목록"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 시간")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "완료 시간 (yyyy-MM-dd"
                                                                                    + " HH:mm:ss)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 유형"
                                                                                    + " (PERSONAL/GUILD)"
                                                                                    + " — 캘린더 블록 길드"
                                                                                    + " 색상 판별용"
                                                                                    + " (LUT-434)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "기록의 날짜 키"
                                                                                    + " (yyyy-MM-dd,"
                                                                                    + " 일반 execution_date"
                                                                                    + " · 고정"
                                                                                    + " instance_date)"
                                                                                    + " — 시간 수정 API"
                                                                                    + " 경로 날짜. 자정을"
                                                                                    + " 넘긴 기록은 묶인"
                                                                                    + " 날짜(완료 시각)와"
                                                                                    + " 다르다 (LUT-850)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "미션 이름 번역 (LUT-914)"
                                                                                    + " — 다른 사람이 만든"
                                                                                    + " 미션(길드 미션"
                                                                                    + " 등)에만. 내가 만든"
                                                                                    + " 미션에는 없음")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역된 미션 이름"
                                                                                    + " (is_translated"
                                                                                    + " 가 true 일"
                                                                                    + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.source_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "원문 언어 (모르면 없음)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.target_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역 대상 언어 (번역됐을"
                                                                                        + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.is_translated")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "번역 여부 — false 면 원문"
                                                                                        + " 그대로")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.completed_dates[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "완료된 미션이 있는 날짜 목록"
                                                                                    + " (캘린더"
                                                                                    + " 하이라이트용)"),
                                                                fieldWithPath(
                                                                                "value.shielded_dates[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "LUT-924: 연속 실천"
                                                                                    + " 방어권이 쓰인 날짜"
                                                                                    + " 목록 (yyyy-MM-dd,"
                                                                                    + " 유저 로컬 날짜,"
                                                                                    + " 오름차순 — 캘린더가"
                                                                                    + " 실천한 날과 다른"
                                                                                    + " 색으로 표시)"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/executions/monthly : 월별 캘린더 데이터 조회 - 빈 데이터")
    void getMonthlyCalendarDataEmptyTest() throws Exception {
        // given
        LocalDate today = LocalDate.now();

        MonthlyCalendarResponse response =
                MonthlyCalendarResponse.builder()
                        .year(today.getYear())
                        .month(today.getMonthValue())
                        .totalExp(0)
                        .dailyExp(Map.of())
                        .dailyRewards(Map.of())
                        .dailyMissions(Map.of())
                        .completedDates(List.of())
                        .shieldedDates(List.of())
                        .build();

        when(executionQueryService.getMonthlyCalendarData(
                        anyString(), any(Integer.class), any(Integer.class), any(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/executions/monthly")
                                        .with(user(MOCK_USER_ID))
                                        .param("year", String.valueOf(today.getYear()))
                                        .param("month", String.valueOf(today.getMonthValue()))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-07. 월별 캘린더 데이터 조회 (빈 데이터)",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "월별 캘린더 데이터 조회 - 완료된 미션이 없는 경우 (JWT"
                                                                        + " 토큰 인증 필요)")
                                                        .queryParameters(
                                                                parameterWithName("year")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("조회 연도"),
                                                                parameterWithName("month")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("조회 월"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("월별 캘린더 데이터"),
                                                                fieldWithPath("value.year")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("조회 연도"),
                                                                fieldWithPath("value.month")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("조회 월"),
                                                                fieldWithPath("value.total_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "월별 총 획득 경험치 (0)"),
                                                                fieldWithPath("value.daily_exp")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "날짜별 총 획득 경험치 (빈"
                                                                                        + " 객체)"),
                                                                fieldWithPath("value.daily_rewards")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "LUT-568: 날짜별 미션 외"
                                                                                    + " 보상 내역 (빈"
                                                                                    + " 객체)"),
                                                                fieldWithPath(
                                                                                "value.daily_missions")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "날짜별 완료된 미션 목록 (빈"
                                                                                        + " 객체)"),
                                                                fieldWithPath(
                                                                                "value.completed_dates[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "완료된 미션이 있는 날짜 목록"
                                                                                    + " (빈 배열)"),
                                                                fieldWithPath(
                                                                                "value.shielded_dates[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "연속 실천 방어권이 쓰인 날짜"
                                                                                    + " 목록 (빈 배열)"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/executions/weekly/{userId} : 타 유저 주간 캘린더 조회 (LUT-320)")
    void getWeeklyCalendarDataTest() throws Exception {
        // given — PUBLIC 미션은 노출, PRIVATE 미션은 마스킹된 응답
        WeeklyCalendarResponse response =
                WeeklyCalendarResponse.builder()
                        .startDate("2026-08-03")
                        .endDate("2026-08-09")
                        .dailyMissions(
                                Map.of(
                                        "2026-08-05",
                                        List.of(
                                                WeeklyCalendarResponse.CalendarMission.builder()
                                                        .missionId(1L)
                                                        .missionTitle("30일 운동 챌린지")
                                                        .categoryName("운동")
                                                        .expEarned(50)
                                                        .durationMinutes(60)
                                                        .startedAt(
                                                                LocalDateTime.of(2026, 8, 5, 9, 0))
                                                        .completedAt(
                                                                LocalDateTime.of(2026, 8, 5, 10, 0))
                                                        .visibility("PUBLIC")
                                                        .isVisible(true)
                                                        .missionType("GUILD")
                                                        .translation(
                                                                TranslationInfo.translated(
                                                                        "30-day workout challenge",
                                                                        null,
                                                                        "ko",
                                                                        "en"))
                                                        .build(),
                                                WeeklyCalendarResponse.CalendarMission.builder()
                                                        .expEarned(30)
                                                        .durationMinutes(45)
                                                        .startedAt(
                                                                LocalDateTime.of(2026, 8, 5, 13, 0))
                                                        .completedAt(
                                                                LocalDateTime.of(
                                                                        2026, 8, 5, 13, 45))
                                                        .visibility("PRIVATE")
                                                        .isVisible(false)
                                                        .build())))
                        .completedDates(List.of("2026-08-05"))
                        .build();

        when(executionQueryService.getWeeklyCalendarData(anyString(), any(), any(), any(), any()))
                .thenReturn(response);

        // when — 비로그인 접근 가능 (인증 없이 호출)
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/executions/weekly/{userId}",
                                                "target-user-1")
                                        .param("date", "2026-08-05")
                                        .header("X-Timezone", "Asia/Seoul")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-20. 타 유저 주간 캘린더 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "타 유저 프로필 주간 캘린더 조회 — date 가 속한"
                                                                    + " 주(X-Timezone 기준 월요일 시작)의 완료"
                                                                    + " 미션을 날짜별로 반환. 비로그인 접근 가능. 미션"
                                                                    + " 공개범위에 따라 비노출 미션은"
                                                                    + " 미션명/카테고리/ID 가 null 마스킹되고"
                                                                    + " is_visible=false 로 내려간다"
                                                                    + " (LUT-320)")
                                                        .pathParameters(
                                                                parameterWithName("userId")
                                                                        .description("조회 대상 유저 ID"))
                                                        .queryParameters(
                                                                parameterWithName("date")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "기준 날짜 (yyyy-MM-dd,"
                                                                                    + " 생략 시 오늘)")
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
                                                                        .description("주간 캘린더 데이터"),
                                                                fieldWithPath("value.start_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "주 시작일 (월요일,"
                                                                                    + " yyyy-MM-dd)"),
                                                                fieldWithPath("value.end_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "주 마지막일 (일요일,"
                                                                                    + " yyyy-MM-dd)"),
                                                                fieldWithPath(
                                                                                "value.daily_missions")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "날짜별 완료된 미션 목록"
                                                                                    + " (key:"
                                                                                    + " yyyy-MM-dd)"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "해당 날짜 완료 미션 목록"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 ID (비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 제목 (비노출 시 null"
                                                                                    + " — 프론트가"
                                                                                    + " 공개범위별 마스킹"
                                                                                    + " 문구로 치환)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "카테고리명 (비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "시작 시간 (마스킹과 무관하게"
                                                                                    + " 유지 — 시간표 블록"
                                                                                    + " 배치용)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 시간")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 공개범위"
                                                                                    + " (PUBLIC/FRIENDS_ONLY/GUILD_ONLY/FRIENDS_AND_GUILD/PRIVATE)"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].is_visible")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "조회자 노출 여부 — false"
                                                                                    + " 면 미션 식별 정보가"
                                                                                    + " null 마스킹됨"),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 유형"
                                                                                    + " (PERSONAL/GUILD)"
                                                                                    + " — 길드 색상"
                                                                                    + " 판별용, 비노출 시"
                                                                                    + " 미포함 (LUT-434)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "미션 이름 번역 (LUT-914)"
                                                                                    + " — 다른 사람의"
                                                                                    + " 프로필에서 보이는"
                                                                                    + " 미션에만. 본인"
                                                                                    + " 프로필·비노출"
                                                                                    + " 미션에는 없음")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역된 미션 이름"
                                                                                    + " (is_translated"
                                                                                    + " 가 true 일"
                                                                                    + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.source_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "원문 언어 (모르면 없음)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.target_locale")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "번역 대상 언어 (번역됐을"
                                                                                        + " 때만)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_missions.*[].translation.is_translated")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "번역 여부 — false 면 원문"
                                                                                        + " 그대로")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.completed_dates[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "완료된 미션이 있는 날짜 목록"
                                                                                    + " (요일 헤더"
                                                                                    + " 하이라이트용)"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName(
            "PATCH /api/v1/missions/{missionId}/executions/{executionDate}/time : 완료된 미션 수행 시간 수정")
    void updateExecutionTime() throws Exception {
        // given
        doNothing()
                .when(executionService)
                .updateExecutionTime(
                        anyLong(),
                        anyString(),
                        any(LocalDate.class),
                        any(LocalDateTime.class),
                        any(LocalDateTime.class));

        String requestBody =
                """
                {
                    "started_at": "2026-04-03T14:30:00",
                    "completed_at": "2026-04-03T15:45:00"
                }
                """;

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}/time",
                                        1L,
                                        "2026-04-03")
                                .with(user("test-user"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "mission-execution-update-time",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag("Mission Execution")
                                                .summary("완료된 미션 수행 시간 수정")
                                                .description(
                                                        "완료된 미션의 시작/종료 시간을 수정합니다. 경험치는 변경되지 않습니다.")
                                                .pathParameters(
                                                        parameterWithName("missionId")
                                                                .type(SimpleType.NUMBER)
                                                                .description("미션 ID"),
                                                        parameterWithName("executionDate")
                                                                .type(SimpleType.STRING)
                                                                .description("수행 날짜 (yyyy-MM-dd)"))
                                                .requestFields(
                                                        fieldWithPath("started_at")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "수정할 시작 시간"
                                                                            + " (yyyy-MM-ddTHH:mm:ss)"),
                                                        fieldWithPath("completed_at")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "수정할 종료 시간"
                                                                            + " (yyyy-MM-ddTHH:mm:ss)"))
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value")
                                                                .type(JsonFieldType.NULL)
                                                                .description("null")
                                                                .optional())
                                                .build())));
    }

    @Test
    @DisplayName(
            "PATCH /api/v1/missions/{missionId}/executions/{executionDate}/start : 특정 날짜 미션 시작")
    void startExecutionTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.IN_PROGRESS)
                        .startedAt(LocalDateTime.now())
                        .build();

        when(executionService.startExecution(anyLong(), anyString(), any(LocalDate.class)))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/start",
                                                1L,
                                                LocalDate.now().toString())
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-09. 특정 날짜 미션 시작",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "특정 날짜의 미션 수행을 시작합니다 (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "상태 (IN_PROGRESS)"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/executions/start : 오늘 미션 시작")
    void startExecutionTodayTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.IN_PROGRESS)
                        .startedAt(LocalDateTime.now())
                        .build();

        when(executionService.startExecutionToday(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/executions/start", 1L)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-10. 오늘 미션 시작",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "오늘 날짜의 미션 수행을 시작합니다 (JWT 토큰 인증"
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "상태 (IN_PROGRESS)"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/executions/skip : 오늘 미션 스킵")
    void skipExecutionTodayTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.MISSED)
                        .build();

        when(executionService.skipExecutionToday(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/executions/skip", 1L)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-11. 오늘 미션 스킵",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "오늘 날짜의 미션 수행을 스킵 처리합니다 (JWT 토큰 인증"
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "상태 (SKIPPED)"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/executions/{executionDate}/skip : 특정 날짜 미션 스킵")
    void skipExecutionTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.MISSED)
                        .build();

        when(executionService.skipExecution(anyLong(), anyString(), any(LocalDate.class)))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/skip",
                                                1L,
                                                LocalDate.now().toString())
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-12. 특정 날짜 미션 스킵",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "특정 날짜의 미션 수행을 스킵 처리합니다 (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "상태 (SKIPPED)"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/executions/in-progress : 진행중 미션 조회")
    void getInProgressExecutionTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.IN_PROGRESS)
                        .startedAt(LocalDateTime.now().minusMinutes(30))
                        .build();

        when(executionQueryService.getInProgressExecution(anyString(), any())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/executions/in-progress")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-13. 진행중 미션 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "현재 사용자가 진행 중인 미션 실행 정보를 조회합니다 (JWT"
                                                                        + " 토큰 인증 필요)")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("진행중 미션 실행 정보")
                                                                        .optional(),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜")
                                                                        .optional(),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "상태 (IN_PROGRESS)")
                                                                        .optional(),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/missions/{missionId}/executions/{executionDate} : 특정 날짜 실행 조회")
    void getExecutionByDateTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .note("1시간 조깅 완료")
                        .completedAt(LocalDateTime.now())
                        .build();

        when(executionService.getExecutionByDate(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}",
                                                1L,
                                                LocalDate.now().toString())
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-14. 특정 날짜 실행 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "특정 날짜의 미션 실행 정보를 조회합니다. instanceId"
                                                                    + " 파라미터로 고정 미션의 특정 인스턴스를 지정할 수"
                                                                    + " 있습니다 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("instanceId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "고정 미션 인스턴스 ID")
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("상태"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("PATCH /api/v1/missions/{missionId}/executions/{executionDate}/note : 메모 수정")
    void updateExecutionNoteTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .note("수정된 메모 내용")
                        .completedAt(LocalDateTime.now())
                        .build();

        when(executionService.updateExecutionNote(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.patch(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/note",
                                                1L,
                                                LocalDate.now().toString())
                                        .with(user(MOCK_USER_ID))
                                        .param("note", "수정된 메모 내용")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-15. 메모 수정",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "완료된 미션 실행의 메모를 수정합니다. instanceId"
                                                                    + " 파라미터로 고정 미션의 특정 인스턴스를 지정할 수"
                                                                    + " 있습니다 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("note")
                                                                        .type(SimpleType.STRING)
                                                                        .description("수정할 메모 내용")
                                                                        .optional(),
                                                                parameterWithName("instanceId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "고정 미션 인스턴스 ID")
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("상태"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName(
            "POST /api/v1/missions/{missionId}/executions/{executionDate}/images : 다중 이미지 업로드"
                    + " (QA-53)")
    void uploadExecutionImagesTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .imageUrl(
                                "https://cdn.example.com/missions/test-user-123/1/2026-04-03_uuid1.jpg")
                        .imageUrls(
                                java.util.List.of(
                                        "https://cdn.example.com/missions/test-user-123/1/2026-04-03_uuid1.jpg",
                                        "https://cdn.example.com/missions/test-user-123/1/2026-04-03_uuid2.jpg"))
                        .completedAt(LocalDateTime.now())
                        .build();

        when(executionService.uploadExecutionImages(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenReturn(response);

        MockMultipartFile image1 =
                new MockMultipartFile(
                        "images",
                        "image-1.jpg",
                        MediaType.IMAGE_JPEG_VALUE,
                        "fake-content-1".getBytes());
        MockMultipartFile image2 =
                new MockMultipartFile(
                        "images",
                        "image-2.jpg",
                        MediaType.IMAGE_JPEG_VALUE,
                        "fake-content-2".getBytes());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.multipart(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/images",
                                                1L,
                                                LocalDate.now().toString())
                                        .file(image1)
                                        .file(image2)
                                        .with(user(MOCK_USER_ID)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-16. 이미지 다중 업로드 (QA-53)",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "완료된 미션 실행에 이미지를 업로드합니다. instanceId"
                                                                    + " 파라미터로 고정 미션의 특정 인스턴스를 지정할 수"
                                                                    + " 있습니다 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("instanceId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "고정 미션 인스턴스 ID")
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("상태"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "대표 이미지 URL (호환:"
                                                                                    + " imageUrls[0])")
                                                                        .optional(),
                                                                fieldWithPath("value.image_urls")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "이미지 URL 배열 (QA-53,"
                                                                                    + " sort_order"
                                                                                    + " 순)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName(
            "DELETE /api/v1/missions/{missionId}/executions/{executionDate}/images : URL 삭제"
                    + " (QA-53)")
    void deleteExecutionImageTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .imageUrl(null)
                        .completedAt(LocalDateTime.now())
                        .build();

        when(executionService.deleteExecutionImageByUrl(
                        anyLong(), anyString(), any(LocalDate.class), anyString(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.delete(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/images",
                                                1L,
                                                LocalDate.now().toString())
                                        .param(
                                                "image_url",
                                                "https://cdn.example.com/missions/test-user-123/1/2026-04-03_uuid.jpg")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-17. 이미지 삭제",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "완료된 미션 실행의 이미지를 삭제합니다. instanceId"
                                                                    + " 파라미터로 고정 미션의 특정 인스턴스를 지정할 수"
                                                                    + " 있습니다 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("instanceId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "고정 미션 인스턴스 ID")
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("상태"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "대표 이미지 URL (삭제 후"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath("value.image_urls")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "이미지 URL 배열 (QA-53,"
                                                                                    + " sort_order"
                                                                                    + " 순)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("피드 공유 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/missions/{missionId}/executions/{executionDate}/share : 피드 공유")
    void shareExecutionToFeedTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .isSharedToFeed(true)
                        .completedAt(LocalDateTime.now())
                        .build();

        when(executionService.shareExecutionToFeed(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/share",
                                                1L,
                                                LocalDate.now().toString())
                                        .with(user(MOCK_USER_ID))
                                        .param("feedVisibility", "PUBLIC")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-18. 피드 공유",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "완료된 미션 실행을 피드에 공유합니다. instanceId"
                                                                    + " 파라미터로 고정 미션의 특정 인스턴스를 지정할 수"
                                                                    + " 있습니다 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("instanceId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "고정 미션 인스턴스 ID")
                                                                        .optional(),
                                                                parameterWithName("feedVisibility")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "피드 공개범위 (PUBLIC,"
                                                                                    + " FRIENDS,"
                                                                                    + " PRIVATE)")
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("상태"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "피드 공유 여부 (true)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("DELETE /api/v1/missions/{missionId}/executions/{executionDate}/share : 피드 공유 취소")
    void unshareExecutionFromFeedTest() throws Exception {
        // given
        MissionExecutionResponse response =
                MissionExecutionResponse.builder()
                        .id(1L)
                        .missionId(1L)
                        .missionTitle("30일 운동 챌린지")
                        .userId(MOCK_USER_ID)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(50)
                        .isSharedToFeed(false)
                        .completedAt(LocalDateTime.now())
                        .build();

        when(executionService.unshareExecutionFromFeed(
                        anyLong(), anyString(), any(LocalDate.class), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.delete(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}/share",
                                                1L,
                                                LocalDate.now().toString())
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-19. 피드 공유 취소",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "피드에 공유된 미션 실행 공유를 취소합니다."
                                                                    + " instanceId 파라미터로 고정 미션의 특정"
                                                                    + " 인스턴스를 지정할 수 있습니다 (JWT 토큰 인증"
                                                                    + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("instanceId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "고정 미션 인스턴스 ID")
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
                                                                        .description("미션 실행 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("실행 ID"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath("value.mission_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 제목")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 카테고리명")
                                                                        .optional(),
                                                                fieldWithPath("value.mission_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("실행 날짜"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("상태"),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.participant_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참여자 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성일시")
                                                                        .optional(),
                                                                fieldWithPath("value.note")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("메모")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_shared_to_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "피드 공유 여부 (false)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.feed_visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "피드 공개범위"
                                                                                    + " (PUBLIC/FRIENDS/GUILD/PRIVATE)")
                                                                        .optional(),
                                                                fieldWithPath("value.completed_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("완료 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("소요 시간 (분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_auto_completed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동 완료 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.daily_simple_exp_capped")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "SIMPLE 일일 EXP 한도"
                                                                                    + " 도달로 EXP=0"
                                                                                    + " 처리됨")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("LUT-551: autoEnded=true 는 서비스로 그대로 전달된다 (클라이언트 목표시간 자동 종료)")
    void completeExecution_autoEndedTrue_passesThrough() throws Exception {
        when(executionService.completeExecution(
                        anyLong(), anyString(), any(LocalDate.class), any(), any(), anyBoolean()))
                .thenReturn(MissionExecutionResponse.builder().id(1L).missionId(1L).build());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}/complete",
                                        1L,
                                        LocalDate.now().toString())
                                .with(user(MOCK_USER_ID))
                                .param("autoEnded", "true"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(executionService)
                .completeExecution(
                        eq(1L), anyString(), any(LocalDate.class), any(), any(), eq(true));
    }

    @Test
    @DisplayName("LUT-551: autoEnded 미지정이면 false 로 전달된다 (유저 직접 완료)")
    void completeExecution_autoEndedDefault_false() throws Exception {
        when(executionService.completeExecution(
                        anyLong(), anyString(), any(LocalDate.class), any(), any(), anyBoolean()))
                .thenReturn(MissionExecutionResponse.builder().id(1L).missionId(1L).build());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.patch(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}/complete",
                                        1L,
                                        LocalDate.now().toString())
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(executionService)
                .completeExecution(
                        eq(1L), anyString(), any(LocalDate.class), any(), any(), eq(false));
    }

    @Test
    @DisplayName(
            "DELETE /api/v1/missions/{missionId}/executions/{executionDate} : 완료한 미션 수행 취소"
                    + " (LUT-860)")
    void cancelCompletedExecutionTest() throws Exception {
        // given
        LocalDate executionDate = LocalDate.of(2026, 11, 26);
        when(executionCancelService.cancel(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenReturn(new MissionExecutionCancelResponse(1L, executionDate, 10, 20, 5));

        // when — DELETE 의 쿼리 값은 queryParam 으로 보낸다(param 은 폼 값으로 잡힌다)
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.delete(
                                                "/api/v1/missions/{missionId}/executions/{executionDate}",
                                                1L,
                                                executionDate.toString())
                                        .queryParam("instanceId", "77")
                                        .header("X-Timezone", "Asia/Seoul")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "미션실행-21. 완료한 미션 수행 취소",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Mission Execution")
                                                        .description(
                                                                "오늘 완료한 미션 수행을 취소한다 (LUT-860, JWT"
                                                                    + " 토큰 인증 필요). 수행을 대기 상태로 되돌리고"
                                                                    + " 받은 경험치·기록(사진·메모·피드 공유)을"
                                                                    + " 지운다. 레벨은 내리지 않으며 현재 레벨 경험치로"
                                                                    + " 모자란 양은 누적 마이너스"
                                                                    + " 경험치(exp_debt)로 남아 다음 미션"
                                                                    + " 경험치에서 먼저 빠진다. 진행 중인 수행은 대상이"
                                                                    + " 아니다(/skip). 오류: 404 050701"
                                                                    + " 수행 기록 없음 · 400 050702 완료한"
                                                                    + " 수행이 아님 · 400 050703 오늘 완료한"
                                                                    + " 수행이 아님")
                                                        .pathParameters(
                                                                parameterWithName("missionId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("미션 ID"),
                                                                parameterWithName("executionDate")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "실행 날짜"
                                                                                    + " (yyyy-MM-dd)"))
                                                        .queryParameters(
                                                                parameterWithName("instanceId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "고정 미션 인스턴스 ID (없으면"
                                                                                    + " 그 날짜의 마지막"
                                                                                    + " 완료 인스턴스, 일반"
                                                                                    + " 미션은 무시)")
                                                                        .optional())
                                                        .requestHeaders(
                                                                headerWithName("X-Timezone")
                                                                        .description(
                                                                                "\"오늘\" 을 정하는 시간대"
                                                                                    + " (없거나 잘못되면"
                                                                                    + " Asia/Seoul)")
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
                                                                        .description("취소 결과"),
                                                                fieldWithPath("value.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 ID"),
                                                                fieldWithPath(
                                                                                "value.execution_date")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "취소한 수행의 실행 날짜"
                                                                                    + " (yyyy-MM-dd)"),
                                                                fieldWithPath("value.exp_cancelled")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "되돌린 미션 경험치 (한도에 걸려"
                                                                                    + " 0 을 받았던"
                                                                                    + " 수행이면 0)"),
                                                                fieldWithPath(
                                                                                "value.milestone_exp_cancelled")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "같이 되돌린 일일 체크 미션"
                                                                                    + " 마일스톤 보너스"
                                                                                    + " (없으면 0)"),
                                                                fieldWithPath("value.exp_debt")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "취소 뒤 남은 누적 마이너스"
                                                                                    + " 경험치 — 다음 미션"
                                                                                    + " 경험치에서 먼저"
                                                                                    + " 뺀다"))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.mission_id").value(1))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.execution_date")
                                .value("2026-11-26"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.exp_cancelled").value(10))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.milestone_exp_cancelled").value(20))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.exp_debt").value(5));

        verify(executionCancelService).cancel(1L, MOCK_USER_ID, executionDate, 77L, "Asia/Seoul");
    }

    @Test
    @DisplayName("LUT-860: X-Timezone 헤더 값을 서비스로 그대로 넘긴다")
    void cancelCompletedExecution_passesTimezoneHeader() throws Exception {
        LocalDate executionDate = LocalDate.of(2026, 11, 26);
        when(executionCancelService.cancel(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenReturn(new MissionExecutionCancelResponse(3L, executionDate, 0, 0, 0));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.delete(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}",
                                        3L,
                                        executionDate.toString())
                                .header("X-Timezone", "America/New_York")
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(executionCancelService)
                .cancel(
                        eq(3L),
                        eq(MOCK_USER_ID),
                        eq(executionDate),
                        isNull(),
                        eq("America/New_York"));
    }

    @Test
    @DisplayName("LUT-860: 헤더·instanceId 가 없으면 둘 다 null 로 넘긴다 (시간대 기본값은 서비스가 정한다)")
    void cancelCompletedExecution_withoutHeaderAndInstanceId_passesNulls() throws Exception {
        LocalDate executionDate = LocalDate.of(2026, 11, 26);
        when(executionCancelService.cancel(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenReturn(new MissionExecutionCancelResponse(3L, executionDate, 10, 0, 0));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.delete(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}",
                                        3L,
                                        executionDate.toString())
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(executionCancelService)
                .cancel(eq(3L), eq(MOCK_USER_ID), eq(executionDate), isNull(), isNull());
    }

    @Test
    @DisplayName("LUT-860: 수행 기록이 없으면 404 + 050701")
    void cancelCompletedExecution_notFound_404() throws Exception {
        when(executionCancelService.cancel(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenThrow(MissionExecutionCancelException.notFound());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.delete(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}",
                                        1L,
                                        "2026-11-26")
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isNotFound())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("050701"));
    }

    @Test
    @DisplayName("LUT-860: 완료한 수행이 아니면 400 + 050702, 오늘 완료한 수행이 아니면 400 + 050703")
    void cancelCompletedExecution_badRequest_400() throws Exception {
        when(executionCancelService.cancel(
                        anyLong(), anyString(), any(LocalDate.class), any(), any()))
                .thenThrow(MissionExecutionCancelException.notCompleted())
                .thenThrow(MissionExecutionCancelException.notToday());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.delete(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}",
                                        1L,
                                        "2026-11-26")
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("050702"));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.delete(
                                        "/api/v1/missions/{missionId}/executions/{executionDate}",
                                        1L,
                                        "2026-11-26")
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("050703"));
    }
}
