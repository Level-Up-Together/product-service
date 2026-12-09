package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftOpenResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftReceivedResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** LUT-887: 선물 보내기(키 형식·낙관적 락 재시도)·받은 선물 조회·열기. */
@ExtendWith(MockitoExtension.class)
class ShopGiftServiceTest {

    private static final String SENDER = "sender-1";
    private static final String RECIPIENT = "recipient-1";
    private static final ShopGiftSendRequest REQUEST = new ShopGiftSendRequest(7L, RECIPIENT, null);
    private static final ShopGiftSendResponse RESPONSE =
            new ShopGiftSendResponse(501L, 7L, RECIPIENT, 30, 75, 5, 70);

    @Mock private ShopGiftTxService giftTxService;
    @Mock private ShopGiftRepository giftRepository;
    @Mock private ShopItemRepository shopItemRepository;
    @Mock private UserQueryFacade userQueryFacade;
    @Mock private UserMessageTranslator userMessageTranslator;

    @InjectMocks private ShopGiftService service;

    @Nested
    @DisplayName("send")
    class Send {

        @Test
        @DisplayName("키가 없거나 비어 있으면 멱등 처리 없이(null) 넘긴다")
        void noKey() {
            when(giftTxService.send(SENDER, REQUEST, null)).thenReturn(RESPONSE);

            assertThat(service.send(SENDER, REQUEST, null)).isSameAs(RESPONSE);
            assertThat(service.send(SENDER, REQUEST, "   ")).isSameAs(RESPONSE);
            verify(giftTxService, times(2)).send(SENDER, REQUEST, null);
        }

        @Test
        @DisplayName("영숫자·하이픈 8~64자 키는 앞뒤 공백을 떼고 넘긴다")
        void validKey() {
            String uuid = "2f1c9a7e-0b5d-4c3a-9e1f-6a7b8c9d0e1f";
            when(giftTxService.send(SENDER, REQUEST, uuid)).thenReturn(RESPONSE);

            assertThat(service.send(SENDER, REQUEST, " " + uuid + " ")).isSameAs(RESPONSE);
            assertThat(ShopGiftService.normalizeKey("abcd1234")).isEqualTo("abcd1234");
            assertThat(ShopGiftService.normalizeKey("a".repeat(64))).hasSize(64);
        }

        @Test
        @DisplayName("형식이 틀린 키는 121012 (400) — 처리로 넘어가지 않는다")
        void invalidKey() {
            for (String bad :
                    List.of(
                            "short",
                            "a".repeat(65),
                            "has space 1234",
                            "한글키1234567",
                            "semi;colon12")) {
                assertThatThrownBy(() -> service.send(SENDER, REQUEST, bad))
                        .as(bad)
                        .isInstanceOfSatisfying(
                                ShopGiftException.class,
                                e -> {
                                    assertThat(e.getError())
                                            .isEqualTo(ShopGiftError.INVALID_IDEMPOTENCY_KEY);
                                    assertThat(e.getStatus().value()).isEqualTo(400);
                                });
            }
            verifyNoInteractions(giftTxService);
        }

        @Test
        @DisplayName("다이아 낙관적 락 충돌은 처음부터 다시 돌려 성공시킨다")
        void retriesOnOptimisticLock() {
            when(giftTxService.send(SENDER, REQUEST, null))
                    .thenThrow(new ObjectOptimisticLockingFailureException("UserDiamond", 1L))
                    .thenThrow(new ObjectOptimisticLockingFailureException("UserDiamond", 1L))
                    .thenReturn(RESPONSE);

            assertThat(service.send(SENDER, REQUEST, null)).isSameAs(RESPONSE);
            verify(giftTxService, times(3)).send(SENDER, REQUEST, null);
        }

