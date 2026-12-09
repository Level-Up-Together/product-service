package io.pinkspider.leveluptogethermvp.gamificationservice.gift.api;

import static org.mockito.ArgumentMatchers.any;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftOpenResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftReceivedResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = ShopGiftController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@ActiveProfiles("test")
@DisplayName("ShopGiftController 테스트 (LUT-887)")
class ShopGiftControllerTest {

    private static final String USER_ID = "sender-1";
    private static final String KEY = "2f1c9a7e-0b5d-4c3a-9e1f-6a7b8c9d0e1f";
    private static final String BODY =
            "{\"item_id\":7,\"recipient_user_id\":\"recipient-1\",\"message\":\"생일 축하해\"}";

    private static final String REJECT_CODES =
            "거절(본문은 code·message): 121001 친구 아님(403) · 121002 차단 관계(403, 문구는 121001 과 같다) · 121003"
                    + " 받는 사람이 이미 보유(409) · 121004 보내는 사람에게 잠긴 아이템(403) · 121005 받는 사람이 아직 받을 수"
                    + " 없는 아이템(403) · 121006 핑크 다이아 부족(400) · 121007 선물 제한 계정(403) · 121008 메시지"
                    + " 금칙어(400) · 121009 메시지 40자 초과(400) · 121010 자기 자신(400) · 121011 받는 사람"
                    + " 없음(404) · 121012 Idempotency-Key 형식 오류(400) · 121013 같은 키 요청 처리 중(409) ·"
                    + " 121015 판매 중이 아닌 아이템(404) · 121019 환불된 결제의 핑크 다이아(403 — 이 선물의 핑크가"
                    + " 이미 환불된 결제 건에서 나온다. 그 핑크는 본인 구매에만 쓸 수 있다)";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ShopGiftService shopGiftService;

