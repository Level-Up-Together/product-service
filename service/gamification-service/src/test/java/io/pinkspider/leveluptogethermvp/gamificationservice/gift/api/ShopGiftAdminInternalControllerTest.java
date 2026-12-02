package io.pinkspider.leveluptogethermvp.gamificationservice.gift.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.headers.HeaderDocumentation.headerWithName;
import static org.springframework.restdocs.headers.HeaderDocumentation.requestHeaders;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.requestFields;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.restdocs.request.RequestDocumentation.queryParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftRestrictionAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftAdminResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionLogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionAction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRevokeReason;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = ShopGiftAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@ActiveProfiles("test")
@DisplayName("ShopGiftAdminInternalController 테스트 (LUT-887)")
class ShopGiftAdminInternalControllerTest {

    private static final String TAG = "Shop Gift - Admin Internal";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ShopGiftAdminService shopGiftAdminService;
    @MockitoBean private ShopGiftRestrictionAdminService restrictionService;

    private static ShopGiftRestrictionResponse restriction(boolean active) {
        return new ShopGiftRestrictionResponse(
                "user-1",
                "루미",
                active,
                ShopGiftRestrictionSource.AUTO_REFUND,
                active ? "선물 관련 환불 2건" : "소명 확인",
                active ? null : 9L,
                LocalDateTime.of(2026, 12, 1, 0, 0),
                active ? null : LocalDateTime.of(2026, 12, 2, 0, 0),
                2L);
    }

    private static FieldDescriptor[] restrictionFields(String prefix) {
        return new FieldDescriptor[] {
            fieldWithPath(prefix + "user_id").description("유저 ID"),
            fieldWithPath(prefix + "nickname").description("닉네임").optional(),
            fieldWithPath(prefix + "active").description("지금 제한 중인가"),
            fieldWithPath(prefix + "source")
                    .description("마지막 제한의 출처 — AUTO_REFUND(선물 관련 환불 2건 이상) / ADMIN(운영자)")
                    .optional(),
            fieldWithPath(prefix + "reason").description("마지막 제한·해제 사유").optional(),
            fieldWithPath(prefix + "admin_id")
                    .description("마지막으로 제한·해제한 운영자 ID (자동 제한은 null)")
                    .optional(),
            fieldWithPath(prefix + "restricted_at").description("제한 시각 (UTC)").optional(),
            fieldWithPath(prefix + "lifted_at").description("해제 시각 (UTC, 제한 중이면 null)").optional(),
            fieldWithPath(prefix + "refund_count")
                    .description("선물 관련 환불 건수 — 그 유저의 선물에 쓰인 결제 건 중 환불된 것(중복 없이)")
        };
    }

    private static FieldDescriptor[] pageFields() {
        return new FieldDescriptor[] {
            fieldWithPath("code").description("응답 코드"),
            fieldWithPath("message").description("응답 메시지"),
            fieldWithPath("value").description("페이지"),
            fieldWithPath("value.content[]").description("목록"),
            fieldWithPath("value.page").description("페이지 번호 (0부터)"),
            fieldWithPath("value.size").description("페이지 크기"),
            fieldWithPath("value.total_elements").description("전체 건수"),
            fieldWithPath("value.total_pages").description("전체 페이지 수"),
            fieldWithPath("value.first").description("첫 페이지인가"),
            fieldWithPath("value.last").description("마지막 페이지인가")
        };
    }

