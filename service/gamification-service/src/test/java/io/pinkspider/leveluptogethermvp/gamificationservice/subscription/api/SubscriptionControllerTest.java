package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application.SubscriptionGrantService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application.SubscriptionService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.SubscriptionEntitlementResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.SubscriptionVerifyRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import java.time.LocalDateTime;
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
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = SubscriptionController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SubscriptionControllerTest {

    @Autowired protected MockMvc mockMvc;

    @MockitoBean private SubscriptionService subscriptionService;

    @MockitoBean private SubscriptionGrantService subscriptionGrantService;

    @Autowired private ObjectMapper objectMapper;

    private static final String MOCK_USER_ID = "test-user-123";

    @Test
    @DisplayName("GET /api/v1/subscriptions/me : 내 구독 상태 조회 (LUT-450)")
    void getMySubscriptionTest() throws Exception {
        // 유예기간 케이스 — 응답 필드가 전부 채워져 문서화에 적합
        when(subscriptionService.getMyEntitlement(anyString()))
                .thenReturn(
                        new SubscriptionEntitlementResponse(
                                SubscriptionStatus.GRACE_PERIOD,
                                true,
                                SubscriptionPlan.MONTHLY,
                                LocalDateTime.of(2026, 9, 1, 0, 0, 0),
                                LocalDateTime.of(2026, 9, 15, 0, 0, 0),
                                true,
                                false,
                                null,
                                SubscriptionPaymentIssue.GRACE_PERIOD,
                                "ios"));

        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/subscriptions/me")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "구독-01. 내 구독 상태 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Subscription")
                                                        .description(
                                                                "내 구독 권한(entitlement) 조회 (JWT 토큰 인증"
                                                                    + " 필요) — 프론트 구독 상태의 단일 출처. 구독"
                                                                    + " 이력이 없으면 status=NONE")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("구독 권한 정보"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "구독 상태"
                                                                                    + " (NONE|ACTIVE|GRACE_PERIOD|EXPIRED)"),
                                                                fieldWithPath("value.is_entitled")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "구독 권한 보유 여부"
                                                                                    + " (ACTIVE 또는"
                                                                                    + " GRACE_PERIOD)"),
                                                                fieldWithPath("value.plan")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "내부 플랜"
                                                                                    + " (MONTHLY|ANNUAL)"
                                                                                    + " — NONE이면"
                                                                                    + " null"),
                                                                fieldWithPath("value.expires_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "만료 시각 (ISO 8601) —"
                                                                                        + " NONE이면"
                                                                                        + " null"),
                                                                fieldWithPath(
                                                                                "value.grace_period_expires_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "유예기간 종료 시각 (ISO"
                                                                                    + " 8601) — 유예"
                                                                                    + " 중이 아니면"
                                                                                    + " null"),
                                                                fieldWithPath("value.auto_renew")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동갱신 여부"),
                                                                fieldWithPath("value.trial_used")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "무료 체험 사용 여부 — 유저"
                                                                                    + " 평생 이력(체험을 쓴"
                                                                                    + " 적 있음). 이번"
                                                                                    + " 결제 건 판정에는"
                                                                                    + " 쓰지 말 것"
                                                                                    + " (LUT-500)"),
                                                                fieldWithPath("value.trial")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .optional()
                                                                        .description(
                                                                                "LUT-500: 결제 건별 무료"
                                                                                    + " 체험 여부 — 조회"
                                                                                    + " 응답에서는 항상"
                                                                                    + " null"
                                                                                    + " (/verify"
                                                                                    + " 응답에만 값이"
                                                                                    + " 실린다)"),
                                                                fieldWithPath("value.payment_issue")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "결제가 밀린 상태"
                                                                                    + " (GRACE_PERIOD"
                                                                                    + " = 유예 기간, 혜택"
                                                                                    + " 유지 — 기한은"
                                                                                    + " grace_period_expires_at"
                                                                                    + " | ON_HOLD ="
                                                                                    + " 혜택이 멈춘 채 결제"
                                                                                    + " 대기: Google"
                                                                                    + " 계정 보류·iOS"
                                                                                    + " 결제 재시도, 만료"
                                                                                    + " 뒤 60일까지)."
                                                                                    + " 밀리지 않았으면"
                                                                                    + " null — 키는 늘"
                                                                                    + " 있다(NONE"
                                                                                    + " 포함)."
                                                                                    + " Android 유예"
                                                                                    + " 기간은 status"
                                                                                    + " 가 ACTIVE 로"
                                                                                    + " 나가므로 유예 여부는"
                                                                                    + " 이 값으로 본다"),
                                                                fieldWithPath("value.platform")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "구독한 스토어"
                                                                                    + " (ios|android)"
                                                                                    + " — 구독 이력이"
                                                                                    + " 없으면 null"))
                                                        .build())));

        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.status").value("GRACE_PERIOD"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_entitled").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.plan").value("MONTHLY"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.auto_renew").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.trial_used").value(false))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.payment_issue")
                                .value("GRACE_PERIOD"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.platform").value("ios"));
    }

    @Test
    @DisplayName("GET /api/v1/subscriptions/app-account-token : 스토어 결제용 앱 계정 토큰 (LUT-507)")
    void getAppAccountTokenTest() throws Exception {
        when(subscriptionService.getAppAccountToken(anyString()))
                .thenReturn(
                        new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain
                                .dto.SubscriptionAccountTokenResponse(
                                "4f43937f-3c7d-492a-ad0f-49e7b63a9c5c"));

        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/subscriptions/app-account-token")
                                        .with(user(MOCK_USER_ID)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "구독-03. 스토어 결제용 앱 계정 토큰 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Subscription")
                                                        .description(
                                                                "LUT-507: 스토어 결제 직전 조회해 iOS"
                                                                    + " appAccountToken / Android"
                                                                    + " obfuscatedAccountIdAndroid"
                                                                    + " 로 그대로 전달한다 (JWT 토큰 인증 필요)."
                                                                    + " 유저별 고정 UUID — 검증·웹훅이 거래의 실제"
                                                                    + " 결제 계정을 판정하는 키")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("토큰 정보"),
                                                                fieldWithPath(
                                                                                "value.app_account_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "스토어 결제에 실을 앱 계정 토큰"
                                                                                    + " (UUID)"))
                                                        .build())));

        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.app_account_token")
                                .value("4f43937f-3c7d-492a-ad0f-49e7b63a9c5c"));
    }

    @Test
    @DisplayName("POST /api/v1/subscriptions/verify : 구독 영수증 검증 + 권한 부여 (LUT-451)")
    void verifySubscriptionTest() throws Exception {
        LocalDateTime expiresAt = LocalDateTime.of(2026, 10, 4, 0, 0, 0);
        when(subscriptionGrantService.verifyAndGrant(
                        anyString(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(
                        new SubscriptionEntitlementResponse(
                                SubscriptionStatus.ACTIVE,
                                true,
                                SubscriptionPlan.MONTHLY,
                                expiresAt,
                                null,
                                true,
                                true,
                                true,
                                null,
                                "ios"));

        SubscriptionVerifyRequest request =
                SubscriptionVerifyRequest.builder()
                        .platform("ios")
                        .productId("membership_1m")
                        .transactionId("2000000123456789")
                        .build();

        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post(
                                                "/api/v1/subscriptions/verify")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "구독-02. 구독 영수증 검증·권한 부여",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Subscription")
                                                        .description(
                                                                "스토어 구독 영수증 검증 + 권한 부여 (JWT 토큰 인증"
                                                                    + " 필요) — 최초 구매와 복원(Restore)"
                                                                    + " 공용, 멱등. ios:"
                                                                    + " transaction_id, android:"
                                                                    + " purchase_token 필수")
                                                        .requestFields(
                                                                fieldWithPath("platform")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "결제 플랫폼"
                                                                                    + " (ios|android)"),
                                                                fieldWithPath("product_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "스토어 상품 ID (ios:"
                                                                                    + " membership_1m|membership_1y,"
                                                                                    + " android:"
                                                                                    + " membership)"),
                                                                fieldWithPath("transaction_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "iOS 트랜잭션 ID (App"
                                                                                    + " Store"
                                                                                    + " Server API"
                                                                                    + " 조회 키)"),
                                                                fieldWithPath("purchase_token")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "Android purchase"
                                                                                    + " token"
                                                                                    + " (subscriptionsv2"
                                                                                    + " 검증 키)"),
                                                                fieldWithPath("base_plan_id")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "Android base plan"
                                                                                    + " ID (1m|1y)"
                                                                                    + " — 검증"
                                                                                    + " 비활성(dev) 모드"
                                                                                    + " 플랜 판정 힌트"))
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
                                                                                "부여된 구독 권한 정보"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "구독 상태"
                                                                                    + " (NONE|ACTIVE|GRACE_PERIOD|EXPIRED)"),
                                                                fieldWithPath("value.is_entitled")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("구독 권한 보유 여부"),
                                                                fieldWithPath("value.plan")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "내부 플랜"
                                                                                    + " (MONTHLY|ANNUAL)"),
                                                                fieldWithPath("value.expires_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "만료 시각 (ISO 8601)"),
                                                                fieldWithPath(
                                                                                "value.grace_period_expires_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "유예기간 종료 시각 (ISO"
                                                                                    + " 8601) — 유예"
                                                                                    + " 중이 아니면"
                                                                                    + " null"),
                                                                fieldWithPath("value.auto_renew")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("자동갱신 여부"),
                                                                fieldWithPath("value.trial_used")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description(
                                                                                "무료 체험 사용 여부 — 유저"
                                                                                    + " 평생 이력(체험을 쓴"
                                                                                    + " 적 있음). 체험"
                                                                                    + " 소진 후 정가"
                                                                                    + " 재구독에도 true"
                                                                                    + " 이므로 이번 결제"
                                                                                    + " 판정에 쓰지 말 것"
                                                                                    + " (LUT-500)"),
                                                                fieldWithPath("value.trial")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .optional()
                                                                        .description(
                                                                                "LUT-500: 이번 검증 결제"
                                                                                    + " 건이 무료 체험으로"
                                                                                    + " 시작됐는지 (결제"
                                                                                    + " 원장 subscription_payment_history.trial"
                                                                                    + " 과 동일) — 성공"
                                                                                    + " 문구 판정용"),
                                                                fieldWithPath("value.payment_issue")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "결제가 밀린 상태"
                                                                                    + " (GRACE_PERIOD|ON_HOLD)"
                                                                                    + " — 밀리지 않았으면"
                                                                                    + " null, 키는 늘"
                                                                                    + " 있다. 뜻은 내 구독"
                                                                                    + " 상태 조회와 같다"),
                                                                fieldWithPath("value.platform")
                                                                        .type(JsonFieldType.STRING)
                                                                        .optional()
                                                                        .description(
                                                                                "구독한 스토어"
                                                                                    + " (ios|android)"))
                                                        .build())));

        resultActions
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.status").value("ACTIVE"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_entitled").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.plan").value("MONTHLY"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.trial_used").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.trial").value(true))
                .andExpect(
                        MockMvcResultMatchers.jsonPath(
                                "$.value", org.hamcrest.Matchers.hasKey("payment_issue")))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.payment_issue")
                                .value(org.hamcrest.Matchers.nullValue()))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.platform").value("ios"));
    }

    @Test
    @DisplayName("POST /api/v1/subscriptions/verify : platform 누락이면 400")
    void verifySubscriptionInvalidRequestTest() throws Exception {
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/subscriptions/verify")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"product_id\":\"membership_1m\"}"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/v1/subscriptions/me : 구독 이력이 없으면 NONE")
    void getMySubscriptionNoneTest() throws Exception {
        when(subscriptionService.getMyEntitlement(anyString()))
                .thenReturn(SubscriptionEntitlementResponse.none());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/subscriptions/me")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.status").value("NONE"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_entitled").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.auto_renew").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.trial_used").value(false))
                // LUT-1013: 구독 이력이 없어도 payment_issue 키는 싣는다(값 null) — 웹이 키의 유무로 서버 지원 여부를 가린다
                .andExpect(
                        MockMvcResultMatchers.jsonPath(
                                "$.value", org.hamcrest.Matchers.hasKey("payment_issue")))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.payment_issue")
                                .value(org.hamcrest.Matchers.nullValue()))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.platform")
                                .value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    @DisplayName(
            "GET /api/v1/subscriptions/me : 결제 보류 — status 는 EXPIRED 그대로, payment_issue 가 ON_HOLD"
                    + " (LUT-1013)")
    void getMySubscriptionOnHoldTest() throws Exception {
        when(subscriptionService.getMyEntitlement(anyString()))
                .thenReturn(
                        new SubscriptionEntitlementResponse(
                                SubscriptionStatus.EXPIRED,
                                false,
                                SubscriptionPlan.ANNUAL,
                                LocalDateTime.of(2026, 12, 15, 1, 21, 58),
                                null,
                                true,
                                true,
                                null,
                                SubscriptionPaymentIssue.ON_HOLD,
                                "android"));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/subscriptions/me")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.status").value("EXPIRED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.is_entitled").value(false))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.payment_issue").value("ON_HOLD"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.platform").value("android"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.value.expires_at")
                                .value("2026-12-15T01:21:58Z"));
    }
}
