package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarPurchaseService — 키 형식 확인과 낙관적 락 재시도")
class AvatarPurchaseServiceTest {

    private static final String USER = "user-1";
    private static final String KEY = "0f8fad5b-d9cb-469f-a165-70867728950e";
    private static final AvatarPurchaseResponse DONE =
            new AvatarPurchaseResponse(31L, 30, 10, 20, new Balance(0, 15, 15));

    @Mock private AvatarPurchaseTxService purchaseTxService;
    @InjectMocks private AvatarPurchaseService service;

    @AfterEach
    void clearInterrupt() {
        // 끼어들기 테스트가 남긴 표시를 다음 테스트로 넘기지 않는다
        Thread.interrupted();
    }

    private static ObjectOptimisticLockingFailureException conflict() {
        return new ObjectOptimisticLockingFailureException("UserDiamond", USER);
    }

    @Test
    @DisplayName("키는 앞뒤 공백을 떼어 넘기고, 헤더가 없으면 null 로 넘긴다")
    void passesNormalizedKey() {
        when(purchaseTxService.purchasePart(USER, 31L, KEY)).thenReturn(DONE);
        when(purchaseTxService.purchasePart(USER, 31L, null)).thenReturn(DONE);

        assertThat(service.purchasePart(USER, 31L, "  " + KEY + " ")).isSameAs(DONE);
        assertThat(service.purchasePart(USER, 31L, null)).isSameAs(DONE);
        assertThat(service.purchasePart(USER, 31L, " ")).isSameAs(DONE);

        verify(purchaseTxService).purchasePart(USER, 31L, KEY);
        verify(purchaseTxService, times(2)).purchasePart(USER, 31L, null);
    }

    @Test
    @DisplayName("키 형식이 틀리면 트랜잭션을 열기도 전에 400 121150")
    void invalidKey() {
        assertThatThrownBy(() -> service.purchasePart(USER, 31L, "short"))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> assertThat(e.getError()).isEqualTo(AvatarError.SHOP_KEY_INVALID));

        verifyNoInteractions(purchaseTxService);
    }

    @Test
    @DisplayName("다이아 낙관적 락이 충돌하면 처음부터 다시 돌린다 — 세 번째에 성공")
    void retriesOnConflict() {
        when(purchaseTxService.purchasePart(USER, 31L, KEY))
                .thenThrow(conflict())
                .thenThrow(conflict())
                .thenReturn(DONE);

        assertThat(service.purchasePart(USER, 31L, KEY)).isSameAs(DONE);

        verify(purchaseTxService, times(3)).purchasePart(USER, 31L, KEY);
    }

    @Test
    @DisplayName("처음 시도를 포함해 세 번 모두 충돌하면 그 오류를 낸다")
    void givesUpAfterThreeAttempts() {
        when(purchaseTxService.purchasePart(USER, 31L, null)).thenThrow(conflict());

        assertThatThrownBy(() -> service.purchasePart(USER, 31L, null))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        verify(purchaseTxService, times(AvatarPurchaseService.MAX_ATTEMPTS))
                .purchasePart(USER, 31L, null);
    }

    @Test
    @DisplayName("다시 돌린 시도가 거절되면 그 거절이 나간다 — 그사이 갖게 된 부위는 이미 보유")
    void retryCanEndInRejection() {
        when(purchaseTxService.purchasePart(USER, 31L, null))
                .thenThrow(conflict())
                .thenThrow(AvatarShopRule.alreadyOwned());

        assertThatThrownBy(() -> service.purchasePart(USER, 31L, null))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> assertThat(e.getError()).isEqualTo(AvatarError.SHOP_ALREADY_OWNED));

        verify(purchaseTxService, times(2)).purchasePart(USER, 31L, null);
    }

    @Test
    @DisplayName("기다리는 중에 스레드가 끼어들어도 다시 시도하고, 끼어든 표시는 남긴다")
    void keepsInterruptFlag() {
        when(purchaseTxService.purchasePart(USER, 31L, null))
                .thenThrow(conflict())
                .thenReturn(DONE);
        Thread.currentThread().interrupt();

        assertThat(service.purchasePart(USER, 31L, null)).isSameAs(DONE);

        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    // ---------- 묶음 ----------

    private static final AvatarBundlePurchaseResponse BUNDLE_DONE =
            new AvatarBundlePurchaseResponse(4L, List.of(44L), 50, 10, 40, new Balance(0, 15, 15));

    private static AvatarPurchaseConflictException overlap() {
        return new AvatarPurchaseConflictException(
                new IllegalStateException("uk_user_avatar_part"));
    }

    @Test
    @DisplayName("묶음 — 키를 다듬어 넘기고, 형식이 틀리면 트랜잭션을 열기 전에 400 121150")
    void bundleKey() {
        when(purchaseTxService.purchaseBundle(USER, 4L, KEY)).thenReturn(BUNDLE_DONE);

        assertThat(service.purchaseBundle(USER, 4L, " " + KEY)).isSameAs(BUNDLE_DONE);
        assertThatThrownBy(() -> service.purchaseBundle(USER, 4L, "bad key"))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> assertThat(e.getError()).isEqualTo(AvatarError.SHOP_KEY_INVALID));

        verify(purchaseTxService, times(1)).purchaseBundle(USER, 4L, KEY);
    }

    @Test
    @DisplayName("묶음 — 그 안의 낱개 구매와 겹치면 처음부터 다시 돌린다(다이아 낙관적 락 충돌도 같다)")
    void bundleRetriesOnOverlap() {
        when(purchaseTxService.purchaseBundle(USER, 4L, null))
                .thenThrow(overlap())
                .thenThrow(conflict())
                .thenReturn(BUNDLE_DONE);

        assertThat(service.purchaseBundle(USER, 4L, null)).isSameAs(BUNDLE_DONE);

        verify(purchaseTxService, times(3)).purchaseBundle(USER, 4L, null);
    }

    @Test
    @DisplayName("묶음 — 세 번 모두 다른 구매와 겹치면 오류가 아니라 처리 중 409 121151 로 답한다")
    void bundleOverlapExhausted() {
        when(purchaseTxService.purchaseBundle(USER, 4L, null)).thenThrow(overlap());

        assertThatThrownBy(() -> service.purchaseBundle(USER, 4L, null))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(AvatarError.SHOP_IN_PROGRESS);
                            assertThat(e.getStatus().value()).isEqualTo(409);
                            assertThat(e.getDetail()).isEqualTo(Map.of("in_progress", true));
                        });

        verify(purchaseTxService, times(AvatarPurchaseService.MAX_ATTEMPTS))
                .purchaseBundle(USER, 4L, null);
    }
}
