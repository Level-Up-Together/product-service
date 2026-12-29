package io.pinkspider.leveluptogethermvp.feedservice.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.headerWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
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
import com.epages.restdocs.apispec.SimpleType;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.ActivityFeedResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentRequest;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentUpdateRequest;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.GivenLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedCommandService;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedQueryService;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedSearchType;
import io.pinkspider.leveluptogethermvp.feedservice.domain.exception.FeedAccessDeniedException;
import io.pinkspider.leveluptogethermvp.feedservice.domain.exception.FeedNotFoundException;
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
        controllers = ActivityFeedController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ActivityFeedControllerTest {

    @Autowired protected MockMvc mockMvc;

    private final LmObjectMapper objectMapper = new LmObjectMapper();

    @MockitoBean private FeedQueryService feedQueryService;

    @MockitoBean private FeedCommandService feedCommandService;

    private static final String MOCK_USER_ID = "test-user-123";

    @Test
    @DisplayName("GET /api/v1/feeds/public : 전체 공개 피드 조회")
    void getPublicFeedsTest() throws Exception {
        // given
        ActivityFeedResponse feedResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/activityFeedResponse.json", ActivityFeedResponse.class);
        Page<ActivityFeedResponse> responses =
                new PageImpl<>(List.of(feedResponse), PageRequest.of(0, 20), 1);

        when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/feeds/public")
                                        .with(user(MOCK_USER_ID))
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-01. 전체 공개 피드 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description(
                                                                "전체 공개 피드 조회 (비로그인 허용). categoryIds"
                                                                    + " 로 복수 카테고리(OR) 필터 (LUT-548)")
                                                        .requestHeaders(
                                                                headerWithName(
                                                                                HttpHeaders
                                                                                        .ACCEPT_LANGUAGE)
                                                                        .description(
                                                                                "화면 언어"
                                                                                    + " (ko·en·ja·ar,"
                                                                                    + " 없거나 모르는 언어면"
                                                                                    + " en) —"
                                                                                    + " 칭호·카테고리명,"
                                                                                    + " X-Content-Language"
                                                                                    + " 가 없으면 피드 번역"
                                                                                    + " 언어")
                                                                        .optional(),
                                                                headerWithName("X-Content-Language")
                                                                        .description(
                                                                                "LUT-895: 4개 밖"
                                                                                    + " 기기·브라우저 언어"
                                                                                    + " (BCP-47, 예"
                                                                                    + " es·es-MX·zh-TW)"
                                                                                    + " — 있으면 사용자"
                                                                                    + " 글(피드)을 이"
                                                                                    + " 언어로 번역한다"
                                                                                    + " (es-MX →"
                                                                                    + " es, zh-Hant"
                                                                                    + " → zh-TW)."
                                                                                    + " 형식이 틀렸거나"
                                                                                    + " Google 이"
                                                                                    + " 지원하지 않는 언어면"
                                                                                    + " 무시. 화면 문구는"
                                                                                    + " Accept-Language")
                                                                        .optional())
                                                        .queryParameters(
                                                                parameterWithName("categoryIds")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "카테고리 ID 목록(쉼표 구분"
                                                                                    + " 또는 반복). 비어"
                                                                                    + " 있으면 전체"
                                                                                    + " (LUT-548)")
                                                                        .optional(),
                                                                parameterWithName("categoryId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description(
                                                                                "단일 카테고리 ID (구버전"
                                                                                    + " 호환, categoryIds"
                                                                                    + " 가 있으면 무시)")
                                                                        .optional(),
                                                                parameterWithName("searchType")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "필터 (ALL, FRIENDS,"
                                                                                        + " GUILD,"
                                                                                        + " MINE)")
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
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징된 피드 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("피드 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.content[].user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title_rarity")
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
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "작성자 구독자 여부 (구독자"
                                                                                    + " 뱃지용,"
                                                                                    + " LUT-455)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입"),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type_display_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입 표시명"),
                                                                fieldWithPath(
                                                                                "value.content[].category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 타입")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참조 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 범위"),
                                                                fieldWithPath(
                                                                                "value.content[].guild_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].icon_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이콘 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("좋아요 수"),
                                                                fieldWithPath(
                                                                                "value.content[].comment_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 수"),
                                                                fieldWithPath(
                                                                                "value.content[].liked_by_me")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 좋아요 했는지"),
                                                                fieldWithPath(
                                                                                "value.content[].is_my_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 작성한 피드인지"),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성 일시"),
                                                                fieldWithPath(
                                                                                "value.content[].execution_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 실행 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 시간(분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 카테고리 표시명 —"
                                                                                    + " Accept-Language"
                                                                                    + " 번역, 비미션 피드는"
                                                                                    + " null"
                                                                                    + " (LUT-560)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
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
    @DisplayName("GET /api/v1/feeds/public?categoryIds=1,2 : 복수 카테고리(OR) 필터 — 쉼표 구분 (LUT-548)")
    void getPublicFeedsByCategoryIdsCsvTest() throws Exception {
        Page<ActivityFeedResponse> responses = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(feedQueryService.getPublicFeedsByCategories(
                        eq(List.of(1L, 2L)), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/public")
                                .with(user(MOCK_USER_ID))
                                .param("categoryIds", "1,2")
                                .param("page", "0")
                                .param("size", "20"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(feedQueryService)
                .getPublicFeedsByCategories(eq(List.of(1L, 2L)), anyString(), eq(0), eq(20), any());
    }

    @Test
    @DisplayName(
            "GET /api/v1/feeds/public?categoryIds=1&categoryIds=2 : 반복 파라미터도 동일하게 동작 (LUT-548)")
    void getPublicFeedsByCategoryIdsRepeatedTest() throws Exception {
        Page<ActivityFeedResponse> responses = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(feedQueryService.getPublicFeedsByCategories(
                        eq(List.of(1L, 2L)), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/public")
                                .with(user(MOCK_USER_ID))
                                .param("categoryIds", "1")
                                .param("categoryIds", "2"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(feedQueryService)
                .getPublicFeedsByCategories(
                        eq(List.of(1L, 2L)), anyString(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("GET /api/v1/feeds/public?categoryId=1 : 구버전 단일 파라미터는 1개짜리 목록으로 위임 (LUT-548)")
    void getPublicFeedsLegacyCategoryIdTest() throws Exception {
        Page<ActivityFeedResponse> responses = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(feedQueryService.getPublicFeedsByCategories(
                        eq(List.of(1L)), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/public")
                                .with(user(MOCK_USER_ID))
                                .param("categoryId", "1"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(feedQueryService)
                .getPublicFeedsByCategories(
                        eq(List.of(1L)), anyString(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName(
            "GET /api/v1/feeds/public?categoryIds=1&searchType=FRIENDS : 필터 탭이 ALL 이 아니면 카테고리를"
                    + " 무시한다")
    void getPublicFeedsCategoryIgnoredWhenFiltered() throws Exception {
        Page<ActivityFeedResponse> responses = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(feedQueryService.getFilteredFeeds(
                        eq(FeedSearchType.FRIENDS), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/public")
                                .with(user(MOCK_USER_ID))
                                .param("categoryIds", "1")
                                .param("searchType", "FRIENDS"))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(feedQueryService, never())
                .getPublicFeedsByCategories(any(), anyString(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("GET /api/v1/feeds/timeline : 타임라인 피드 조회")
    void getTimelineFeedsTest() throws Exception {
        // given
        ActivityFeedResponse feedResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/activityFeedResponse.json", ActivityFeedResponse.class);
        Page<ActivityFeedResponse> responses =
                new PageImpl<>(List.of(feedResponse), PageRequest.of(0, 20), 1);

        when(feedQueryService.getTimelineFeeds(anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/feeds/timeline")
                                        .with(user(MOCK_USER_ID))
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-02. 타임라인 피드 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description(
                                                                "내 피드 + 친구 피드 타임라인 조회 (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 번호")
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
                                                                        .description("페이징된 피드 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("피드 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.content[].user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title_rarity")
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
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "작성자 구독자 여부 (구독자"
                                                                                    + " 뱃지용,"
                                                                                    + " LUT-455)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입"),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type_display_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입 표시명"),
                                                                fieldWithPath(
                                                                                "value.content[].category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 타입")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참조 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 범위"),
                                                                fieldWithPath(
                                                                                "value.content[].guild_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].icon_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이콘 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("좋아요 수"),
                                                                fieldWithPath(
                                                                                "value.content[].comment_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 수"),
                                                                fieldWithPath(
                                                                                "value.content[].liked_by_me")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 좋아요 했는지"),
                                                                fieldWithPath(
                                                                                "value.content[].is_my_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 작성한 피드인지"),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성 일시"),
                                                                fieldWithPath(
                                                                                "value.content[].execution_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 실행 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 시간(분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 카테고리 표시명 —"
                                                                                    + " Accept-Language"
                                                                                    + " 번역, 비미션 피드는"
                                                                                    + " null"
                                                                                    + " (LUT-560)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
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

    // LUT-954: 없는 피드는 404, 볼 수 없는 피드는 403 — 본문 code·message 는 예전과 같다(예전엔 둘 다 500)
    @Test
    @DisplayName("GET /api/v1/feeds/{feedId} : 없는 피드 → 404 + 000600")
    void getFeed_notFound_404() throws Exception {
        when(feedQueryService.getFeed(anyLong(), any(), any()))
                .thenThrow(new FeedNotFoundException());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/{feedId}", 999L)
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isNotFound())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("000600"));
    }

    @Test
    @DisplayName("GET /api/v1/feeds/{feedId} : 볼 수 없는 피드 → 403 + 000720")
    void getFeed_accessDenied_403() throws Exception {
        when(feedQueryService.getFeed(anyLong(), any(), any()))
                .thenThrow(new FeedAccessDeniedException());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/{feedId}", 7L)
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isForbidden())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("000720"));
    }

    @Test
    @DisplayName("GET /api/v1/feeds/{feedId}/comments : 볼 수 없는 피드의 댓글 → 403")
    void getComments_accessDenied_403() throws Exception {
        when(feedQueryService.getComments(anyLong(), any(), anyInt(), anyInt(), any()))
                .thenThrow(new FeedAccessDeniedException());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/{feedId}/comments", 7L)
                                .with(user(MOCK_USER_ID)))
                .andExpect(MockMvcResultMatchers.status().isForbidden())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("000720"));
    }

    @Test
    @DisplayName("GET /api/v1/feeds/{feedId} : 피드 상세 조회")
    void getFeedTest() throws Exception {
        // given
        Long feedId = 1L;
        ActivityFeedResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/activityFeedResponse.json", ActivityFeedResponse.class);

        when(feedQueryService.getFeed(anyLong(), anyString(), any())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/feeds/{feedId}", feedId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-03. 피드 상세 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description("피드 상세 조회 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("feedId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("피드 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("피드 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath("value.user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath("value.country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath("value.user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath("value.user_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_right_title_rarity")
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
                                                                fieldWithPath("value.is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "작성자 구독자 여부 (구독자"
                                                                                    + " 뱃지용,"
                                                                                    + " LUT-455)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath("value.activity_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입"),
                                                                fieldWithPath(
                                                                                "value.activity_type_display_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입 표시명"),
                                                                fieldWithPath("value.category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 제목"),
                                                                fieldWithPath("value.description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reference_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 타입")
                                                                        .optional(),
                                                                fieldWithPath("value.reference_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참조 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.reference_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 이름")
                                                                        .optional(),
                                                                fieldWithPath("value.visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 범위"),
                                                                fieldWithPath("value.guild_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath("value.guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드명")
                                                                        .optional(),
                                                                fieldWithPath("value.image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath("value.icon_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이콘 URL")
                                                                        .optional(),
                                                                fieldWithPath("value.like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("좋아요 수"),
                                                                fieldWithPath("value.comment_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 수"),
                                                                fieldWithPath("value.liked_by_me")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 좋아요 했는지"),
                                                                fieldWithPath("value.is_my_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 작성한 피드인지"),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성 일시"),
                                                                fieldWithPath("value.execution_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 실행 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 시간(분)")
                                                                        .optional(),
                                                                fieldWithPath("value.exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath("value.category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 카테고리 표시명 —"
                                                                                    + " Accept-Language"
                                                                                    + " 번역, 비미션 피드는"
                                                                                    + " null"
                                                                                    + " (LUT-560)")
                                                                        .optional(),
                                                                fieldWithPath("value.translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/feeds/{feedId}/like : 좋아요 토글")
    void toggleLikeTest() throws Exception {
        // given
        Long feedId = 1L;
        FeedLikeResponse mockResponse =
                new FeedLikeResponse(true, 5, new GivenLikeResponse(true, 47, 50, 3, false));

        when(feedCommandService.toggleLike(anyLong(), anyString())).thenReturn(mockResponse);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/feeds/{feedId}/like", feedId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-04. 좋아요 토글",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description(
                                                                "피드 좋아요 토글 (좋아요/좋아요 취소) (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("feedId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("피드 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("좋아요 결과"),
                                                                fieldWithPath("value.is_liked")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "좋아요 상태 (true: 좋아요,"
                                                                                    + " false: 좋아요"
                                                                                    + " 취소)"),
                                                                fieldWithPath("value.like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 좋아요 수"),
                                                                fieldWithPath("value.given_like")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "LUT-890 좋아요 주기 업적"
                                                                                    + " 진행도."
                                                                                    + " 게이미피케이션 처리가"
                                                                                    + " 실패하면 null"
                                                                                    + " (좋아요는 성공)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.given_like.counted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "이번 요청으로 +1 됐을 때만"
                                                                                    + " true"
                                                                                    + " (재클릭·취소·내"
                                                                                    + " 것은 false)"),
                                                                fieldWithPath(
                                                                                "value.given_like.total")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "지금 누적 수 (좋아요를 누른"
                                                                                    + " 서로 다른 게시물 수"
                                                                                    + " + 댓글 수)"),
                                                                fieldWithPath(
                                                                                "value.given_like.next_required")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "활성 좋아요 주기 업적의 달성"
                                                                                    + " 기준 중 total"
                                                                                    + " 보다 큰 가장 작은"
                                                                                    + " 값. 전부 달성했거나"
                                                                                    + " 업적이 없으면"
                                                                                    + " null")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.given_like.remaining")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "next_required −"
                                                                                    + " total."
                                                                                    + " next_required"
                                                                                    + " 가 null 이면"
                                                                                    + " null")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.given_like.achieved")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "이번 요청으로 +1 된 결과"
                                                                                    + " total 이 업적"
                                                                                    + " 달성 기준과"
                                                                                    + " 같아졌는가 (한 단계"
                                                                                    + " 달성)."
                                                                                    + " counted 가"
                                                                                    + " false 면 항상"
                                                                                    + " false"))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_liked").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.like_count").value(5))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like.counted").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like.total").value(47))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.next_required")
                                .value(50))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like.remaining").value(3))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.achieved").value(false));
    }

    @Test
    @DisplayName("LUT-890: 좋아요 주기 반영이 실패한 응답 — given_like 필드는 있고 값이 null, 기존 필드는 그대로")
    void toggleLike_givenLikeNull() throws Exception {
        when(feedCommandService.toggleLike(anyLong(), anyString()))
                .thenReturn(new FeedLikeResponse(true, 5));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/feeds/{feedId}/like", 1L)
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_liked").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.like_count").value(5))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like").hasJsonPath())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like").isEmpty());
    }

    @Test
    @DisplayName("LUT-890: 모든 단계를 달성했거나 업적이 없으면 next_required·remaining 이 null")
    void toggleLike_noNextStep() throws Exception {
        when(feedCommandService.toggleLike(anyLong(), anyString()))
                .thenReturn(
                        new FeedLikeResponse(
                                false, 4, new GivenLikeResponse(false, 120, null, null, false)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/feeds/{feedId}/like", 1L)
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.counted").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like.total").value(120))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.next_required")
                                .hasJsonPath())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.next_required")
                                .isEmpty())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.remaining").isEmpty());
    }

    @Test
    @DisplayName("GET /api/v1/feeds/{feedId}/comments : 댓글 목록 조회")
    void getCommentsTest() throws Exception {
        // given
        Long feedId = 1L;
        FeedCommentResponse commentResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/feedCommentResponse.json", FeedCommentResponse.class);
        Page<FeedCommentResponse> responses =
                new PageImpl<>(List.of(commentResponse), PageRequest.of(0, 20), 1);

        when(feedQueryService.getComments(anyLong(), any(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/feeds/{feedId}/comments", feedId)
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-05. 댓글 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description("피드 댓글 목록 조회 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("feedId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("피드 ID"))
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("페이지 번호")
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
                                                                                "value.content[].feed_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.content[].user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("작성자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 좌측 칭호"
                                                                                    + " (LUT-422,"
                                                                                    + " 미장착 시"
                                                                                    + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 좌측 칭호 희귀도"
                                                                                    + " (LUT-422)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 우측 칭호"
                                                                                    + " (LUT-422,"
                                                                                    + " 미장착 시"
                                                                                    + " null)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 우측 칭호 희귀도"
                                                                                    + " (LUT-422)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "작성자 장착 아이템 타입·희귀도"
                                                                                    + " (썸네일 등급"
                                                                                    + " 표식용,"
                                                                                    + " LUT-424)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "댓글 작성자 구독자 여부 — 구독"
                                                                                    + " 권한(활성·체험·유예"
                                                                                    + " 기간)이 있으면"
                                                                                    + " true, 삭제된"
                                                                                    + " 댓글은 false"
                                                                                    + " (썸네일 테두리용,"
                                                                                    + " LUT-1037)"),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("댓글 내용"),
                                                                fieldWithPath(
                                                                                "value.content[].parent_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "상위 댓글 ID (대댓글)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_deleted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("삭제 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].is_edited")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("수정 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].is_editable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("수정 가능 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].is_liked")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "내가 좋아요 누른 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 좋아요 수")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].replies")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("대댓글 목록")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성 일시"),
                                                                fieldWithPath(
                                                                                "value.content[].updated_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정 일시")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_my_comment")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내 댓글 여부"),
                                                                fieldWithPath(
                                                                                "value.content[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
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
    @DisplayName("POST /api/v1/feeds/{feedId}/comments : 댓글 작성")
    void addCommentTest() throws Exception {
        // given
        Long feedId = 1L;
        FeedCommentResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/feedCommentResponse.json", FeedCommentResponse.class);

        when(feedCommandService.addComment(
                        anyLong(), anyString(), any(FeedCommentRequest.class), any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/feeds/{feedId}/comments", feedId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"content\":\"축하합니다!\"}"))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-06. 댓글 작성",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description("피드에 댓글 작성 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("feedId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("피드 ID"))
                                                        .requestFields(
                                                                fieldWithPath("content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("댓글 내용"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("댓글 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 ID"),
                                                                fieldWithPath("value.feed_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath("value.user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 ID"),
                                                                fieldWithPath("value.user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath("value.country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath("value.user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("작성자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 좌측 칭호"
                                                                                    + " (LUT-428:"
                                                                                    + " 작성 응답에도 목록"
                                                                                    + " 조회와 동일하게"
                                                                                    + " 제공)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 좌측 칭호 희귀도"
                                                                                    + " (LUT-422)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 우측 칭호"
                                                                                    + " (LUT-428:"
                                                                                    + " 작성 응답에도 목록"
                                                                                    + " 조회와 동일하게"
                                                                                    + " 제공)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.user_right_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 우측 칭호 희귀도"
                                                                                    + " (LUT-422)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description(
                                                                                "작성자 장착 아이템 타입·희귀도"
                                                                                    + " (LUT-428:"
                                                                                    + " 작성 응답에도"
                                                                                    + " 제공)")
                                                                        .optional(),
                                                                fieldWithPath("value.is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "댓글 작성자 구독자 여부 — 구독"
                                                                                    + " 권한(활성·체험·유예"
                                                                                    + " 기간)이 있으면"
                                                                                    + " true (썸네일"
                                                                                    + " 테두리용,"
                                                                                    + " LUT-1037)"),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath("value.content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("댓글 내용"),
                                                                fieldWithPath("value.parent_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "상위 댓글 ID (대댓글)")
                                                                        .optional(),
                                                                fieldWithPath("value.is_deleted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("삭제 여부"),
                                                                fieldWithPath("value.is_edited")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("수정 여부"),
                                                                fieldWithPath("value.is_editable")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("수정 가능 여부"),
                                                                fieldWithPath("value.is_liked")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "내가 좋아요 누른 여부"),
                                                                fieldWithPath("value.like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 좋아요 수")
                                                                        .optional(),
                                                                fieldWithPath("value.replies")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("대댓글 목록")
                                                                        .optional(),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("작성 일시"),
                                                                fieldWithPath("value.updated_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정 일시")
                                                                        .optional(),
                                                                fieldWithPath("value.is_my_comment")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내 댓글 여부"),
                                                                fieldWithPath("value.translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
                                                                        .optional())
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("DELETE /api/v1/feeds/{feedId}/comments/{commentId} : 댓글 삭제")
    void deleteCommentTest() throws Exception {
        // given
        Long feedId = 1L;
        Long commentId = 1L;

        doNothing().when(feedCommandService).deleteComment(anyLong(), anyLong(), anyString());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.delete(
                                                "/api/v1/feeds/{feedId}/comments/{commentId}",
                                                feedId,
                                                commentId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-07. 댓글 삭제",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description("피드 댓글 삭제 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("feedId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("피드 ID"),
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

    @Test
    @DisplayName("PUT /api/v1/feeds/{feedId}/comments/{commentId} : 댓글 수정")
    void updateCommentTest() throws Exception {
        // given
        Long feedId = 1L;
        Long commentId = 1L;
        FeedCommentResponse response =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/feedCommentResponse.json", FeedCommentResponse.class);
        response.setEdited(true);
        response.setContent("수정된 댓글");

        when(feedCommandService.updateComment(
                        anyLong(),
                        anyLong(),
                        anyString(),
                        any(FeedCommentUpdateRequest.class),
                        any()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.put(
                                        "/api/v1/feeds/{feedId}/comments/{commentId}",
                                        feedId,
                                        commentId)
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"수정된 댓글\"}"));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/feeds/{feedId}/comments/{commentId}/like : 댓글 좋아요 토글")
    void toggleCommentLikeTest() throws Exception {
        // given
        Long feedId = 1L;
        Long commentId = 1L;
        // LUT-890: 이번 좋아요로 10개째 — 한 단계를 달성한 요청(achieved)
        FeedCommentLikeResponse response =
                new FeedCommentLikeResponse(true, 1, new GivenLikeResponse(true, 10, 50, 40, true));

        when(feedCommandService.toggleCommentLike(anyLong(), anyLong(), anyString()))
                .thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/feeds/{feedId}/comments/{commentId}/like",
                                                feedId,
                                                commentId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-12. 댓글 좋아요 토글",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description(
                                                                "댓글 좋아요 토글 (좋아요/좋아요 취소) (JWT 토큰"
                                                                        + " 인증 필요). 내 댓글에도 누를 수"
                                                                        + " 있지만 좋아요 주기 업적에는 세지"
                                                                        + " 않는다")
                                                        .pathParameters(
                                                                parameterWithName("feedId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("피드 ID"),
                                                                parameterWithName("commentId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("댓글 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("좋아요 결과"),
                                                                fieldWithPath("value.is_liked")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "좋아요 상태 (true: 좋아요,"
                                                                                    + " false: 좋아요"
                                                                                    + " 취소)."
                                                                                    + " LUT-897 추가"
                                                                                    + " — 피드 좋아요"
                                                                                    + " 응답과 같은 이름"),
                                                                fieldWithPath("value.liked")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "구 필드 — is_liked 와"
                                                                                    + " 같은 값 (구"
                                                                                    + " 클라이언트 호환으로"
                                                                                    + " 유지)"),
                                                                fieldWithPath("value.like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "댓글의 현재 좋아요 수"),
                                                                fieldWithPath("value.given_like")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description(
                                                                                "LUT-890 좋아요 주기 업적"
                                                                                    + " 진행도."
                                                                                    + " 게이미피케이션 처리가"
                                                                                    + " 실패하면 null"
                                                                                    + " (좋아요는 성공)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.given_like.counted")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "이번 요청으로 +1 됐을 때만"
                                                                                    + " true"
                                                                                    + " (재클릭·취소·내"
                                                                                    + " 것은 false)"),
                                                                fieldWithPath(
                                                                                "value.given_like.total")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "지금 누적 수 (좋아요를 누른"
                                                                                    + " 서로 다른 게시물 수"
                                                                                    + " + 댓글 수)"),
                                                                fieldWithPath(
                                                                                "value.given_like.next_required")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "활성 좋아요 주기 업적의 달성"
                                                                                    + " 기준 중 total"
                                                                                    + " 보다 큰 가장 작은"
                                                                                    + " 값. 전부 달성했거나"
                                                                                    + " 업적이 없으면"
                                                                                    + " null")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.given_like.remaining")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description(
                                                                                "next_required −"
                                                                                    + " total."
                                                                                    + " next_required"
                                                                                    + " 가 null 이면"
                                                                                    + " null")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.given_like.achieved")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "이번 요청으로 +1 된 결과"
                                                                                    + " total 이 업적"
                                                                                    + " 달성 기준과"
                                                                                    + " 같아졌는가 (한 단계"
                                                                                    + " 달성)."
                                                                                    + " counted 가"
                                                                                    + " false 면 항상"
                                                                                    + " false"))
                                                        .build())));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                // LUT-897: 웹이 읽는 is_liked 와 구 필드 liked 가 둘 다 같은 값으로 나간다
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_liked").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.liked").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.like_count").value(1))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like.counted").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like.total").value(10))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.next_required")
                                .value(50))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like.remaining").value(40))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.given_like.achieved").value(true));
    }

    @Test
    @DisplayName("LUT-890: 댓글 좋아요 — 좋아요 주기 반영이 실패한 응답은 given_like 가 null")
    void toggleCommentLike_givenLikeNull() throws Exception {
        when(feedCommandService.toggleCommentLike(anyLong(), anyLong(), anyString()))
                .thenReturn(new FeedCommentLikeResponse(true, 1));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/feeds/{feedId}/comments/{commentId}/like", 1L, 1L)
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_liked").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.liked").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.like_count").value(1))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like").hasJsonPath())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.given_like").isEmpty());
    }

    @Test
    @DisplayName("LUT-897: 댓글 좋아요 취소 응답 — is_liked · liked 가 둘 다 false")
    void toggleCommentLike_unliked() throws Exception {
        when(feedCommandService.toggleCommentLike(anyLong(), anyLong(), anyString()))
                .thenReturn(new FeedCommentLikeResponse(false, 0));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/feeds/{feedId}/comments/{commentId}/like", 1L, 1L)
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_liked").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.liked").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.like_count").value(0));
    }

    @Test
    @DisplayName("DELETE /api/v1/feeds/{feedId} : 피드 삭제")
    void deleteFeedTest() throws Exception {
        // given
        Long feedId = 1L;

        doNothing().when(feedCommandService).deleteFeed(anyLong(), anyString());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.delete(
                                                "/api/v1/feeds/{feedId}", feedId)
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-08. 피드 삭제",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description("자신의 피드 삭제 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("feedId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("피드 ID"))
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
    @DisplayName("GET /api/v1/feeds/guild/{guildId} : 길드 활동 피드 조회")
    void getGuildFeedsTest() throws Exception {
        // given
        Long guildId = 1L;
        ActivityFeedResponse feedResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/activityFeedResponse.json", ActivityFeedResponse.class);
        Page<ActivityFeedResponse> responses =
                new PageImpl<>(List.of(feedResponse), PageRequest.of(0, 20), 1);

        when(feedQueryService.getGuildFeeds(anyLong(), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/feeds/guild/{guildId}", guildId)
                                        .with(user(MOCK_USER_ID))
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-09. 길드 활동 피드 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description(
                                                                "길드 활동 피드 조회 - 길드원들의 미션 완료, 출석, 레벨업"
                                                                        + " 등 활동 피드 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("guildId")
                                                                        .type(SimpleType.NUMBER)
                                                                        .description("길드 ID"))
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
                                                                        .description("페이징된 피드 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("피드 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.content[].user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title_rarity")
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
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "작성자 구독자 여부 (구독자"
                                                                                    + " 뱃지용,"
                                                                                    + " LUT-455)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "활동 타입"
                                                                                    + " (MISSION_COMPLETED,"
                                                                                    + " LEVEL_UP,"
                                                                                    + " ATTENDANCE_STREAK"
                                                                                    + " 등)"),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type_display_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입 표시명"),
                                                                fieldWithPath(
                                                                                "value.content[].category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 타입")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참조 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 범위"),
                                                                fieldWithPath(
                                                                                "value.content[].guild_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].icon_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이콘 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("좋아요 수"),
                                                                fieldWithPath(
                                                                                "value.content[].comment_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 수"),
                                                                fieldWithPath(
                                                                                "value.content[].liked_by_me")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 좋아요 했는지"),
                                                                fieldWithPath(
                                                                                "value.content[].is_my_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 작성한 피드인지"),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성 일시"),
                                                                fieldWithPath(
                                                                                "value.content[].execution_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 실행 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 시간(분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 카테고리 표시명 —"
                                                                                    + " Accept-Language"
                                                                                    + " 번역, 비미션 피드는"
                                                                                    + " null"
                                                                                    + " (LUT-560)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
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
    @DisplayName("GET /api/v1/feeds/search : 피드 검색 (전체 카테고리)")
    void searchFeedsTest() throws Exception {
        // given
        ActivityFeedResponse feedResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/activityFeedResponse.json", ActivityFeedResponse.class);
        Page<ActivityFeedResponse> responses =
                new PageImpl<>(List.of(feedResponse), PageRequest.of(0, 20), 1);

        when(feedQueryService.searchFeeds(anyString(), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/feeds/search")
                                        .with(user(MOCK_USER_ID))
                                        .param("keyword", "운동")
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-10. 피드 검색",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description(
                                                                "피드 검색 (미션명/제목 기준) - 검색어 2글자 이상 필요")
                                                        .queryParameters(
                                                                parameterWithName("keyword")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "검색어 (2글자 이상)"),
                                                                parameterWithName("category")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "카테고리 (없으면 전체 검색)")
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
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이징된 피드 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("피드 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.content[].user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title_rarity")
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
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "작성자 구독자 여부 (구독자"
                                                                                    + " 뱃지용,"
                                                                                    + " LUT-455)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입"),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type_display_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입 표시명"),
                                                                fieldWithPath(
                                                                                "value.content[].category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 타입")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참조 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 범위"),
                                                                fieldWithPath(
                                                                                "value.content[].guild_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].icon_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이콘 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("좋아요 수"),
                                                                fieldWithPath(
                                                                                "value.content[].comment_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 수"),
                                                                fieldWithPath(
                                                                                "value.content[].liked_by_me")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 좋아요 했는지"),
                                                                fieldWithPath(
                                                                                "value.content[].is_my_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 작성한 피드인지"),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성 일시"),
                                                                fieldWithPath(
                                                                                "value.content[].execution_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 실행 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 시간(분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 카테고리 표시명 —"
                                                                                    + " Accept-Language"
                                                                                    + " 번역, 비미션 피드는"
                                                                                    + " null"
                                                                                    + " (LUT-560)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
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
    @DisplayName("GET /api/v1/feeds/user/{targetUserId} : 특정 사용자 피드 조회")
    void getUserFeedsTest() throws Exception {
        // given
        String targetUserId = "target-user-456";
        ActivityFeedResponse feedResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/activityFeedResponse.json", ActivityFeedResponse.class);
        Page<ActivityFeedResponse> responses =
                new PageImpl<>(List.of(feedResponse), PageRequest.of(0, 20), 1);

        when(feedQueryService.getUserFeeds(anyString(), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/feeds/user/{targetUserId}", targetUserId)
                                        .with(user(MOCK_USER_ID))
                                        .param("page", "0")
                                        .param("size", "20")
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "피드-11. 특정 사용자 피드 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Activity Feed")
                                                        .description(
                                                                "특정 사용자의 공개 피드 목록 조회 (JWT 토큰 인증"
                                                                        + " 필요)")
                                                        .pathParameters(
                                                                parameterWithName("targetUserId")
                                                                        .type(SimpleType.STRING)
                                                                        .description(
                                                                                "조회할 대상 사용자 ID"))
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
                                                                        .description("페이징된 피드 목록"),
                                                                fieldWithPath("value.content[]")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("피드 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("피드 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].user_nickname")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 닉네임"),
                                                                fieldWithPath(
                                                                                "value.content[].user_profile_image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 프로필 이미지")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].country_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "작성자 닉네임 옆 국기 — 국기"
                                                                                    + " 표시를 켠 작성자만"
                                                                                    + " ISO 3166-1"
                                                                                    + " alpha-2 국가"
                                                                                    + " 코드, 아니면"
                                                                                    + " null (작성자"
                                                                                    + " 스냅샷,"
                                                                                    + " LUT-904)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_level")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("사용자 레벨")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("사용자 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "칭호 등급 (COMMON,"
                                                                                    + " UNCOMMON,"
                                                                                    + " RARE, EPIC,"
                                                                                    + " LEGENDARY,"
                                                                                    + " MYTHIC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_title_color_code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("칭호 색상 코드")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_left_title_rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("좌측 칭호 등급")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("우측 칭호")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].user_right_title_rarity")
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
                                                                                "value.content[].is_subscriber")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "작성자 구독자 여부 (구독자"
                                                                                    + " 뱃지용,"
                                                                                    + " LUT-455)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].item_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "아이템 타입"
                                                                                    + " (HEAD/BACK/BASIC/FULL/EFFECT/ETC)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].equipped_item_rarities[].rarity")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이템 희귀도")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입"),
                                                                fieldWithPath(
                                                                                "value.content[].activity_type_display_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("활동 타입 표시명"),
                                                                fieldWithPath(
                                                                                "value.content[].category")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("카테고리"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].description")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("피드 설명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 타입")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("참조 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].reference_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("참조 이름")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].visibility")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("공개 범위"),
                                                                fieldWithPath(
                                                                                "value.content[].guild_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("길드 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].guild_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("길드명")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].image_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("이미지 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].icon_url")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("아이콘 URL")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].like_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("좋아요 수"),
                                                                fieldWithPath(
                                                                                "value.content[].comment_count")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("댓글 수"),
                                                                fieldWithPath(
                                                                                "value.content[].liked_by_me")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 좋아요 했는지"),
                                                                fieldWithPath(
                                                                                "value.content[].is_my_feed")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("내가 작성한 피드인지"),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("생성 일시"),
                                                                fieldWithPath(
                                                                                "value.content[].execution_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("미션 실행 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].duration_minutes")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("수행 시간(분)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].exp_earned")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("획득 경험치")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].category_id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("카테고리 ID")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].mission_category_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "미션 카테고리 표시명 —"
                                                                                    + " Accept-Language"
                                                                                    + " 번역, 비미션 피드는"
                                                                                    + " null"
                                                                                    + " (LUT-560)")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].translation")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("번역 정보")
                                                                        .optional(),
                                                                fieldWithPath(
                                                                                "value.content[].is_under_review")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("신고 처리중 여부")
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
    @DisplayName("GET /api/v1/feeds/search : 피드 검색 (카테고리 지정)")
    void searchFeedsByCategoryTest() throws Exception {
        // given
        ActivityFeedResponse feedResponse =
                MockUtil.readJsonFileToClass(
                        "fixture/feed/activityFeedResponse.json", ActivityFeedResponse.class);
        Page<ActivityFeedResponse> responses =
                new PageImpl<>(List.of(feedResponse), PageRequest.of(0, 20), 1);

        when(feedQueryService.searchFeedsByCategory(
                        anyString(), anyString(), anyString(), anyInt(), anyInt(), any()))
                .thenReturn(responses);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/search")
                                .with(user(MOCK_USER_ID))
                                .param("keyword", "운동")
                                .param("category", "건강")
                                .param("page", "0")
                                .param("size", "20")
                                .contentType(MediaType.APPLICATION_JSON));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/feeds/search : 피드 검색 - 검색어 2글자 미만")
    void searchFeedsShortKeywordTest() throws Exception {
        // when - 검색어가 1글자인 경우 빈 결과 반환
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/feeds/search")
                                .with(user(MOCK_USER_ID))
                                .param("keyword", "운")
                                .param("page", "0")
                                .param("size", "20")
                                .contentType(MediaType.APPLICATION_JSON));

        // then
        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.empty").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.total_elements").value(0));
    }
}
