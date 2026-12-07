package io.pinkspider.leveluptogethermvp.guildservice.api;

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
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildSourceLocaleBackfillResponse;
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
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = GuildSourceLocaleInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("GuildSourceLocaleInternalController 테스트 (LUT-892)")
class GuildSourceLocaleInternalControllerTest {

    private static final String TAG = "Guild - Admin Internal";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private GuildSourceLocaleBackfillService backfillService;

    @Test
    @DisplayName("POST /api/internal/guilds/source-locale/backfill : 원문 언어 백필")
    void backfill() throws Exception {
        when(backfillService.backfill())
                .thenReturn(
                        new GuildSourceLocaleBackfillResponse(
                                new SourceLocaleBackfillTally(
                                        176, 142, Map.of("ko", 140L, "ja", 2L)),
                                new SourceLocaleBackfillTally(63, 20, Map.of("ko", 20L)),
                                new SourceLocaleBackfillTally(13, 11, Map.of("ko", 11L))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                "/api/internal/guilds/source-locale/backfill"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "길드-내부-01. 원문 언어 백필",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "LUT-892: 원문 언어가 비어 있는 길드(이름+소개,"
                                                            + " LUT-894)·길드 글(제목+본문)·길드 댓글을 문자"
                                                            + " 종류(한글·가나·아랍 문자)로 판정해 채운다 —"
                                                            + " ko·ja·ar, 판정할 수 없는 글(라틴 문자만·한자만·짧은"
                                                            + " 글)은 그대로 둔다. 운영자가 배포 뒤 한 번 실행하고, 여러"
                                                            + " 번 돌려도 결과가 같다(다시 돌리면 filled 0)")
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
                                                        fieldWithPath("value.posts")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description("길드 글 결과"),
                                                        fieldWithPath("value.posts.read")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "읽은 행 수 (원문 언어가 비어 있던 행 —"
                                                                            + " 판정할 수 없는 글은 다시 돌려도"
                                                                            + " 또 읽는다)"),
                                                        fieldWithPath("value.posts.filled")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "원문 언어를 채운 행 수 (다시 돌리면"
                                                                                + " 0)"),
                                                        fieldWithPath("value.posts.by_locale")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description(
                                                                        "채운 행 수의 언어별 내역 (ko·ja·ar,"
                                                                                + " 채운 언어만)"),
                                                        fieldWithPath("value.posts.by_locale.*")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그 언어로 채운 행 수"),
                                                        fieldWithPath("value.comments")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description("길드 댓글 결과"),
                                                        fieldWithPath("value.comments.read")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "읽은 행 수 (원문 언어가 비어 있던 행 —"
                                                                            + " 판정할 수 없는 글은 다시 돌려도"
                                                                            + " 또 읽는다)"),
                                                        fieldWithPath("value.comments.filled")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "원문 언어를 채운 행 수 (다시 돌리면"
                                                                                + " 0)"),
                                                        fieldWithPath("value.comments.by_locale")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description(
                                                                        "채운 행 수의 언어별 내역 (ko·ja·ar,"
                                                                                + " 채운 언어만)"),
                                                        fieldWithPath("value.comments.by_locale.*")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그 언어로 채운 행 수"),
                                                        fieldWithPath("value.guilds")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description(
                                                                        "길드 결과 (이름+소개로 판정, LUT-894"
                                                                                + " — 추가 필드)"),
                                                        fieldWithPath("value.guilds.read")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("읽은 행 수"),
                                                        fieldWithPath("value.guilds.filled")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "원문 언어를 채운 행 수 (다시 돌리면"
                                                                                + " 0)"),
                                                        fieldWithPath("value.guilds.by_locale")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description("채운 행 수의 언어별 내역"),
                                                        fieldWithPath("value.guilds.by_locale.*")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그 언어로 채운 행 수"))
                                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.posts.filled").value(142))
                .andExpect(jsonPath("$.value.posts.by_locale.ko").value(140))
                .andExpect(jsonPath("$.value.comments.read").value(63))
                .andExpect(jsonPath("$.value.guilds.filled").value(11));

        verify(backfillService).backfill();
    }
}
