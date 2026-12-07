package io.pinkspider.leveluptogethermvp.missionservice.api;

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
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionSourceLocaleBackfillResponse;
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
        controllers = MissionSourceLocaleInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("MissionSourceLocaleInternalController 테스트 (LUT-894)")
class MissionSourceLocaleInternalControllerTest {

    private static final String TAG = "Mission - Admin Internal";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private MissionSourceLocaleBackfillService backfillService;

    @Test
    @DisplayName("POST /api/internal/missions/source-locale/backfill : 원문 언어 백필")
    void backfill() throws Exception {
        when(backfillService.backfill())
                .thenReturn(
                        new MissionSourceLocaleBackfillResponse(
                                new SourceLocaleBackfillTally(
                                        680, 590, Map.of("ko", 585L, "ja", 5L))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                "/api/internal/missions/source-locale/backfill"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "미션-내부-원문언어. 원문 언어 백필",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "LUT-894: 원문 언어가 비어 있는 미션(대표 컬럼 제목+설명)을 문자"
                                                            + " 종류(한글·가나·아랍 문자)로 판정해 채운다 —"
                                                            + " ko·ja·ar, 판정할 수 없는 미션(라틴 문자만·한자만·짧은"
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
                                                        fieldWithPath("value.missions")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description("미션 결과"),
                                                        fieldWithPath("value.missions.read")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "읽은 행 수 (원문 언어가 비어 있던 행 —"
                                                                                + " 판정할 수 없는 미션은 다시"
                                                                                + " 돌려도 또 읽는다)"),
                                                        fieldWithPath("value.missions.filled")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "원문 언어를 채운 행 수 (다시 돌리면"
                                                                                + " 0)"),
                                                        fieldWithPath("value.missions.by_locale")
                                                                .type(JsonFieldType.OBJECT)
                                                                .description(
                                                                        "채운 행 수의 언어별 내역 (ko·ja·ar,"
                                                                                + " 채운 언어만)"),
                                                        fieldWithPath("value.missions.by_locale.*")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그 언어로 채운 행 수"))
                                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.missions.filled").value(590))
                .andExpect(jsonPath("$.value.missions.by_locale.ko").value(585));

        verify(backfillService).backfill();
    }
}