    @Test
    @DisplayName("POST /api/v1/shop/gifts : 친구에게 아이템 선물 — 핑크 다이아만 차감")
    void send() throws Exception {
        when(shopGiftService.send(
                        eq(USER_ID),
                        eq(new ShopGiftSendRequest(7L, "recipient-1", "생일 축하해")),
                        eq(KEY)))
                .thenReturn(new ShopGiftSendResponse(501L, 7L, "recipient-1", 30, 75, 5, 70));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/shop/gifts")
                                .with(user(USER_ID))
                                .header("Idempotency-Key", KEY)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.gift_id").value(501))
                .andExpect(jsonPath("$.value.pink_spent").value(30))
                .andExpect(jsonPath("$.value.pink_balance").value(70))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "shop-gift-send",
                                ResourceSnippetParameters.builder()
                                        .tag("Shop")
                                        .description(
                                                "상점 아이템 선물하기 (LUT-887, 로그인 필요) — 수락된 친구에게만, 핑크"
                                                        + " 다이아만 차감(블루는 쓰지 않는다), 가격은 상점 표시가. 모든"
                                                        + " 확인을 차감 전에 끝낸다. 같은 Idempotency-Key 재요청은"
                                                        + " 차감·지급 없이 저장된 선물로 같은 응답(잔액은 지금 값). "
                                                        + REJECT_CODES),
                                requestHeaders(
                                        headerWithName("Idempotency-Key")
                                                .description(
                                                        "선택 — 영숫자·하이픈 8~64자(UUID 권장). 같은 보낸 사람·같은"
                                                                + " 키는 한 번만 처리한다")
                                                .optional()),
                                requestFields(
                                        fieldWithPath("item_id")
                                                .type(JsonFieldType.NUMBER)
                                                .description("선물할 상점 아이템 ID"),
                                        fieldWithPath("recipient_user_id")
                                                .type(JsonFieldType.STRING)
                                                .description("받는 사람 유저 ID (수락된 친구)"),
                                        fieldWithPath("message")
                                                .type(JsonFieldType.STRING)
                                                .description(
                                                        "한 줄 메시지 (선택, 40자) — 금칙어는 탑 채팅과 같은 규칙으로"
                                                                + " 가려 저장하거나 거절한다")
                                                .optional()),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value").description("선물 결과"),
                                        fieldWithPath("value.gift_id").description("선물 ID"),
                                        fieldWithPath("value.item_id").description("선물한 상점 아이템 ID"),
                                        fieldWithPath("value.recipient_user_id")
                                                .description("받는 사람 유저 ID"),
                                        fieldWithPath("value.pink_spent")
                                                .description("이 선물로 차감한 핑크 다이아"),
                                        fieldWithPath("value.balance")
                                                .description("보낸 사람의 남은 다이아 합계 (블루+핑크)"),
                                        fieldWithPath("value.blue_balance")
                                                .description("남은 블루 다이아 (선물로는 줄지 않는다)"),
                                        fieldWithPath("value.pink_balance")
                                                .description("남은 핑크 다이아"))));
    }

    @Test
    @DisplayName("Idempotency-Key 헤더와 메시지는 없어도 된다")
    void sendWithoutKeyAndMessage() throws Exception {
        when(shopGiftService.send(
                        eq(USER_ID),
                        eq(new ShopGiftSendRequest(7L, "recipient-1", null)),
                        isNull()))
                .thenReturn(new ShopGiftSendResponse(502L, 7L, "recipient-1", 30, 45, 5, 40));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/shop/gifts")
                                .with(user(USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"item_id\":7,\"recipient_user_id\":\"recipient-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.gift_id").value(502));
    }

    @ParameterizedTest(name = "거절 {0} → 예외가 가진 상태 코드와 code 로 응답한다")
    @EnumSource(
            value = ShopGiftError.class,
            names = {
                "NOT_FRIEND",
                "BLOCKED",
                "RECIPIENT_ALREADY_OWNS",
                "SENDER_LOCKED",
                "RECIPIENT_LOCKED",
                "INSUFFICIENT_PINK",
                "SENDER_RESTRICTED",
                "MESSAGE_PROFANITY",
                "MESSAGE_TOO_LONG",
                "SELF_GIFT",
                "USER_NOT_FOUND",
                "INVALID_IDEMPOTENCY_KEY",
                "IN_PROGRESS",
                "ITEM_NOT_AVAILABLE",
                "REFUNDED_PINK"
            })
    void sendRejected(ShopGiftError error) throws Exception {
        when(shopGiftService.send(eq(USER_ID), any(), any()))
                .thenThrow(new ShopGiftException(error));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/shop/gifts")
                                .with(user(USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().is(error.status().value()))
                .andExpect(jsonPath("$.code").value(error.code()))
                // 플랫폼 500 이 아니라 선물 전용 어드바이스가 응답했다 — 메시지 키(또는 현지화 문구)가 실린다
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("item_id·recipient_user_id 가 없으면 400 — 서비스를 부르지 않는다")
    void sendInvalidBody() throws Exception {
        for (String body :
                List.of(
                        "{\"recipient_user_id\":\"recipient-1\"}",
                        "{\"item_id\":7}",
                        "{\"item_id\":7,\"recipient_user_id\":\"  \"}")) {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post("/api/v1/shop/gifts")
                                    .with(user(USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(shopGiftService);
    }

    @Test
    @DisplayName("GET /api/v1/shop/gifts/received/unopened : 받았고 아직 열지 않은 선물")
    void unopened() throws Exception {
        when(shopGiftService.getUnopened(eq(USER_ID), any()))
                .thenReturn(
                        List.of(
                                new ShopGiftReceivedResponse(
                                        501L,
                                        "friend-1",
                                        "루미",
                                        7L,
                                        "별빛 날개",
                                        "Starlight Wings",
                                        "星の翼",
                                        null,
                                        "أجنحة",
                                        "https://images.level-up-together.com/shop-items/7.png",
                                        ShopItemType.BASIC,
                                        TitleRarity.RARE,
                                        "생일 축하해",
                                        LocalDateTime.of(2026, 12, 2, 3, 0),
                                        null,
                                        // LUT-939: 받는 사람 언어로 번역한 메시지
                                        TranslationInfo.translated("Happy birthday", "ko", "en"))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/shop/gifts/received/unopened")
                                .with(user(USER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value[0].gift_id").value(501))
                .andExpect(jsonPath("$.value[0].sender_nickname").value("루미"))
                .andExpect(jsonPath("$.value[0].item_name_ja").value("星の翼"))
                .andExpect(jsonPath("$.value[0].translation.content").value("Happy birthday"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "shop-gift-unopened",
                                ResourceSnippetParameters.builder()
                                        .tag("Shop")
                                        .description(
                                                "받은 선물 중 아직 열지 않은 것 (LUT-887, 로그인 필요) — 최신 먼저"
                                                        + " 최대 20개. 회수된 선물은 빠진다. 아이템 이름은 4개 언어를"
                                                        + " 그대로 내려 화면이 고른다"),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value[]").description("안 연 선물 목록"),
                                        fieldWithPath("value[].gift_id").description("선물 ID"),
                                        fieldWithPath("value[].sender_user_id")
                                                .description("보낸 사람 유저 ID"),
                                        fieldWithPath("value[].sender_nickname")
                                                .description("보낸 사람 닉네임")
                                                .optional(),
                                        fieldWithPath("value[].sender_country_code")
                                                .type(JsonFieldType.STRING)
                                                .description(
                                                        "LUT-905: 보낸 사람 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO"
                                                                + " alpha-2, 아니면 null")
                                                .optional(),
                                        fieldWithPath("value[].item_id").description("상점 아이템 ID"),
                                        fieldWithPath("value[].item_name")
                                                .description("아이템명 (기본·한국어, 아이템이 지워졌으면 null)")
                                                .optional(),
                                        fieldWithPath("value[].item_name_en")
                                                .description("아이템명 (영어)")
                                                .optional(),
                                        fieldWithPath("value[].item_name_ja")
                                                .description("아이템명 (일본어)")
                                                .optional(),
                                        fieldWithPath("value[].item_name_zh")
                                                .type(JsonFieldType.STRING)
                                                .description("아이템명 (중국어(간체))")
                                                .optional(),
                                        fieldWithPath("value[].item_name_ar")
                                                .description("아이템명 (아랍어)")
                                                .optional(),
                                        fieldWithPath("value[].item_image_url")
                                                .description("아이템 이미지 URL")
                                                .optional(),
                                        fieldWithPath("value[].item_type")
                                                .description("아이템 타입 (BASIC|FULL|HEAD|EFFECT|ETC)")
                                                .optional(),
                                        fieldWithPath("value[].item_rarity")
                                                .description(
                                                        "희귀도 (COMMON, UNCOMMON, RARE, EPIC,"
                                                                + " LEGENDARY, MYTHIC)")
                                                .optional(),
                                        fieldWithPath("value[].message")
                                                .description("한 줄 메시지 (금칙어를 가린 뒤 문장, 없으면 null)")
                                                .optional(),
                                        fieldWithPath("value[].created_at")
                                                .description("선물한 시각 (UTC)"),
                                        fieldWithPath("value[].translation")
                                                .type(JsonFieldType.OBJECT)
                                                .description(
                                                        "LUT-939: 메시지 번역 (피드와 같은 모양, 제목 없음) —"
                                                                + " 메시지가 없거나 번역이 꺼져 있으면 없음")
                                                .optional(),
                                        fieldWithPath("value[].translation.content")
                                                .type(JsonFieldType.STRING)
                                                .description("번역문 (번역했을 때만)")
                                                .optional(),
                                        fieldWithPath("value[].translation.source_locale")
                                                .type(JsonFieldType.STRING)
                                                .description("원문 언어 (모르면 없음)")
                                                .optional(),
                                        fieldWithPath("value[].translation.target_locale")
                                                .type(JsonFieldType.STRING)
                                                .description(
                                                        "번역한 언어 — X-Content-Language 가 있으면 그 언어,"
                                                                + " 없으면 Accept-Language (번역했을 때만)")
                                                .optional(),
                                        fieldWithPath("value[].translation.is_translated")
                                                .type(JsonFieldType.BOOLEAN)
                                                .description("번역했는가 — 같은 언어·글자 2개 미만이면 false")
                                                .optional())));
    }

    @Test
    @DisplayName("POST /api/v1/shop/gifts/{giftId}/open : 선물 상자 열기")
    void open() throws Exception {
        when(shopGiftService.open(USER_ID, 501L))
                .thenReturn(new ShopGiftOpenResponse(501L, LocalDateTime.of(2026, 12, 2, 3, 5)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/shop/gifts/{giftId}/open", 501L)
                                .with(user(USER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.gift_id").value(501))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "shop-gift-open",
                                ResourceSnippetParameters.builder()
                                        .tag("Shop")
                                        .description(
                                                "선물 상자 열기 (LUT-887, 로그인 필요) — 받는 사람만. 여러 번 불러도"
                                                        + " 처음 연 시각 그대로. 받는 사람이 아니거나 없는 선물은 404"
                                                        + " 121014"),
                                pathParameters(parameterWithName("giftId").description("선물 ID")),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value").description("열기 결과"),
                                        fieldWithPath("value.gift_id").description("선물 ID"),
                                        fieldWithPath("value.opened_at")
                                                .description("처음 연 시각 (UTC)"))));
    }

    @Test
    @DisplayName("받는 사람이 아니면 404 121014")
    void openNotFound() throws Exception {
        when(shopGiftService.open(USER_ID, 999L))
                .thenThrow(new ShopGiftException(ShopGiftError.GIFT_NOT_FOUND));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/shop/gifts/999/open")
                                .with(user(USER_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121014"));
    }
}