        @Test
        @DisplayName("세 번 다 충돌하면 예외를 그대로 올린다")
        void givesUpAfterMaxAttempts() {
            when(giftTxService.send(SENDER, REQUEST, null))
                    .thenThrow(new ObjectOptimisticLockingFailureException("UserDiamond", 1L));

            assertThatThrownBy(() -> service.send(SENDER, REQUEST, null))
                    .isInstanceOf(ObjectOptimisticLockingFailureException.class);
            verify(giftTxService, times(ShopGiftService.OPTIMISTIC_LOCK_MAX_ATTEMPTS))
                    .send(SENDER, REQUEST, null);
        }

        @Test
        @DisplayName("거절(ShopGiftException)은 다시 시도하지 않는다")
        void doesNotRetryRejection() {
            when(giftTxService.send(SENDER, REQUEST, null))
                    .thenThrow(new ShopGiftException(ShopGiftError.NOT_FRIEND));

            assertThatThrownBy(() -> service.send(SENDER, REQUEST, null))
                    .isInstanceOf(ShopGiftException.class);
            verify(giftTxService, times(1)).send(SENDER, REQUEST, null);
        }

        @Test
        @DisplayName("재시도 대기 중 인터럽트가 걸려도 플래그를 살리고 계속한다")
        void interruptedBackoff() {
            when(giftTxService.send(SENDER, REQUEST, null))
                    .thenThrow(new ObjectOptimisticLockingFailureException("UserDiamond", 1L))
                    .thenReturn(RESPONSE);

            Thread.currentThread().interrupt();
            try {
                assertThat(service.send(SENDER, REQUEST, null)).isSameAs(RESPONSE);
                assertThat(Thread.currentThread().isInterrupted()).isTrue();
            } finally {
                Thread.interrupted(); // 다른 테스트에 플래그가 새지 않게 지운다
            }
        }
    }

    @Nested
    @DisplayName("getUnopened")
    class GetUnopened {

        private ShopGift gift(Long id, String senderId, Long itemId, String message) {
            ShopGift gift = ShopGift.deliver(senderId, RECIPIENT, itemId, 30, message, null);
            setId(gift, id);
            gift.setCreatedAt(LocalDateTime.of(2026, 12, 2, 3, 0));
            return gift;
        }

        @Test
        @DisplayName("안 연 선물을 최대 20개 — 보낸 사람 닉네임·아이템 이름(4개 언어)·이미지를 채운다")
        void fillsSenderAndItem() {
            ShopItem item =
                    ShopItem.builder()
                            .name("별빛 날개")
                            .nameEn("Starlight Wings")
                            .nameJa("星の翼")
                            .nameZh("星の翼")
                            .nameAr("أجنحة")
                            .imageUrl("https://cdn/items/7.png")
                            .itemType(ShopItemType.BASIC)
                            .rarity(TitleRarity.RARE)
                            .price(30)
                            .isActive(true)
                            .build();
            setId(item, 7L);
            when(giftRepository.findUnopened(
                            RECIPIENT, ShopGiftStatus.DELIVERED, PageRequest.of(0, 20)))
                    .thenReturn(
                            List.of(gift(2L, SENDER, 7L, "축하해"), gift(1L, "gone-user", 99L, null)));
            when(shopItemRepository.findAllById(any())).thenReturn(List.of(item));
            when(userQueryFacade.getUserProfiles(List.of(SENDER, "gone-user")))
                    .thenReturn(
                            Map.of(
                                    SENDER,
                                    new UserProfileInfo(
                                            SENDER, "보낸이", null, 3, null, null, null, "KR")));

            // LUT-939: 메시지가 있는 선물만 묶어 번역한다
            TranslationInfo translated = TranslationInfo.translated("Congrats", "ko", "en");
            when(userMessageTranslator.translate(ContentType.GIFT_MESSAGE, Map.of(2L, "축하해"), "en"))
                    .thenReturn(Map.of(2L, translated));

            List<ShopGiftReceivedResponse> result = service.getUnopened(RECIPIENT, "en");

            assertThat(result).hasSize(2);
            ShopGiftReceivedResponse first = result.get(0);
            assertThat(first.giftId()).isEqualTo(2L);
            assertThat(first.senderUserId()).isEqualTo(SENDER);
            assertThat(first.senderNickname()).isEqualTo("보낸이");
            assertThat(first.senderCountryCode()).isEqualTo("KR"); // LUT-905
            assertThat(result.get(1).senderCountryCode()).isNull(); // 없는 보낸 사람
            assertThat(first.itemId()).isEqualTo(7L);
            assertThat(first.itemName()).isEqualTo("별빛 날개");
            assertThat(first.itemNameEn()).isEqualTo("Starlight Wings");
            assertThat(first.itemNameJa()).isEqualTo("星の翼");
            assertThat(first.itemNameAr()).isEqualTo("أجنحة");
            assertThat(first.itemImageUrl()).isEqualTo("https://cdn/items/7.png");
            assertThat(first.itemType()).isEqualTo(ShopItemType.BASIC);
            assertThat(first.itemRarity()).isEqualTo(TitleRarity.RARE);
            assertThat(first.message()).isEqualTo("축하해");
            assertThat(first.translation()).isEqualTo(translated);
            assertThat(result.get(1).translation()).isNull();
            assertThat(first.createdAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 3, 0));

