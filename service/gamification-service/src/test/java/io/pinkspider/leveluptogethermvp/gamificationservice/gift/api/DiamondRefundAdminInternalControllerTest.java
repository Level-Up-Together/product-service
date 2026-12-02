package io.pinkspider.leveluptogethermvp.gamificationservice.gift.api;

import static org.mockito.Mockito.when;
import static org.springframework.restdocs.headers.HeaderDocumentation.headerWithName;
import static org.springframework.restdocs.headers.HeaderDocumentation.requestHeaders;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondRefundService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondRefundResponse;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = DiamondRefundAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@ActiveProfiles("test")
@DisplayName("DiamondRefundAdminInternalController 테스트 (LUT-887)")
class DiamondRefundAdminInternalControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private DiamondRefundService diamondRefundService;

    @Test
    @DisplayName("POST /api/internal/diamond-payments/{purchaseId}/refund : 결제 건 환불 처리 + 선물 회수")
    void refund() throws Exception {
        when(diamondRefundService.refundByPurchaseId(11L, "admin"))
                .thenReturn(
                        Optional.of(
                                new DiamondRefundResponse(
                                        11L, false, List.of(501L, 502L), List.of("sender-1"))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/diamond-payments/{purchaseId}/refund", 11L)
                                .header("X-Admin-Id", 9L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.purchase_id").value(11))
                .andExpect(jsonPath("$.value.already_refunded").value(false))
                .andExpect(jsonPath("$.value.revoked_gift_ids[1]").value(502))
                .andExpect(jsonPath("$.value.restricted_user_ids[0]").value("sender-1"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-diamond-payment-refund",
                                ResourceSnippetParameters.builder()
                                        .tag("Diamond Payment - Admin Internal")
                                        .description(
                                                "다이아 결제 건 환불 처리 (LUT-887, 내부 API) — 운영자 수동·스토어 알림"
                                                    + " 누락 대비. 결제 건을 REFUNDED 로 표시하고 그 결제의 핑크가 쓰인"
                                                    + " 선물을 회수한다(받는 사람 인벤토리 회수·알림, 보낸 사람은 선물 관련 환불"
                                                    + " 2건 이상이면 선물 제한). 다이아 잔액은 건드리지 않는다. 이미 환불된 건은"
                                                    + " already_refunded=true 로 아무것도 하지 않는다. 없는 결제"
                                                    + " 건 404 121016"),
                                pathParameters(
                                        parameterWithName("purchaseId")
                                                .description("결제 건 ID (diamond-payments 의 id)")),
                                requestHeaders(
                                        headerWithName("X-Admin-Id")
                                                .description("운영자 ID (선택 — 서버 로그에 남긴다)")
                                                .optional()),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value").description("환불 처리 결과"),
                                        fieldWithPath("value.purchase_id").description("결제 건 ID"),
                                        fieldWithPath("value.already_refunded")
                                                .description("이미 환불 처리된 건이었는가"),
                                        fieldWithPath("value.revoked_gift_ids[]")
                                                .description("이번에 회수한 선물 ID"),
                                        fieldWithPath("value.restricted_user_ids[]")
                                                .description("이번에 새로 선물 제한이 걸린 유저 ID"))));
    }

    @Test
    @DisplayName("이미 환불된 건은 already_refunded=true, 없는 결제 건은 404 121016")
    void alreadyRefundedAndNotFound() throws Exception {
        when(diamondRefundService.refundByPurchaseId(11L, "admin"))
                .thenReturn(Optional.of(DiamondRefundResponse.alreadyRefunded(11L)));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                "/api/internal/diamond-payments/11/refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.already_refunded").value(true))
                .andExpect(jsonPath("$.value.revoked_gift_ids").isEmpty());

        when(diamondRefundService.refundByPurchaseId(999L, "admin")).thenReturn(Optional.empty());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                "/api/internal/diamond-payments/999/refund"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121016"));
    }
}
