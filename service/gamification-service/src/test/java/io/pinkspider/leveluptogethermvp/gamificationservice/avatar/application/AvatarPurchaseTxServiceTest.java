package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.part;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.unisex;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.event.AvatarPartPurchasedEvent;
import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondSpendResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondBalanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarPurchaseTxService — 아바타 부위 구매")
class AvatarPurchaseTxServiceTest {

    private static final String USER = "user-1";
    private static final long PART = 31L;
    private static final String KEY = "0f8fad5b-d9cb-469f-a165-70867728950e";

    @Mock private AvatarPartRepository partRepository;
    @Mock private AvatarPurchaseRepository purchaseRepository;
    @Mock private UserAvatarPartRepository userAvatarPartRepository;
    @Mock private DiamondService diamondService;
    @Mock private UserExperienceService userExperienceService;
    @Mock private ApplicationEventPublisher eventPublisher;
    private AvatarPurchaseTxService service;

    @BeforeEach
    void setUp() {
        service =
                new AvatarPurchaseTxService(
                        partRepository,
                        purchaseRepository,
                        userAvatarPartRepository,
                        diamondService,
                        userExperienceService,
                        eventPublisher);
        lenient()
                .when(purchaseRepository.saveAndFlush(any(AvatarPurchase.class)))
                .thenAnswer(
                        invocation -> {
                            AvatarPurchase purchase = invocation.getArgument(0);
                            TestReflectionUtils.setId(purchase, 700L);
                            return purchase;
                        });
    }

    /** 판매 중인 다이아 구매 부위(가격 30, 필요한 레벨 5)를 저장소에 둔다 */
    private AvatarPart onSale() {
        AvatarPart part =
                part(
                        PART,
                        AvatarSlot.TOP,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        unisex(AvatarLayerPosition.TOP));
        part.changeAcquire(AvatarAcquireType.PURCHASE, 30, 5, null);
        when(partRepository.findById(PART)).thenReturn(Optional.of(part));
        return part;
    }

    private void level(int level) {
        when(userExperienceService.getUserLevel(USER)).thenReturn(level);
    }

    private void balance(int blue, int pink) {
        when(diamondService.getBalances(USER))
                .thenReturn(UserDiamondBalanceResponse.of(blue, pink));
    }