            // 프로필이 없는 보낸 사람·지워진 아이템은 null 로 내려간다(목록은 그대로)
            ShopGiftReceivedResponse second = result.get(1);
            assertThat(second.senderNickname()).isNull();
            assertThat(second.itemId()).isEqualTo(99L);
            assertThat(second.itemName()).isNull();
            assertThat(second.itemImageUrl()).isNull();
            assertThat(second.message()).isNull();
        }

        @Test
        @DisplayName("안 연 선물이 없으면 빈 목록 — 아이템·프로필을 읽지 않는다")
        void empty() {
            when(giftRepository.findUnopened(eq(RECIPIENT), eq(ShopGiftStatus.DELIVERED), any()))
                    .thenReturn(List.of());

            assertThat(service.getUnopened(RECIPIENT, null)).isEmpty();
            verifyNoInteractions(shopItemRepository, userQueryFacade, userMessageTranslator);
        }
    }

    @Nested
    @DisplayName("open")
    class Open {

        @Test
        @DisplayName("받는 사람이 열면 연 시각을 남긴다 — 다시 열어도 처음 시각 그대로")
        void opensOnce() {
            ShopGift gift = ShopGift.deliver(SENDER, RECIPIENT, 7L, 30, null, null);
            setId(gift, 501L);
            when(giftRepository.findById(501L)).thenReturn(Optional.of(gift));

            ShopGiftOpenResponse first = service.open(RECIPIENT, 501L);
            ShopGiftOpenResponse second = service.open(RECIPIENT, 501L);

            assertThat(first.giftId()).isEqualTo(501L);
            assertThat(first.openedAt()).isNotNull();
            assertThat(second.openedAt()).isEqualTo(first.openedAt());
        }

        @Test
        @DisplayName("받는 사람이 아니거나 없는 선물이면 121014 (404)")
        void notRecipient() {
            ShopGift gift = ShopGift.deliver(SENDER, RECIPIENT, 7L, 30, null, null);
            setId(gift, 501L);
            when(giftRepository.findById(501L)).thenReturn(Optional.of(gift));
            when(giftRepository.findById(999L)).thenReturn(Optional.empty());

            for (Runnable call :
                    List.<Runnable>of(
                            () -> service.open(SENDER, 501L),
                            () -> service.open(RECIPIENT, 999L))) {
                assertThatThrownBy(call::run)
                        .isInstanceOfSatisfying(
                                ShopGiftException.class,
                                e -> {
                                    assertThat(e.getError())
                                            .isEqualTo(ShopGiftError.GIFT_NOT_FOUND);
                                    assertThat(e.getStatus().value()).isEqualTo(404);
                                });
            }
            assertThat(gift.getOpenedAt()).isNull();
        }
    }
}
