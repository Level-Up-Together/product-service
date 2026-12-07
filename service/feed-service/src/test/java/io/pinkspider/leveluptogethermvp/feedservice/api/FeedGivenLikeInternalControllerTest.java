package io.pinkspider.leveluptogethermvp.feedservice.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedGivenLikeBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedGivenLikeBackfillService;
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
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = FeedGivenLikeInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("FeedGivenLikeInternalController 테스트 (LUT-890)")
class FeedGivenLikeInternalControllerTest {

    private static final String TAG = "Feed - Admin Internal";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private FeedGivenLikeBackfillService backfillService;

    @Test
    @DisplayName("POST /api/internal/feeds/given-likes/backfill : 좋아요 주기 백필")
    void backfill() throws Exception {
        when(backfillService.backfill())
                .thenReturn(new FeedGivenLikeBackfillResponse(21, 8, 29, 6));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                "/api/internal/feeds/given-likes/backfill"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "피드-내부-01. 좋아요 주기 백필",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "LUT-890: 업적 '좋아요 주기' 백필 — 지금 켜져 있는 피드"
                                                                + " 좋아요·댓글 좋아요(내 것 제외)로 기록과 누적"
                                                                + " 수를 채운다. 운영자가 배포 뒤 한 번 실행한다."
                                                                + " 업적 판정·알림은 하지 않고, 여러 번 돌려도"
                                                                + " 결과가 같다(다시 돌리면 inserted·"
                                                                + "users_updated 가 0)")
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description("백필 결과"),
                                                        fieldWithPath("value.feed_likes")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "읽은 피드 좋아요 수 (내 피드에 누른"
                                                                                + " 것 제외)"),
                                                        fieldWithPath("value.comment_likes")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "읽은 댓글 좋아요 수 (내 댓글에 누른"
                                                                                + " 것 제외)"),
                                                        fieldWithPath("value.inserted")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "새로 넣은 기록 수 (다시 돌리면 0)"),
                                                        fieldWithPath("value.users_updated")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "누적 수가 바뀐 유저 수 (다시 돌리면"
                                                                                + " 0)"))
                                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.feed_likes").value(21))
                .andExpect(jsonPath("$.value.comment_likes").value(8))
                .andExpect(jsonPath("$.value.inserted").value(29))
                .andExpect(jsonPath("$.value.users_updated").value(6));

        verify(backfillService).backfill();
    }
}