    private static FieldDescriptor[] concat(FieldDescriptor[] a, FieldDescriptor[] b) {
        FieldDescriptor[] result = new FieldDescriptor[a.length + b.length];
        System.arraycopy(a, 0, result, 0, a.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }

    @Test
    @DisplayName("GET /api/internal/shop-gifts : 선물 내역")
    void search() throws Exception {
        ShopGiftAdminResponse revoked =
                new ShopGiftAdminResponse(
                        501L,
                        "sender-1",
                        "보낸이",
                        "recipient-1",
                        "받는이",
                        7L,
                        "별빛 날개",
                        30,
                        "생일 축하해",
                        ShopGiftStatus.REVOKED,
                        LocalDateTime.of(2026, 12, 1, 3, 0),
                        LocalDateTime.of(2026, 12, 1, 4, 0),
                        LocalDateTime.of(2026, 12, 2, 1, 0),
                        ShopGiftRevokeReason.REFUND,
                        11L,
                        "ios",
                        "2000001234",
                        LocalDateTime.of(2026, 12, 2, 0, 59));
        when(shopGiftAdminService.search(
                        eq("sender-1"),
                        isNull(),
                        isNull(),
                        eq("보낸"),
                        eq(ShopGiftStatus.REVOKED),
                        eq(LocalDate.of(2026, 12, 1)),
                        eq(LocalDate.of(2026, 12, 2)),
                        eq(0),
                        eq(20)))
                .thenReturn(new ShopGiftPageResponse<>(List.of(revoked), 0, 20, 1, 1, true, true));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/internal/shop-gifts")
                                .queryParam("user_id", "sender-1")
                                .queryParam("nickname", "보낸")
                                .queryParam("status", "REVOKED")
                                .queryParam("from", "2026-12-01")
                                .queryParam("to", "2026-12-02")
                                .queryParam("page", "0")
                                .queryParam("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.content[0].gift_id").value(501))
                .andExpect(jsonPath("$.value.content[0].store_transaction_id").value("2000001234"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-shop-gift-search",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description(
                                                "선물 내역 (LUT-887, 내부 API) — 최신 먼저. 환불로 회수된 선물은 그 결제"
                                                    + " 건의 platform·store_transaction_id·refunded_at"
                                                    + " 이 채워진다"),
                                queryParameters(
                                        parameterWithName("user_id")
                                                .description("보낸 사람이거나 받는 사람인 유저 ID")
                                                .optional(),
                                        parameterWithName("sender_id")
                                                .description("보낸 사람 유저 ID")
                                                .optional(),
                                        parameterWithName("recipient_id")
                                                .description("받는 사람 유저 ID")
                                                .optional(),
                                        parameterWithName("nickname")
                                                .description("보낸 사람이나 받는 사람의 닉네임 (부분 일치)")
                                                .optional(),
                                        parameterWithName("status")
                                                .description("DELIVERED(전달됨) / REVOKED(회수됨)")
                                                .optional(),
                                        parameterWithName("from")
                                                .description("시작 날짜 (KST, yyyy-MM-dd, 포함)")
                                                .optional(),
                                        parameterWithName("to")
                                                .description("끝 날짜 (KST, yyyy-MM-dd, 포함)")
                                                .optional(),
                                        parameterWithName("page")
                                                .description("페이지 번호 (기본 0)")
                                                .optional(),
                                        parameterWithName("size")
                                                .description("페이지 크기 (기본 20, 최대 200)")
                                                .optional()),
                                responseFields(
                                        concat(
                                                pageFields(),
                                                new FieldDescriptor[] {
                                                    fieldWithPath("value.content[].gift_id")
                                                            .description("선물 ID"),
                                                    fieldWithPath("value.content[].sender_id")
                                                            .description("보낸 사람 유저 ID"),
                                                    fieldWithPath("value.content[].sender_nickname")
                                                            .description("보낸 사람 닉네임")
                                                            .optional(),
                                                    fieldWithPath("value.content[].recipient_id")
                                                            .description("받는 사람 유저 ID"),
                                                    fieldWithPath(
                                                                    "value.content[].recipient_nickname")
                                                            .description("받는 사람 닉네임")
                                                            .optional(),
                                                    fieldWithPath("value.content[].item_id")
                                                            .description("상점 아이템 ID"),
                                                    fieldWithPath("value.content[].item_name")
                                                            .description("아이템명 (지워진 아이템은 null)")
                                                            .optional(),
                                                    fieldWithPath("value.content[].price_pink")
                                                            .description("차감한 핑크 다이아"),
                                                    fieldWithPath("value.content[].message")
                                                            .description("한 줄 메시지 (가린 뒤 문장)")
                                                            .optional(),
                                                    fieldWithPath("value.content[].status")
                                                            .description("DELIVERED / REVOKED"),
                                                    fieldWithPath("value.content[].created_at")
                                                            .description("선물한 시각 (UTC)"),
                                                    fieldWithPath("value.content[].opened_at")
                                                            .description("받는 사람이 연 시각 (UTC)")
                                                            .optional(),
                                                    fieldWithPath("value.content[].revoked_at")
                                                            .description("회수 시각 (UTC)")
                                                            .optional(),
                                                    fieldWithPath("value.content[].revoke_reason")
                                                            .description("회수 사유 — REFUND")
                                                            .optional(),
                                                    fieldWithPath(
                                                                    "value.content[].revoked_purchase_id")
                                                            .description(
                                                                    "회수를 일으킨 환불 결제 건 ID"
                                                                            + " (diamond-payments 의"
                                                                            + " id)")
                                                            .optional(),
                                                    fieldWithPath("value.content[].platform")
                                                            .description(
                                                                    "그 결제 건의 플랫폼 (ios|android)")
                                                            .optional(),
                                                    fieldWithPath(
                                                                    "value.content[].store_transaction_id")
                                                            .description("그 결제 건의 스토어 거래 ID")
                                                            .optional(),
                                                    fieldWithPath("value.content[].refunded_at")
                                                            .description("그 결제 건의 환불 처리 시각 (UTC)")
                                                            .optional()
                                                }))));
    }

    @Test
    @DisplayName("GET /api/internal/shop-gifts/restrictions : 선물 제한 목록")
    void restrictions() throws Exception {
        when(restrictionService.list(true, 0, 20))
                .thenReturn(
                        new ShopGiftPageResponse<>(
                                List.of(restriction(true)), 0, 20, 1, 1, true, true));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                        "/api/internal/shop-gifts/restrictions")
                                .queryParam("active", "true")
                                .queryParam("page", "0")
                                .queryParam("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.content[0].refund_count").value(2))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-shop-gift-restrictions",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description(
                                                "선물 제한 목록 (LUT-887, 내부 API) — 제한한 시각 최신 먼저. 선물"
                                                        + " 관련 환불 2건 이상이면 서버가 자동 제한한다"),
                                queryParameters(
                                        parameterWithName("active")
                                                .description(
                                                        "true = 지금 제한 중, false = 해제됨, 없으면 제한된 적 있는"
                                                                + " 유저 전부")
                                                .optional(),
                                        parameterWithName("page")
                                                .description("페이지 번호 (기본 0)")
                                                .optional(),
                                        parameterWithName("size")
                                                .description("페이지 크기 (기본 20, 최대 200)")
                                                .optional()),
                                responseFields(
                                        concat(
                                                pageFields(),
                                                restrictionFields("value.content[].")))));
    }

    @Test
    @DisplayName("POST /api/internal/shop-gifts/restrictions : 수동 제한")
    void restrict() throws Exception {
        when(restrictionService.restrict("user-1", "어뷰징 의심", 9L))
                .thenReturn(
                        new ShopGiftRestrictionResponse(
                                "user-1",
                                "루미",
                                true,
                                ShopGiftRestrictionSource.ADMIN,
                                "어뷰징 의심",
                                9L,
                                LocalDateTime.of(2026, 12, 2, 5, 0),
                                null,
                                0L));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/shop-gifts/restrictions")
                                .header("X-Admin-Id", 9L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"user_id\":\" user-1 \",\"reason\":\" 어뷰징 의심 \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.source").value("ADMIN"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-shop-gift-restrict",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description(
                                                "선물 수동 제한 (LUT-887, 내부 API) — 사유 필수. 없는 유저 404"
                                                        + " 121011 · 이미 제한 중 409 121018"),
                                requestHeaders(headerWithName("X-Admin-Id").description("운영자 ID")),
                                requestFields(
                                        fieldWithPath("user_id").description("제한할 유저 ID"),
                                        fieldWithPath("reason").description("사유 (필수, 255자)")),
                                responseFields(
                                        concat(
                                                new FieldDescriptor[] {
                                                    fieldWithPath("code").description("응답 코드"),
                                                    fieldWithPath("message").description("응답 메시지"),
                                                    fieldWithPath("value").description("제한 상태")
                                                },
                                                restrictionFields("value.")))));
    }

    @Test
    @DisplayName("POST /api/internal/shop-gifts/restrictions/{userId}/lift : 제한 해제")
    void lift() throws Exception {
        when(restrictionService.lift("user-1", "소명 확인", 9L)).thenReturn(restriction(false));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/shop-gifts/restrictions/{userId}/lift",
                                        "user-1")
                                .header("X-Admin-Id", 9L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"소명 확인\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.active").value(false))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-shop-gift-restriction-lift",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description(
                                                "선물 제한 해제 (LUT-887, 내부 API) — 사유 필수. 자동 제한도"
                                                        + " 운영자가 푼다. 제한 중이 아니면 404 121017"),
                                pathParameters(parameterWithName("userId").description("유저 ID")),
                                requestHeaders(headerWithName("X-Admin-Id").description("운영자 ID")),
                                requestFields(fieldWithPath("reason").description("사유 (필수, 255자)")),
                                responseFields(
                                        concat(
                                                new FieldDescriptor[] {
                                                    fieldWithPath("code").description("응답 코드"),
                                                    fieldWithPath("message").description("응답 메시지"),
                                                    fieldWithPath("value").description("제한 상태")
                                                },
                                                restrictionFields("value.")))));
    }

    @Test
    @DisplayName("GET /api/internal/shop-gifts/restrictions/{userId}/logs : 제한·해제 이력")
    void logs() throws Exception {
        when(restrictionService.logs("user-1"))
                .thenReturn(
                        List.of(
                                new ShopGiftRestrictionLogResponse(
                                        2L,
                                        "user-1",
                                        ShopGiftRestrictionAction.LIFT,
                                        ShopGiftRestrictionSource.ADMIN,
                                        "소명 확인",
                                        9L,
                                        LocalDateTime.of(2026, 12, 2, 0, 0)),
                                new ShopGiftRestrictionLogResponse(
                                        1L,
                                        "user-1",
                                        ShopGiftRestrictionAction.RESTRICT,
                                        ShopGiftRestrictionSource.AUTO_REFUND,
                                        "선물 관련 환불 2건",
                                        null,
                                        LocalDateTime.of(2026, 12, 1, 0, 0))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                "/api/internal/shop-gifts/restrictions/{userId}/logs", "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value[0].action").value("LIFT"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-shop-gift-restriction-logs",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description("선물 제한·해제 이력 (LUT-887, 내부 API) — 최신 먼저"),
                                pathParameters(parameterWithName("userId").description("유저 ID")),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value[]").description("이력"),
                                        fieldWithPath("value[].id").description("이력 ID"),
                                        fieldWithPath("value[].user_id").description("유저 ID"),
                                        fieldWithPath("value[].action")
                                                .description("RESTRICT(제한) / LIFT(해제)"),
                                        fieldWithPath("value[].source")
                                                .description("AUTO_REFUND(자동) / ADMIN(운영자)"),
                                        fieldWithPath("value[].reason")
                                                .description("사유")
                                                .optional(),
                                        fieldWithPath("value[].admin_id")
                                                .description("운영자 ID (자동 제한은 null)")
                                                .optional(),
                                        fieldWithPath("value[].created_at")
                                                .description("시각 (UTC)"))));
    }

    @Test
    @DisplayName("거절: 이미 제한 중 409 121018 · 제한 중 아님 404 121017 · 사유 없음 400 · 운영자 헤더 없음 400")
    void rejections() throws Exception {
        when(restrictionService.restrict(any(), any(), any()))
                .thenThrow(new ShopGiftException(ShopGiftError.ALREADY_RESTRICTED));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/shop-gifts/restrictions")
                                .header("X-Admin-Id", 9L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"user_id\":\"user-1\",\"reason\":\"사유\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("121018"));

        when(restrictionService.lift(any(), any(), any()))
                .thenThrow(new ShopGiftException(ShopGiftError.RESTRICTION_NOT_ACTIVE));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/shop-gifts/restrictions/user-1/lift")
                                .header("X-Admin-Id", 9L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"사유\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121017"));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/shop-gifts/restrictions/user-1/lift")
                                .header("X-Admin-Id", 9L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/shop-gifts/restrictions")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"user_id\":\"user-1\",\"reason\":\"사유\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("조건 없이 부르면 기본 페이지(0, 20)로 조회한다")
    void searchDefaults() throws Exception {
        when(shopGiftAdminService.search(
                        isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), eq(0),
                        eq(20)))
                .thenReturn(new ShopGiftPageResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(RestDocumentationRequestBuilders.get("/api/internal/shop-gifts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.total_elements").value(0));
        verifyNoInteractions(restrictionService);
        when(restrictionService.list(isNull(), anyInt(), anyInt()))
                .thenReturn(new ShopGiftPageResponse<>(List.of(), 0, 20, 0, 0, true, true));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                "/api/internal/shop-gifts/restrictions"))
                .andExpect(status().isOk());
    }
}