    private AvatarException rejected(AvatarError error, String key) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(() -> service.purchasePart(USER, PART, key))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    /** 차감 전에 거절됐다 — 구매 기록·차감·보유 행·알림이 없다 */
    private void nothingWritten() {
        verify(purchaseRepository, never()).saveAndFlush(any());
        verify(diamondService, never()).spendForAvatar(anyString(), anyInt(), any(), anyString());
        verify(userAvatarPartRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Nested
    @DisplayName("구매")
    class Success {

        @Test
        @DisplayName("구매 기록 → 블루 먼저 차감(원장) → 낸 양 적기 → 보유 행 → 알림 이벤트 순서로 쓴다")
        void purchase() {
            onSale();
            level(5);
            balance(10, 35);
            when(diamondService.spendForAvatar(USER, 30, 700L, "부위31"))
                    .thenReturn(new DiamondSpendResult(10, 20, 0, 15));

            AvatarPurchaseResponse response = service.purchasePart(USER, PART, KEY);

            assertThat(response)
                    .isEqualTo(
                            new AvatarPurchaseResponse(PART, 30, 10, 20, new Balance(0, 15, 15)));
            InOrder order =
                    inOrder(
                            purchaseRepository,
                            diamondService,
                            userAvatarPartRepository,
                            eventPublisher);
            ArgumentCaptor<AvatarPurchase> purchase = ArgumentCaptor.forClass(AvatarPurchase.class);
            order.verify(purchaseRepository).saveAndFlush(purchase.capture());
            order.verify(diamondService).spendForAvatar(USER, 30, 700L, "부위31");
            ArgumentCaptor<UserAvatarPart> owned = ArgumentCaptor.forClass(UserAvatarPart.class);
            order.verify(userAvatarPartRepository).saveAndFlush(owned.capture());
            ArgumentCaptor<AvatarPartPurchasedEvent> event =
                    ArgumentCaptor.forClass(AvatarPartPurchasedEvent.class);
            order.verify(eventPublisher).publishEvent(event.capture());

            // 구매 기록 — 블루·핑크에서 나간 양은 차감 결과로 적는다
            assertThat(purchase.getValue().getUserId()).isEqualTo(USER);
            assertThat(purchase.getValue().getPartId()).isEqualTo(PART);
            assertThat(purchase.getValue().getBundleId()).isNull();
            assertThat(purchase.getValue().getPrice()).isEqualTo(30);
            assertThat(purchase.getValue().getBlueSpent()).isEqualTo(10);
            assertThat(purchase.getValue().getPinkSpent()).isEqualTo(20);
            assertThat(purchase.getValue().getIdempotencyKey()).isEqualTo(KEY);
            assertThat(purchase.getValue().getCreatedAt()).isNotNull();
            // 보유 행 — 구매로 얻었고 낸 값을 남긴다
            assertThat(owned.getValue().getUserId()).isEqualTo(USER);
            assertThat(owned.getValue().getPartId()).isEqualTo(PART);
            assertThat(owned.getValue().getAcquireSource()).isEqualTo(AvatarAcquireSource.PURCHASE);
            assertThat(owned.getValue().getPaidPrice()).isEqualTo(30);
            assertThat(owned.getValue().getAcquiredAt()).isNotNull();
            // 알림 이벤트 — 구매 기록 ID 와 5개 언어 이름
            assertThat(event.getValue().userId()).isEqualTo(USER);
            assertThat(event.getValue().purchaseId()).isEqualTo(700L);
            assertThat(event.getValue().partId()).isEqualTo(PART);
            assertThat(event.getValue().itemName()).isEqualTo("부위31");
            assertThat(event.getValue().itemNameEn()).isEqualTo("Part 31");
            assertThat(event.getValue().itemNameAr()).isEqualTo("جزء 31");
            assertThat(event.getValue().itemNameJa()).isEqualTo("パーツ31");
            assertThat(event.getValue().itemNameZh()).isEqualTo("部件31");
        }

        @Test
        @DisplayName("키 없이 사면 저장된 구매를 찾지 않고 키 없는 구매 기록을 남긴다 · 필요한 레벨이 없으면 레벨 1 도 산다")
        void withoutKey() {
            AvatarPart part = onSale();
            part.changeAcquire(AvatarAcquireType.PURCHASE, 30, null, null);
            level(1);
            balance(30, 0);
            when(diamondService.spendForAvatar(USER, 30, 700L, "부위31"))
                    .thenReturn(new DiamondSpendResult(30, 0, 0, 0));

            AvatarPurchaseResponse response = service.purchasePart(USER, PART, null);

            assertThat(response.blueSpent()).isEqualTo(30);
            assertThat(response.pinkSpent()).isZero();
            assertThat(response.balance()).isEqualTo(new Balance(0, 0, 0));
            verify(purchaseRepository, never()).findByUserIdAndIdempotencyKey(any(), any());
            ArgumentCaptor<AvatarPurchase> purchase = ArgumentCaptor.forClass(AvatarPurchase.class);
            verify(purchaseRepository).saveAndFlush(purchase.capture());
            assertThat(purchase.getValue().getIdempotencyKey()).isNull();
        }
    }

    @Nested
    @DisplayName("같은 키의 재요청")
    class Replay {

        private AvatarPurchase stored(Long partId) {
            AvatarPurchase stored = AvatarPurchase.beginPart(USER, partId, 30, KEY);
            stored.settle(10, 20);
            TestReflectionUtils.setId(stored, 650L);
            when(purchaseRepository.findByUserIdAndIdempotencyKey(USER, KEY))
                    .thenReturn(Optional.of(stored));
            return stored;
        }

        @Test
        @DisplayName("저장된 구매로 응답한다 — 차감·지급·알림이 없고 잔액은 지금 값이다. 부위·레벨·보유를 다시 보지 않는다")
        void replay() {
            stored(PART);
            balance(3, 15);

            AvatarPurchaseResponse response = service.purchasePart(USER, PART, KEY);

            assertThat(response)
                    .isEqualTo(
                            new AvatarPurchaseResponse(PART, 30, 10, 20, new Balance(3, 15, 18)));
            nothingWritten();
            verifyNoInteractions(partRepository, userAvatarPartRepository, userExperienceService);
        }

        @Test
        @DisplayName("다른 부위를 살 때 쓴 키를 다시 쓰면 400 121150 — 저장된 구매를 이 부위의 결과로 돌려주지 않는다")
        void keyOfAnotherPart() {
            stored(99L);

            rejected(AvatarError.SHOP_KEY_INVALID, KEY);

            nothingWritten();
            verify(diamondService, never()).getBalances(anyString());
        }

        @Test
        @DisplayName("부위를 산 키가 아니면(부위 ID 없는 구매 기록) 400 121150")
        void keyOfNonPartPurchase() {
            stored(null);

            rejected(AvatarError.SHOP_KEY_INVALID, KEY);

            nothingWritten();
        }
    }

    @Nested
    @DisplayName("거절 — 모두 차감 전이고, 먼저 걸리는 사유가 나간다")
    class Rejections {

        @BeforeEach
        void noStoredPurchase() {
            lenient()
                    .when(purchaseRepository.findByUserIdAndIdempotencyKey(USER, KEY))
                    .thenReturn(Optional.empty());
        }

        @Test
        @DisplayName("없는 부위 404 121152 — 보유·레벨·잔액을 보기도 전에 거절한다")
        void notFound() {
            when(partRepository.findById(PART)).thenReturn(Optional.empty());

            rejected(AvatarError.SHOP_PART_NOT_FOUND, KEY);

            nothingWritten();
            verifyNoInteractions(userAvatarPartRepository, userExperienceService, diamondService);
        }

        @Test
        @DisplayName("판매가 끝난 부위 400 121153 · 기본 제공 부위 400 121154")
        void notForSale() {
            AvatarPart ended = onSale();
            ended.changeSaleStatus(AvatarSaleStatus.ENDED);
            rejected(AvatarError.SHOP_NOT_ON_SALE, KEY);

            when(partRepository.findById(PART))
                    .thenReturn(
                            Optional.of(
                                    defaultPart(
                                            PART,
                                            AvatarSlot.TOP,
                                            0,
                                            unisex(AvatarLayerPosition.TOP))));
            rejected(AvatarError.SHOP_NOT_PURCHASABLE, KEY);

            nothingWritten();
            verifyNoInteractions(userAvatarPartRepository, userExperienceService, diamondService);
        }

        @Test
        @DisplayName("이미 가졌으면 409 121155 — 레벨이 모자라고 다이아가 없어도 이 사유가 먼저다")
        void alreadyOwned() {
            onSale();
            when(userAvatarPartRepository.existsByUserIdAndPartId(USER, PART)).thenReturn(true);

            AvatarException e = rejected(AvatarError.SHOP_ALREADY_OWNED, KEY);

            assertThat(e.getDetail()).isEqualTo(Map.of("owned", true));
            nothingWritten();
            verifyNoInteractions(userExperienceService, diamondService);
        }

        @Test
        @DisplayName("레벨이 모자라면 403 121156 — 다이아가 없어도 이 사유가 먼저다")
        void levelLocked() {
            onSale();
            level(3);

            AvatarException e = rejected(AvatarError.SHOP_LEVEL_LOCKED, KEY);

            assertThat(e.getDetail()).isEqualTo(Map.of("required_level", 5, "level", 3));
            nothingWritten();
            verifyNoInteractions(diamondService);
        }

        @Test
        @DisplayName("블루 + 핑크가 가격보다 적으면 400 121157")
        void insufficient() {
            onSale();
            level(9);
            balance(8, 10);

            AvatarException e = rejected(AvatarError.SHOP_INSUFFICIENT_DIAMONDS, KEY);

            assertThat(e.getDetail()).isEqualTo(Map.of("shortage", 12, "price", 30, "balance", 18));
            nothingWritten();
        }
    }

    @Nested
    @DisplayName("쓰는 중의 실패 — 예외로 트랜잭션 전체를 되돌린다")
    class WriteFailures {

        @BeforeEach
        void ready() {
            onSale();
            level(5);
            balance(10, 35);
        }

        @Test
        @DisplayName("같은 키의 요청이 동시에 처리 중이면(구매 기록 유니크 위반) 409 121151 — value.in_progress")
        void inProgress() {
            when(purchaseRepository.findByUserIdAndIdempotencyKey(USER, KEY))
                    .thenReturn(Optional.empty());
            when(purchaseRepository.saveAndFlush(any(AvatarPurchase.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_avatar_purchase_user_key"));

            AvatarException e = rejected(AvatarError.SHOP_IN_PROGRESS, KEY);

            assertThat(e.getStatus().value()).isEqualTo(409);
            assertThat(e.getDetail()).isEqualTo(Map.of("in_progress", true));
            verify(diamondService, never())
                    .spendForAvatar(anyString(), anyInt(), any(), anyString());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("키 없는 요청의 구매 기록 저장이 실패하면 그 오류를 그대로 낸다(처리 중으로 바꾸지 않는다)")
        void purchaseRowFailsWithoutKey() {
            when(purchaseRepository.saveAndFlush(any(AvatarPurchase.class)))
                    .thenThrow(new DataIntegrityViolationException("other"));

            assertThatThrownBy(() -> service.purchasePart(USER, PART, null))
                    .isInstanceOf(DataIntegrityViolationException.class);
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("확인과 차감 사이에 잔액이 줄었으면 400 121157")
        void balanceDroppedBeforeSpend() {
            when(diamondService.spendForAvatar(USER, 30, 700L, "부위31"))
                    .thenThrow(new IllegalStateException("다이아 잔액이 부족합니다."));

            AvatarException e = rejected(AvatarError.SHOP_INSUFFICIENT_DIAMONDS, null);

            assertThat(e.getDetail().get("price")).isEqualTo(30);
            verify(userAvatarPartRepository, never()).saveAndFlush(any());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("확인과 지급 사이에 같은 부위를 갖게 됐으면(보유 행 유니크 위반) 409 121155 — 알림을 내지 않는다")
        void ownedMeanwhile() {
            when(diamondService.spendForAvatar(USER, 30, 700L, "부위31"))
                    .thenReturn(new DiamondSpendResult(10, 20, 0, 15));
            when(userAvatarPartRepository.saveAndFlush(any(UserAvatarPart.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_user_avatar_part"));

            AvatarException e = rejected(AvatarError.SHOP_ALREADY_OWNED, null);

            assertThat(e.getStatus().value()).isEqualTo(409);
            assertThat(e.getDetail()).isEqualTo(Map.of("owned", true));
            verifyNoInteractions(eventPublisher);
        }
    }
}
