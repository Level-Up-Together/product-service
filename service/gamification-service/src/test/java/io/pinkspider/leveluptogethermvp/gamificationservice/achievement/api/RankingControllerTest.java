package io.pinkspider.leveluptogethermvp.gamificationservice.achievement.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.epages.restdocs.apispec.SimpleType;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application.RankingService;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.LevelRankingResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.RankingResponse;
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
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = RankingController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RankingControllerTest {

    @Autowired protected MockMvc mockMvc;

    @MockitoBean private RankingService rankingService;

    private static final String MOCK_USER_ID = "test-user-123";

    private List<RankingResponse> createMockRankings() {
        return List.of(
                RankingResponse.builder()
                        .rank(1L)
                        .userId("user-001")
                        .rankingPoints(15000L)
                        .totalMissionCompletions(100)
                        .maxStreak(30)
                        .totalAchievementsCompleted(25)
                        .nickname("최강자")
                        .userLevel(50)
                        .equippedTitleName("레전드")
                        // LUT-424: 1위 행에만 장착 아이템 희귀도 예시 부여
                        .equippedItemRarities(
                                List.of(new EquippedItemRarityDto("HEAD", TitleRarity.EPIC)))
                        .build(),
                RankingResponse.builder()
                        .rank(2L)
                        .userId("user-002")
                        .rankingPoints(12000L)
                        .totalMissionCompletions(80)
                        .maxStreak(25)
                        .totalAchievementsCompleted(20)
                        .nickname("도전왕")
                        .userLevel(45)
                        .equippedTitleName("챔피언")
                        .build());
    }

    @Test
    @DisplayName("GET /api/v1/rankings : 종합 랭킹 조회")
    void getOverallRankingTest() throws Exception {
        // given
        Page<RankingResponse> page = new PageImpl<>(createMockRankings(), PageRequest.of(0, 20), 2);

        when(rankingService.getOverallRanking(any(Pageable.class), any())).thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-01. 종합 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description("종합 랭킹 조회")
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
                                                                        .description("페이징된 랭킹"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("랭킹 목록"),
                                                                fieldWithPath(
                                                                                "value.content[].rank")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("순위"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].ranking_points")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("랭킹 포인트"),
                                                                fieldWithPath(
                                                                                "value.content[].total_mission_completions")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("총 미션 완료 수"),
                                                                fieldWithPath(
                                                                                "value.content[].max_streak")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 연속 활동일"),
                                                                fieldWithPath(
                                                                                "value.content[].total_achievements_completed")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("총 업적 완료 수"),
                                                                fieldWithPath(
                                                                                "value.content[].nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("닉네임")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("장착 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].left_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].right_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "장착 아이템 타입·희귀도 (썸네일"
                                                                                    + " 등급 표식용,"
                                                                                    + " LUT-424)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (BASIC/FULL/HEAD/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 희귀도"
                                                                                    + " (COMMON~MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.page_number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 번호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.page_size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬됨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.offset")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("오프셋")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.paged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("페이징 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.unpaged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비페이징 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수")
                                                                        .optional(),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수")
                                                                        .optional(),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional(),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호")
                                                                        .optional(),
                                                                fieldWithPath("value.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬됨")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬")
                                                                        .optional(),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.number_of_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 요소 수")
                                                                        .optional(),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비어있음 여부")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/missions : 미션 완료 랭킹")
    void getMissionRankingTest() throws Exception {
        // given
        Page<RankingResponse> page = new PageImpl<>(createMockRankings(), PageRequest.of(0, 20), 2);

        when(rankingService.getMissionCompletionRanking(any(Pageable.class), any()))
                .thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/missions")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-02. 미션 완료 랭킹",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description("미션 완료 수 기준 랭킹")
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 번호")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/streaks : 연속 활동 랭킹")
    void getStreakRankingTest() throws Exception {
        // given
        Page<RankingResponse> page = new PageImpl<>(createMockRankings(), PageRequest.of(0, 20), 2);

        when(rankingService.getStreakRanking(any(Pageable.class), any())).thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/streaks")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-03. 연속 활동 랭킹",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description("연속 활동일 기준 랭킹")
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 번호")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/achievements : 업적 달성 랭킹")
    void getAchievementRankingTest() throws Exception {
        // given
        Page<RankingResponse> page = new PageImpl<>(createMockRankings(), PageRequest.of(0, 20), 2);

        when(rankingService.getAchievementRanking(any(Pageable.class), any())).thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/rankings/achievements")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-04. 업적 달성 랭킹",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description("업적 달성 수 기준 랭킹")
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 번호")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/my : 내 랭킹 조회")
    void getMyRankingTest() throws Exception {
        // given
        RankingResponse response =
                RankingResponse.builder()
                        .rank(15L)
                        .userId(MOCK_USER_ID)
                        .rankingPoints(5000L)
                        .totalMissionCompletions(50)
                        .maxStreak(15)
                        .totalAchievementsCompleted(10)
                        .nickname("테스트유저")
                        .userLevel(25)
                        .equippedTitleName("도전자")
                        .build();

        when(rankingService.getMyRanking(anyString(), any())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/my")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-05. 내 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description("내 랭킹 정보 조회 (JWT 토큰 인증 필요)")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("내 랭킹 정보"),
                                                                fieldWithPath("value.rank")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("순위"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.ranking_points")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("랭킹 포인트"),
                                                                fieldWithPath(
                                                                                "value.total_mission_completions")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("총 미션 완료 수"),
                                                                fieldWithPath("value.max_streak")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 연속 활동일"),
                                                                fieldWithPath(
                                                                                "value.total_achievements_completed")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("총 업적 완료 수"),
                                                                fieldWithPath("value.nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("닉네임")
                                                                        .optional(),
                                                                fieldWithPath("value.user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("장착 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.left_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.right_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "장착 아이템 타입·희귀도 (썸네일"
                                                                                    + " 등급 표식용,"
                                                                                    + " LUT-424)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (BASIC/FULL/HEAD/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 희귀도"
                                                                                    + " (COMMON~MYTHIC)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/nearby : 주변 랭킹 조회")
    void getNearbyRankingTest() throws Exception {
        // given
        List<RankingResponse> responses =
                List.of(
                        RankingResponse.builder()
                                .rank(13L)
                                .userId("user-013")
                                .rankingPoints(5200L)
                                .build(),
                        RankingResponse.builder()
                                .rank(14L)
                                .userId("user-014")
                                .rankingPoints(5100L)
                                .build(),
                        RankingResponse.builder()
                                .rank(15L)
                                .userId(MOCK_USER_ID)
                                .rankingPoints(5000L)
                                .build(),
                        RankingResponse.builder()
                                .rank(16L)
                                .userId("user-016")
                                .rankingPoints(4900L)
                                .build(),
                        RankingResponse.builder()
                                .rank(17L)
                                .userId("user-017")
                                .rankingPoints(4800L)
                                .build());

        when(rankingService.getNearbyRanking(anyString(), anyInt())).thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/nearby")
                                        .with(user(MOCK_USER_ID))
                                        .param("range", "5")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-06. 주변 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "내 위아래 N명의 랭킹 조회 (JWT 토큰 인증 필요)")
                                                        .queryParameters(
                                                                parameterWithName("range")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "위아래 표시할 인원 수 (기본값:"
                                                                                        + " 5)")
                                                                        .optional())
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("주변 랭킹 목록"),
                                                                fieldWithPath("value[].rank")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("순위"),
                                                                fieldWithPath("value[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value[].ranking_points")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("랭킹 포인트"),
                                                                fieldWithPath(
                                                                                "value[].total_mission_completions")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("총 미션 완료 수")
                                                                        .optional(),
                                                                fieldWithPath("value[].max_streak")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("최대 연속 활동일")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].total_achievements_completed")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("총 업적 완료 수")
                                                                        .optional(),
                                                                fieldWithPath("value[].nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("닉네임")
                                                                        .optional(),
                                                                fieldWithPath("value[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].equipped_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("장착 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].equipped_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].equipped_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].left_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].right_title_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "장착 아이템 타입·희귀도 (썸네일"
                                                                                    + " 등급 표식용,"
                                                                                    + " LUT-424)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (BASIC/FULL/HEAD/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 희귀도"
                                                                                    + " (COMMON~MYTHIC)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    private LevelRankingResponse createMockLevelRanking(
            long rank, String userId, int level, int totalExp) {
        return LevelRankingResponse.builder()
                .rank(rank)
                .userId(userId)
                .nickname("유저" + rank)
                .currentLevel(level)
                .currentExp(totalExp % 1000)
                .totalExp(totalExp)
                .totalUsers(100L)
                .percentile(rank / 100.0 * 100)
                // LUT-424: 1위 행에만 장착 아이템 희귀도 예시 부여
                .equippedItemRarities(
                        rank == 1L
                                ? List.of(new EquippedItemRarityDto("HEAD", TitleRarity.EPIC))
                                : List.of())
                // LUT-275: 1위 행에만 진행중 미션 예시 부여 (없는 유저는 null 임을 함께 문서화)
                .inProgressMission(
                        rank == 1L
                                ? LevelRankingResponse.InProgressMissionInfo.builder()
                                        .missionId(11L)
                                        .categoryId(1L)
                                        .categoryName("운동")
                                        .title("달리기 30분")
                                        .visibility("PUBLIC")
                                        .isVisible(true)
                                        .startedAt(java.time.LocalDateTime.of(2026, 1, 1, 10, 0))
                                        .build()
                                : null)
                .build();
    }

    /** LUT-297: 주간/월간 랭킹 목업 (기간 획득 경험치 포함, 1위 행에만 진행중 미션 예시) */
    private LevelRankingResponse createMockPeriodRanking(
            long rank, String userId, int level, int totalExp, long periodExp) {
        return LevelRankingResponse.builder()
                .rank(rank)
                .userId(userId)
                .nickname("유저" + rank)
                .currentLevel(level)
                .currentExp(totalExp % 1000)
                .totalExp(totalExp)
                .periodExp(periodExp)
                .totalUsers(100L)
                .percentile(rank / 100.0 * 100)
                .inProgressMission(
                        rank == 1L
                                ? LevelRankingResponse.InProgressMissionInfo.builder()
                                        .missionId(11L)
                                        .categoryId(1L)
                                        .categoryName("운동")
                                        .title("달리기 30분")
                                        .visibility("PUBLIC")
                                        .isVisible(true)
                                        .startedAt(java.time.LocalDateTime.of(2026, 1, 1, 10, 0))
                                        .build()
                                : null)
                .build();
    }

    /** LUT-297: 실시간/주간/월간 랭킹 공통 응답 필드 (전체 레벨 랭킹과 동일 + period_exp) */
    private FieldDescriptor[] levelRankingPageResponseFields() {
        return new FieldDescriptor[] {
            fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"),
            fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"),
            fieldWithPath("value").type(JsonFieldType.OBJECT).description("페이징된 랭킹"),
            fieldWithPath("value.content[]").type(JsonFieldType.ARRAY).description("랭킹 목록"),
            fieldWithPath("value.content[].rank").type(JsonFieldType.NUMBER).description("순위"),
            fieldWithPath("value.content[].user_id")
                    .type(JsonFieldType.STRING)
                    .description("사용자 ID"),
            fieldWithPath("value.content[].nickname")
                    .type(JsonFieldType.STRING)
                    .description("닉네임")
                    .optional(),
            fieldWithPath("value.content[].profile_image_url")
                    .type(JsonFieldType.STRING)
                    .description("프로필 이미지 URL")
                    .optional(),
            fieldWithPath("value.content[].country_code")
                    .type(JsonFieldType.STRING)
                    .description(
                            "닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO 3166-1 alpha-2 국가 코드, 아니면 null (LUT-904)")
                    .optional(),
            fieldWithPath("value.content[].equipped_title")
                    .type(JsonFieldType.STRING)
                    .description("장착 칭호")
                    .optional(),
            fieldWithPath("value.content[].equipped_title_rarity")
                    .type(JsonFieldType.STRING)
                    .description("칭호 등급")
                    .optional(),
            fieldWithPath("value.content[].equipped_title_color_code")
                    .type(JsonFieldType.STRING)
                    .description("칭호 색상 코드")
                    .optional(),
            fieldWithPath("value.content[].left_title")
                    .type(JsonFieldType.STRING)
                    .description("좌측 칭호")
                    .optional(),
            fieldWithPath("value.content[].left_title_rarity")
                    .type(JsonFieldType.STRING)
                    .description("좌측 칭호 등급")
                    .optional(),
            fieldWithPath("value.content[].right_title")
                    .type(JsonFieldType.STRING)
                    .description("우측 칭호")
                    .optional(),
            fieldWithPath("value.content[].right_title_rarity")
                    .type(JsonFieldType.STRING)
                    .description("우측 칭호 등급")
                    .optional(),
            fieldWithPath("value.content[].is_subscriber")
                    .type(JsonFieldType.BOOLEAN)
                    .description("구독자 여부 — 구독 권한(활성·체험·유예 기간)이 있으면 true (썸네일 테두리용, LUT-1037)"),
            fieldWithPath("value.content[].equipped_item_rarities")
                    .type(JsonFieldType.ARRAY)
                    .description("장착 아이템 타입·희귀도 (썸네일 등급 표식용, LUT-424)")
                    .optional(),
            fieldWithPath("value.content[].equipped_item_rarities[].item_type")
                    .type(JsonFieldType.STRING)
                    .description("아이템 타입 (BASIC/FULL/HEAD/EFFECT/ETC)")
                    .optional(),
            fieldWithPath("value.content[].equipped_item_rarities[].rarity")
                    .type(JsonFieldType.STRING)
                    .description("아이템 희귀도 (COMMON~MYTHIC)")
                    .optional(),
            fieldWithPath("value.content[].current_level")
                    .type(JsonFieldType.NUMBER)
                    .description("현재 레벨"),
            fieldWithPath("value.content[].current_exp")
                    .type(JsonFieldType.NUMBER)
                    .description("현재 경험치"),
            fieldWithPath("value.content[].total_exp")
                    .type(JsonFieldType.NUMBER)
                    .description("누적 총 경험치"),
            fieldWithPath("value.content[].total_users")
                    .type(JsonFieldType.NUMBER)
                    .description("전체 사용자 수"),
            fieldWithPath("value.content[].percentile")
                    .type(JsonFieldType.NUMBER)
                    .description("상위 몇 % (예: 5.0 = 상위 5%)"),
            fieldWithPath("value.content[].period_exp")
                    .type(JsonFieldType.NUMBER)
                    .description("기간 획득 경험치 (주간/월간 정렬 기준, 실시간 랭킹에서는 null, LUT-297)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission")
                    .type(JsonFieldType.OBJECT)
                    .description("현재 실시간 진행중인 미션 (없으면 null, LUT-275)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.mission_id")
                    .type(JsonFieldType.NUMBER)
                    .description("미션 ID (비노출 시 null)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.category_id")
                    .type(JsonFieldType.NUMBER)
                    .description("카테고리 ID (비노출 시 null)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.category_name")
                    .type(JsonFieldType.STRING)
                    .description("카테고리명 (locale 적용, 비노출 시 null)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.title")
                    .type(JsonFieldType.STRING)
                    .description("미션명 (비노출 시 null)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.visibility")
                    .type(JsonFieldType.STRING)
                    .description("미션 공개범위")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.is_visible")
                    .type(JsonFieldType.BOOLEAN)
                    .description("조회자 노출 여부 — false면 미션 정보가 null 마스킹됨 (PUBLIC 또는 본인만 true)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.started_at")
                    .type(JsonFieldType.STRING)
                    .description("시작 시각")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.translation")
                    .type(JsonFieldType.OBJECT)
                    .description(
                            "LUT-946: 미션명 번역 (캘린더 블록과 같은 모양 — title 만). 보이는 미션만, 읽는 사람이 만든 미션·그"
                                    + " 언어 제목이 있는 미션은 번역 안 함")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.translation.title")
                    .type(JsonFieldType.STRING)
                    .description("번역한 미션명 (번역했을 때만)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.translation.source_locale")
                    .type(JsonFieldType.STRING)
                    .description("원문 언어 (모르면 없음)")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.translation.target_locale")
                    .type(JsonFieldType.STRING)
                    .description("번역한 언어")
                    .optional(),
            fieldWithPath("value.content[].in_progress_mission.translation.is_translated")
                    .type(JsonFieldType.BOOLEAN)
                    .description("번역했는가")
                    .optional(),
            fieldWithPath("value.pageable")
                    .type(JsonFieldType.OBJECT)
                    .description("페이징 정보")
                    .optional(),
            fieldWithPath("value.pageable.page_number")
                    .type(JsonFieldType.NUMBER)
                    .description("페이지 번호")
                    .optional(),
            fieldWithPath("value.pageable.page_size")
                    .type(JsonFieldType.NUMBER)
                    .description("페이지 크기")
                    .optional(),
            fieldWithPath("value.pageable.sort")
                    .type(JsonFieldType.OBJECT)
                    .description("정렬 정보")
                    .optional(),
            fieldWithPath("value.pageable.sort.empty")
                    .type(JsonFieldType.BOOLEAN)
                    .description("정렬 비어있음")
                    .optional(),
            fieldWithPath("value.pageable.sort.sorted")
                    .type(JsonFieldType.BOOLEAN)
                    .description("정렬됨")
                    .optional(),
            fieldWithPath("value.pageable.sort.unsorted")
                    .type(JsonFieldType.BOOLEAN)
                    .description("미정렬")
                    .optional(),
            fieldWithPath("value.pageable.offset")
                    .type(JsonFieldType.NUMBER)
                    .description("오프셋")
                    .optional(),
            fieldWithPath("value.pageable.paged")
                    .type(JsonFieldType.BOOLEAN)
                    .description("페이징 여부")
                    .optional(),
            fieldWithPath("value.pageable.unpaged")
                    .type(JsonFieldType.BOOLEAN)
                    .description("비페이징 여부")
                    .optional(),
            fieldWithPath("value.total_elements")
                    .type(JsonFieldType.NUMBER)
                    .description("전체 요소 수")
                    .optional(),
            fieldWithPath("value.total_pages")
                    .type(JsonFieldType.NUMBER)
                    .description("전체 페이지 수")
                    .optional(),
            fieldWithPath("value.last")
                    .type(JsonFieldType.BOOLEAN)
                    .description("마지막 페이지 여부")
                    .optional(),
            fieldWithPath("value.size").type(JsonFieldType.NUMBER).description("페이지 크기").optional(),
            fieldWithPath("value.number")
                    .type(JsonFieldType.NUMBER)
                    .description("현재 페이지 번호")
                    .optional(),
            fieldWithPath("value.sort").type(JsonFieldType.OBJECT).description("정렬 정보").optional(),
            fieldWithPath("value.sort.empty")
                    .type(JsonFieldType.BOOLEAN)
                    .description("정렬 비어있음")
                    .optional(),
            fieldWithPath("value.sort.sorted")
                    .type(JsonFieldType.BOOLEAN)
                    .description("정렬됨")
                    .optional(),
            fieldWithPath("value.sort.unsorted")
                    .type(JsonFieldType.BOOLEAN)
                    .description("미정렬")
                    .optional(),
            fieldWithPath("value.first")
                    .type(JsonFieldType.BOOLEAN)
                    .description("첫 페이지 여부")
                    .optional(),
            fieldWithPath("value.number_of_elements")
                    .type(JsonFieldType.NUMBER)
                    .description("현재 페이지 요소 수")
                    .optional(),
            fieldWithPath("value.empty")
                    .type(JsonFieldType.BOOLEAN)
                    .description("비어있음 여부")
                    .optional()
        };
    }

    @Test
    @DisplayName("GET /api/v1/rankings/level : 전체 레벨 랭킹 조회")
    void getLevelRankingTest() throws Exception {
        // given
        Page<LevelRankingResponse> page =
                new PageImpl<>(
                        List.of(
                                createMockLevelRanking(1L, "user-001", 50, 150000),
                                createMockLevelRanking(2L, "user-002", 48, 140000)),
                        PageRequest.of(0, 20),
                        2);

        when(rankingService.getLevelRanking(any(Pageable.class), any(), any())).thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/level")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-07. 전체 레벨 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description("레벨 + 총 경험치 기준 전체 랭킹 조회")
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
                                                                        .description("페이징된 레벨 랭킹"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("랭킹 목록"),
                                                                fieldWithPath(
                                                                                "value.content[].rank")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("순위"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("닉네임")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("프로필 이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "닉네임 옆 국기 — 국기 표시를"
                                                                                    + " 켠 유저만 ISO"
                                                                                    + " 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null"
                                                                                    + " (LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("장착 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "구독자 여부 — 구독"
                                                                                    + " 권한(활성·체험·유예"
                                                                                    + " 기간)이 있으면"
                                                                                    + " true (썸네일"
                                                                                    + " 테두리용,"
                                                                                    + " LUT-1037)"),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "장착 아이템 타입·희귀도 (썸네일"
                                                                                    + " 등급 표식용,"
                                                                                    + " LUT-424)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (BASIC/FULL/HEAD/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 희귀도"
                                                                                    + " (COMMON~MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].current_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 레벨"),
                                                                fieldWithPath(
                                                                                "value.content[].current_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 경험치"),
                                                                fieldWithPath(
                                                                                "value.content[].total_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("누적 총 경험치"),
                                                                fieldWithPath(
                                                                                "value.content[].total_users")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 사용자 수"),
                                                                fieldWithPath(
                                                                                "value.content[].percentile")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "상위 몇 % (예: 5.0 ="
                                                                                    + " 상위 5%)"),
                                                                fieldWithPath(
                                                                                "value.content[].period_exp")
                                                                        .description(
                                                                                "주간/월간 랭킹 전용 기간 획득"
                                                                                    + " 경험치 (그 외"
                                                                                    + " 랭킹에서는 null,"
                                                                                    + " LUT-297)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "현재 실시간 진행중인 미션"
                                                                                    + " (없으면 null,"
                                                                                    + " LUT-275)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 ID (비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "카테고리 ID (비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "카테고리명 (locale 적용,"
                                                                                        + " 비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션명 (비노출 시 null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 공개범위")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.is_visible")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "조회자 노출 여부 — false면"
                                                                                    + " 미션 정보가 null"
                                                                                    + " 마스킹됨"
                                                                                    + " (PUBLIC 또는"
                                                                                    + " 본인만 true)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 시각")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.page_number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 번호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.page_size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬됨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.offset")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("오프셋")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.paged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("페이징 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.unpaged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비페이징 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수")
                                                                        .optional(),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수")
                                                                        .optional(),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional(),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호")
                                                                        .optional(),
                                                                fieldWithPath("value.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬됨")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬")
                                                                        .optional(),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.number_of_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 요소 수")
                                                                        .optional(),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비어있음 여부")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/level/category/{category} : 카테고리별 레벨 랭킹 조회")
    void getLevelRankingByCategoryTest() throws Exception {
        // given
        Page<LevelRankingResponse> page =
                new PageImpl<>(
                        List.of(
                                createMockLevelRanking(1L, "user-001", 50, 150000),
                                createMockLevelRanking(2L, "user-002", 48, 140000)),
                        PageRequest.of(0, 20),
                        2);

        when(rankingService.getLevelRankingByCategory(
                        anyString(), any(Pageable.class), any(), any()))
                .thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/rankings/level/category/{category}",
                                                "HEALTH")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-08. 카테고리별 레벨 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description("카테고리별 경험치 획득 기준 레벨 랭킹 조회")
                                                        .pathParameters(
                                                                parameterWithName("category")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "미션 카테고리 코드 (예:"
                                                                                    + " HEALTH,"
                                                                                    + " STUDY)"))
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
                                                                                "페이징된 카테고리별 레벨 랭킹"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("랭킹 목록"),
                                                                fieldWithPath(
                                                                                "value.content[].rank")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("순위"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("닉네임")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("프로필 이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "닉네임 옆 국기 — 국기 표시를"
                                                                                    + " 켠 유저만 ISO"
                                                                                    + " 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null"
                                                                                    + " (LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("장착 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "구독자 여부 — 구독"
                                                                                    + " 권한(활성·체험·유예"
                                                                                    + " 기간)이 있으면"
                                                                                    + " true (썸네일"
                                                                                    + " 테두리용,"
                                                                                    + " LUT-1037)"),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "장착 아이템 타입·희귀도 (썸네일"
                                                                                    + " 등급 표식용,"
                                                                                    + " LUT-424)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (BASIC/FULL/HEAD/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 희귀도"
                                                                                    + " (COMMON~MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].current_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 레벨"),
                                                                fieldWithPath(
                                                                                "value.content[].current_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 경험치"),
                                                                fieldWithPath(
                                                                                "value.content[].total_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("누적 총 경험치"),
                                                                fieldWithPath(
                                                                                "value.content[].total_users")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 사용자 수"),
                                                                fieldWithPath(
                                                                                "value.content[].percentile")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("상위 몇 %"),
                                                                fieldWithPath(
                                                                                "value.content[].period_exp")
                                                                        .description(
                                                                                "주간/월간 랭킹 전용 기간 획득"
                                                                                    + " 경험치 (그 외"
                                                                                    + " 랭킹에서는 null,"
                                                                                    + " LUT-297)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "현재 실시간 진행중인 미션"
                                                                                    + " (없으면 null,"
                                                                                    + " LUT-275)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.mission_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "미션 ID (비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "카테고리 ID (비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "카테고리명 (locale 적용,"
                                                                                        + " 비노출 시"
                                                                                        + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션명 (비노출 시 null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("미션 공개범위")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.is_visible")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "조회자 노출 여부 — false면"
                                                                                    + " 미션 정보가 null"
                                                                                    + " 마스킹됨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].in_progress_mission.started_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("시작 시각")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.page_number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 번호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.page_size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional(),
                                                                fieldWithPath("value.pageable.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬됨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.offset")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("오프셋")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.paged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("페이징 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.pageable.unpaged")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비페이징 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수")
                                                                        .optional(),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수")
                                                                        .optional(),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부")
                                                                        .optional(),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기")
                                                                        .optional(),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호")
                                                                        .optional(),
                                                                fieldWithPath("value.sort")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("정렬 정보")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬 비어있음")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.sorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("정렬됨")
                                                                        .optional(),
                                                                fieldWithPath("value.sort.unsorted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("미정렬")
                                                                        .optional(),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.number_of_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 요소 수")
                                                                        .optional(),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("비어있음 여부")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/my/level : 내 레벨 랭킹 조회")
    void getMyLevelRankingTest() throws Exception {
        // given
        LevelRankingResponse response =
                LevelRankingResponse.builder()
                        .rank(15L)
                        .userId(MOCK_USER_ID)
                        .nickname("테스트유저")
                        .currentLevel(30)
                        .currentExp(500)
                        .totalExp(30500)
                        .totalUsers(100L)
                        .percentile(15.0)
                        .build();

        when(rankingService.getMyLevelRanking(anyString(), any())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/my/level")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-09. 내 레벨 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "내 레벨 + 경험치 기준 랭킹 조회 (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("내 레벨 랭킹 정보"),
                                                                fieldWithPath("value.rank")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("순위"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath("value.nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("닉네임")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("프로필 이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath("value.country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "닉네임 옆 국기 — 국기 표시를"
                                                                                    + " 켠 유저만 ISO"
                                                                                    + " 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null"
                                                                                    + " (LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("장착 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath("value.left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath("value.right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath("value.is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "구독자 여부 — 구독"
                                                                                    + " 권한(활성·체험·유예"
                                                                                    + " 기간)이 있으면"
                                                                                    + " true (썸네일"
                                                                                    + " 테두리용,"
                                                                                    + " LUT-1037)"),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "장착 아이템 타입·희귀도 (썸네일"
                                                                                    + " 등급 표식용,"
                                                                                    + " LUT-424)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (BASIC/FULL/HEAD/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 희귀도"
                                                                                    + " (COMMON~MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath("value.current_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 레벨"),
                                                                fieldWithPath("value.current_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 경험치"),
                                                                fieldWithPath("value.total_exp")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("누적 총 경험치"),
                                                                fieldWithPath("value.total_users")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 사용자 수"),
                                                                fieldWithPath("value.percentile")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "상위 몇 % (예: 5.0 ="
                                                                                    + " 상위 5%)"),
                                                                fieldWithPath("value.period_exp")
                                                                        .description(
                                                                                "주간/월간 랭킹 전용 기간 획득"
                                                                                    + " 경험치 (내 랭킹"
                                                                                    + " 단건에서는 항상"
                                                                                    + " null,"
                                                                                    + " LUT-297)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.in_progress_mission")
                                                                        .description(
                                                                                "현재 실시간 진행중인 미션 (목록"
                                                                                    + " API 전용 — 내"
                                                                                    + " 랭킹 단건에서는 항상"
                                                                                    + " null)")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/realtime : 실시간 랭킹 조회 (LUT-297)")
    void getRealtimeRankingTest() throws Exception {
        // given — 1위: PUBLIC 미션 노출, 2위: PRIVATE 미션 마스킹
        LevelRankingResponse first = createMockLevelRanking(1L, "user-001", 50, 150000);
        LevelRankingResponse second = createMockLevelRanking(2L, "user-002", 48, 140000);
        LevelRankingResponse.InProgressMissionInfo visibleMission =
                LevelRankingResponse.InProgressMissionInfo.builder()
                        .missionId(11L)
                        .categoryId(1L)
                        .categoryName("Exercise")
                        .title("새벽 달리기")
                        .visibility("PUBLIC")
                        .isVisible(true)
                        .startedAt(java.time.LocalDateTime.of(2026, 1, 1, 8, 0))
                        .build();
        // LUT-946: 진행 중 미션 이름 번역
        visibleMission.setTranslation(
                io.pinkspider.global.translation.dto.TranslationInfo.translated(
                        "Morning run", null, "ko", "en"));
        first.setInProgressMission(visibleMission);
        second.setInProgressMission(
                LevelRankingResponse.InProgressMissionInfo.builder()
                        .visibility("PRIVATE")
                        .isVisible(false)
                        .startedAt(java.time.LocalDateTime.of(2026, 1, 1, 9, 0))
                        .build());
        Page<LevelRankingResponse> page =
                new PageImpl<>(List.of(first, second), PageRequest.of(0, 20), 2);

        when(rankingService.getRealtimeRanking(any(Pageable.class), any(), any())).thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/realtime")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-10. 실시간 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "진행중 미션 보유 유저를 오래 진행한 순(started_at"
                                                                        + " 오름차순)으로 조회. 비로그인 접근 가능"
                                                                        + " (LUT-297)")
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
                                                                levelRankingPageResponseFields())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/level/weekly : 주간 레벨 랭킹 조회 (LUT-297)")
    void getWeeklyLevelRankingTest() throws Exception {
        // given
        Page<LevelRankingResponse> page =
                new PageImpl<>(
                        List.of(
                                createMockPeriodRanking(1L, "user-001", 50, 150000, 800L),
                                createMockPeriodRanking(2L, "user-002", 48, 140000, 300L)),
                        PageRequest.of(0, 20),
                        2);

        when(rankingService.getWeeklyLevelRanking(any(Pageable.class), any(), any(), any()))
                .thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/rankings/level/weekly")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .header("X-Timezone", "Asia/Seoul")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-11. 주간 레벨 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "이번주(X-Timezone 기준 월요일 시작) 획득 경험치 순"
                                                                    + " 랭킹. total_exp 는 누적 총 경험치,"
                                                                    + " period_exp 는 이번주 획득 경험치."
                                                                    + " 비로그인 접근 가능 (LUT-297)")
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
                                                                levelRankingPageResponseFields())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/level/monthly : 월간 레벨 랭킹 조회 (LUT-297)")
    void getMonthlyLevelRankingTest() throws Exception {
        // given
        Page<LevelRankingResponse> page =
                new PageImpl<>(
                        List.of(
                                createMockPeriodRanking(1L, "user-001", 50, 150000, 3200L),
                                createMockPeriodRanking(2L, "user-002", 48, 140000, 1500L)),
                        PageRequest.of(0, 20),
                        2);

        when(rankingService.getMonthlyLevelRanking(any(Pageable.class), any(), any(), any()))
                .thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/rankings/level/monthly")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .header("X-Timezone", "Asia/Seoul")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-12. 월간 레벨 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "이번달(X-Timezone 기준 1일 시작) 획득 경험치 순"
                                                                    + " 랭킹. total_exp 는 누적 총 경험치,"
                                                                    + " period_exp 는 이번달 획득 경험치."
                                                                    + " 비로그인 접근 가능 (LUT-297)")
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
                                                                levelRankingPageResponseFields())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/friends : 친구 랭킹 조회 (LUT-833)")
    void getFriendsLevelRankingTest() throws Exception {
        // given
        Page<LevelRankingResponse> page =
                new PageImpl<>(
                        List.of(
                                createMockPeriodRanking(1L, "friend-001", 50, 150000, 800L),
                                createMockPeriodRanking(2L, MOCK_USER_ID, 48, 140000, 300L)),
                        PageRequest.of(0, 20),
                        2);

        when(rankingService.getFriendsLevelRanking(
                        anyString(), eq(false), any(Pageable.class), any(), any()))
                .thenReturn(page);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/rankings/friends")
                                        .with(user(MOCK_USER_ID))
                                        .param("period", "WEEKLY")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .header("X-Timezone", "Asia/Seoul")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-15. 친구 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "나 + 수락된 친구만 모은 랭킹 (LUT-833). 기간(기본"
                                                                    + " 이번 주, X-Timezone 기준) 획득 경험치"
                                                                    + " 순이고 rank 는 친구 안에서의 순위다. 그"
                                                                    + " 기간에 얻은 것이 없는 친구도 period_exp"
                                                                    + " 0 으로 든다. 내가 차단한 유저 · 탈퇴 유저는"
                                                                    + " 빠지고, 친구가 없으면 빈 목록이다. JWT 토큰"
                                                                    + " 인증 필요")
                                                        .queryParameters(
                                                                parameterWithName("period")
                                                                        .description(
                                                                                "WEEKLY(기본) ·"
                                                                                    + " MONTHLY — 그"
                                                                                    + " 밖의 값은"
                                                                                    + " WEEKLY 로"
                                                                                    + " 본다")
                                                                        .optional(),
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
                                                                levelRankingPageResponseFields())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/friends : period 가 MONTHLY 면 이번 달, 모르는 값이면 이번 주 (LUT-833)")
    void getFriendsLevelRankingPeriodTest() throws Exception {
        when(rankingService.getFriendsLevelRanking(
                        anyString(), anyBoolean(), any(Pageable.class), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/rankings/friends")
                                .with(user(MOCK_USER_ID))
                                .param("period", "monthly"))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/rankings/friends")
                                .with(user(MOCK_USER_ID))
                                .param("period", "YEARLY"))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/rankings/friends")
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isOk());

        org.mockito.Mockito.verify(rankingService)
                .getFriendsLevelRanking(anyString(), eq(true), any(Pageable.class), any(), any());
        org.mockito.Mockito.verify(rankingService, org.mockito.Mockito.times(2))
                .getFriendsLevelRanking(anyString(), eq(false), any(Pageable.class), any(), any());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/my/level/weekly : 주간 내 랭킹 조회 (LUT-316)")
    void getMyWeeklyLevelRankingTest() throws Exception {
        // given
        LevelRankingResponse response = createMockMyPeriodRanking(15L, 800L);

        when(rankingService.getMyWeeklyLevelRanking(anyString(), any(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/rankings/my/level/weekly")
                                        .with(user(MOCK_USER_ID))
                                        .header("X-Timezone", "Asia/Seoul")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-13. 주간 내 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "이번주(X-Timezone 기준 월요일 시작) 획득 경험치"
                                                                    + " 기준 내 랭킹. 주간 목록과 동일 기준의"
                                                                    + " 공동순위이며, 이번주 기록이 없으면"
                                                                    + " 최하위(전체+1)로 내려간다. JWT 토큰 인증"
                                                                    + " 필요 (LUT-316)")
                                                        .responseFields(
                                                                myPeriodRankingResponseFields(
                                                                        "이번주"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/rankings/my/level/monthly : 월간 내 랭킹 조회 (LUT-316)")
    void getMyMonthlyLevelRankingTest() throws Exception {
        // given
        LevelRankingResponse response = createMockMyPeriodRanking(7L, 3200L);

        when(rankingService.getMyMonthlyLevelRanking(anyString(), any(), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/rankings/my/level/monthly")
                                        .with(user(MOCK_USER_ID))
                                        .header("X-Timezone", "Asia/Seoul")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "랭킹-14. 월간 내 랭킹 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Ranking")
                                                        .description(
                                                                "이번달(X-Timezone 기준 1일 시작) 획득 경험치 기준"
                                                                    + " 내 랭킹. 월간 목록과 동일 기준의 공동순위이며,"
                                                                    + " 이번달 기록이 없으면 최하위(전체+1)로"
                                                                    + " 내려간다. JWT 토큰 인증 필요"
                                                                    + " (LUT-316)")
                                                        .responseFields(
                                                                myPeriodRankingResponseFields(
                                                                        "이번달"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    private LevelRankingResponse createMockMyPeriodRanking(long rank, long periodExp) {
        return LevelRankingResponse.builder()
                .rank(rank)
                .userId(MOCK_USER_ID)
                .nickname("테스트유저")
                .currentLevel(30)
                .currentExp(500)
                .totalExp(30500)
                .periodExp(periodExp)
                .totalUsers(100L)
                .percentile(15.0)
                .build();
    }

    private FieldDescriptor[] myPeriodRankingResponseFields(String periodLabel) {
        return new FieldDescriptor[] {
            fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"),
            fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"),
            fieldWithPath("value")
                    .type(JsonFieldType.OBJECT)
                    .description("내 " + periodLabel + " 랭킹 정보"),
            fieldWithPath("value.rank").type(JsonFieldType.NUMBER).description("순위 (기록 없으면 전체+1)"),
            fieldWithPath("value.user_id").type(JsonFieldType.STRING).description("사용자 ID"),
            fieldWithPath("value.nickname")
                    .type(JsonFieldType.STRING)
                    .description("닉네임")
                    .optional(),
            fieldWithPath("value.profile_image_url")
                    .type(JsonFieldType.STRING)
                    .description("프로필 이미지 URL")
                    .optional(),
            fieldWithPath("value.country_code")
                    .type(JsonFieldType.STRING)
                    .description(
                            "닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO 3166-1 alpha-2 국가 코드, 아니면 null (LUT-904)")
                    .optional(),
            fieldWithPath("value.equipped_title")
                    .type(JsonFieldType.STRING)
                    .description("장착 칭호")
                    .optional(),
            fieldWithPath("value.equipped_title_rarity")
                    .type(JsonFieldType.STRING)
                    .description("칭호 등급")
                    .optional(),
            fieldWithPath("value.equipped_title_color_code")
                    .type(JsonFieldType.STRING)
                    .description("칭호 색상 코드")
                    .optional(),
            fieldWithPath("value.left_title")
                    .type(JsonFieldType.STRING)
                    .description("좌측 칭호")
                    .optional(),
            fieldWithPath("value.left_title_rarity")
                    .type(JsonFieldType.STRING)
                    .description("좌측 칭호 등급")
                    .optional(),
            fieldWithPath("value.right_title")
                    .type(JsonFieldType.STRING)
                    .description("우측 칭호")
                    .optional(),
            fieldWithPath("value.right_title_rarity")
                    .type(JsonFieldType.STRING)
                    .description("우측 칭호 등급")
                    .optional(),
            fieldWithPath("value.is_subscriber")
                    .type(JsonFieldType.BOOLEAN)
                    .description("구독자 여부 — 구독 권한(활성·체험·유예 기간)이 있으면 true (썸네일 테두리용, LUT-1037)"),
            fieldWithPath("value.equipped_item_rarities")
                    .type(JsonFieldType.ARRAY)
                    .description("장착 아이템 타입·희귀도 (썸네일 등급 표식용, LUT-424)")
                    .optional(),
            fieldWithPath("value.equipped_item_rarities[].item_type")
                    .type(JsonFieldType.STRING)
                    .description("아이템 타입 (BASIC/FULL/HEAD/EFFECT/ETC)")
                    .optional(),
            fieldWithPath("value.equipped_item_rarities[].rarity")
                    .type(JsonFieldType.STRING)
                    .description("아이템 희귀도 (COMMON~MYTHIC)")
                    .optional(),
            fieldWithPath("value.current_level").type(JsonFieldType.NUMBER).description("현재 레벨"),
            fieldWithPath("value.current_exp").type(JsonFieldType.NUMBER).description("현재 경험치"),
            fieldWithPath("value.total_exp").type(JsonFieldType.NUMBER).description("누적 총 경험치"),
            fieldWithPath("value.period_exp")
                    .type(JsonFieldType.NUMBER)
                    .description(periodLabel + " 획득 경험치 (기록 없으면 0)"),
            fieldWithPath("value.total_users")
                    .type(JsonFieldType.NUMBER)
                    .description("전체 사용자 수 (" + periodLabel + " 경험치 기록이 있는 활성 유저 수)"),
            fieldWithPath("value.percentile")
                    .type(JsonFieldType.NUMBER)
                    .description("상위 몇 % (예: 5.0 = 상위 5%)"),
            fieldWithPath("value.in_progress_mission")
                    .description("현재 실시간 진행중인 미션 (목록 API 전용 — 내 랭킹 단건에서는 항상 null)")
                    .optional()
        };
    }
}
