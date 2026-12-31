package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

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
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarLevelRewardBackfillService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarLevelRewardBackfillResponse;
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
        controllers = AvatarLevelRewardInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("AvatarLevelRewardInternalController 테스트")
class AvatarLevelRewardInternalControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean AvatarLevelRewardBackfillService backfillService;

    @Test
    @DisplayName("POST /api/internal/avatar/level-rewards/backfill : 이미 그 레벨을 넘은 유저에게 레벨 보상 채우기")
    void backfill() throws Exception {
        when(backfillService.backfill())
                .thenReturn(new AvatarLevelRewardBackfillResponse(2, 1840, 12, 1771, 5313));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                "/api/internal/avatar/level-rewards/backfill"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.lowest_acquire_level").value(2))
                .andExpect(jsonPath("$.value.scanned_users").value(1840))
                .andExpect(jsonPath("$.value.skipped_users").value(12))
                .andExpect(jsonPath("$.value.granted_users").value(1771))
                .andExpect(jsonPath("$.value.granted_parts").value(5313))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타레벨보상-01. 이미 넘은 유저 채우기",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag("Avatar - Admin Internal")
                                                .description(
                                                        "아바타 레벨 보상 채우기 — 판매 중인 레벨 획득"
                                                                + " 부위의 가장 낮은 획득 레벨 이상인 유저를"
                                                                + " 유저 ID 순으로 500명씩 끝까지 훑어,"
                                                                + " 획득 레벨이 그 유저의 레벨 이하인데"
                                                                + " 아직 안 가진 부위를 준다. 운영자가"
                                                                + " 배포 뒤 한 번 부른다(서버 기동 때 자동"
                                                                + " 실행 없음). 알림은 보내지 않는다."
                                                                + " 탈퇴·정지 유저는 건너뛴다. 본문 없음."
                                                                + " 다시 불러도 같은 결과다(granted_users"
                                                                + "·granted_parts 0)")
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value.lowest_acquire_level")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "판매 중인 레벨 획득 부위의 가장"
                                                                                + " 낮은 획득 레벨 — 이"
                                                                                + " 레벨 이상인 유저만"
                                                                                + " 훑는다. 그런 부위가"
                                                                                + " 없으면 null")
                                                                .optional(),
                                                        fieldWithPath("value.scanned_users")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("훑은 유저 수(건너뛴 유저 포함)"),
                                                        fieldWithPath("value.skipped_users")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "활성 유저가 아니어서(탈퇴·정지)"
                                                                                + " 건너뛴 유저 수"),
                                                        fieldWithPath("value.granted_users")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("부위를 하나라도 새로 받은 유저 수"),
                                                        fieldWithPath("value.granted_parts")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("새로 넣은 보유 행 수"))
                                                .build())));
        verify(backfillService).backfill();
    }

    @Test
    @DisplayName("판매 중인 레벨 획득 부위가 없으면 lowest_acquire_level 은 null 로, 수는 0 으로 나간다(키는 그대로)")
    void nothingToBackfill() throws Exception {
        when(backfillService.backfill())
                .thenReturn(new AvatarLevelRewardBackfillResponse(null, 0, 0, 0, 0));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                "/api/internal/avatar/level-rewards/backfill"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.lowest_acquire_level").doesNotExist())
                .andExpect(jsonPath("$.value.scanned_users").value(0));
    }
}
