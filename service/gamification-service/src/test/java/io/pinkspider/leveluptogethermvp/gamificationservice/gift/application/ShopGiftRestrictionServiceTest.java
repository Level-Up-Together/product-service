package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestriction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestrictionLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionAction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftFundingRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-887: 선물 제한 규칙 — 환불 2건 이상 자동 제한, 운영자 제한·해제, 이력 행. */
@ExtendWith(MockitoExtension.class)
class ShopGiftRestrictionServiceTest {

    private static final String USER = "sender-1";

    @Mock private ShopGiftRestrictionRepository restrictionRepository;
    @Mock private ShopGiftRestrictionLogRepository restrictionLogRepository;
    @Mock private ShopGiftFundingRepository fundingRepository;

    @InjectMocks private ShopGiftRestrictionService service;

    private static ShopGiftRestriction row(String userId, boolean active) {
        ShopGiftRestriction restriction =
                ShopGiftRestriction.builder().userId(userId).active(false).build();
        if (active) {
            restriction.restrict(
                    ShopGiftRestrictionSource.AUTO_REFUND,
                    "선물 관련 환불 2건",
                    null,
                    LocalDateTime.of(2026, 12, 1, 0, 0));
        }
        return restriction;
    }

    private ShopGiftRestrictionLog savedLog() {
        ArgumentCaptor<ShopGiftRestrictionLog> captor =
                ArgumentCaptor.forClass(ShopGiftRestrictionLog.class);
        verify(restrictionLogRepository).save(captor.capture());
        return captor.getValue();
    }

    private void givenRefundCount(long count) {
        when(fundingRepository.countGiftFundingPurchases(USER, DiamondPurchaseStatus.REFUNDED))
                .thenReturn(count);
    }

    @Test
    @DisplayName("isRestricted 는 활성 제한 행이 있는지만 본다")
    void isRestricted() {
        when(restrictionRepository.existsByUserIdAndActiveTrue(USER)).thenReturn(true);
        when(restrictionRepository.existsByUserIdAndActiveTrue("other")).thenReturn(false);

        assertThat(service.isRestricted(USER)).isTrue();
        assertThat(service.isRestricted("other")).isFalse();
    }

    @Test
    @DisplayName("refundCount 는 그 유저의 선물에 쓰인 결제 건 중 환불된 것을 센다")
    void refundCount() {
        givenRefundCount(3L);

        assertThat(service.refundCount(USER)).isEqualTo(3L);
    }

    @Nested
    @DisplayName("자동 제한 — 선물 관련 환불 2건 이상")
    class AutoRestrict {

        @Test
        @DisplayName("환불 1건이면 제한하지 않는다 — 행도 만들지 않는다")
        void belowLimit() {
            givenRefundCount(1L);

            assertThat(service.restrictIfRefundLimitReached(USER)).isFalse();
            verifyNoInteractions(restrictionRepository, restrictionLogRepository);
        }

        @Test
        @DisplayName("환불 2건이면 제한한다 — 행이 없으면 만들고, 이력에 AUTO_REFUND 로 남긴다")
        void restrictsAtLimit() {
            ShopGiftRestriction created = row(USER, false);
            givenRefundCount(2L);
            when(restrictionRepository.findByUserId(USER))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(created));
            when(restrictionRepository.insertIfAbsent(USER)).thenReturn(1);

            assertThat(service.restrictIfRefundLimitReached(USER)).isTrue();

            assertThat(created.isActive()).isTrue();
            assertThat(created.getSource()).isEqualTo(ShopGiftRestrictionSource.AUTO_REFUND);
            assertThat(created.getReason()).isEqualTo("선물 관련 환불 2건");
            assertThat(created.getAdminId()).isNull();
            assertThat(created.getRestrictedAt()).isNotNull();
            assertThat(created.getLiftedAt()).isNull();
            ShopGiftRestrictionLog log = savedLog();
            assertThat(log.getUserId()).isEqualTo(USER);
            assertThat(log.getAction()).isEqualTo(ShopGiftRestrictionAction.RESTRICT);
            assertThat(log.getSource()).isEqualTo(ShopGiftRestrictionSource.AUTO_REFUND);
            assertThat(log.getReason()).isEqualTo("선물 관련 환불 2건");
            assertThat(log.getAdminId()).isNull();
        }

        @Test
        @DisplayName("이미 제한 중이면 그대로 둔다 — 이력도 더하지 않는다")
        void alreadyActive() {
            ShopGiftRestriction active = row(USER, true);
            LocalDateTime restrictedAt = active.getRestrictedAt();
            givenRefundCount(3L);
            when(restrictionRepository.findByUserId(USER)).thenReturn(Optional.of(active));

            assertThat(service.restrictIfRefundLimitReached(USER)).isFalse();
            assertThat(active.getRestrictedAt()).isEqualTo(restrictedAt);
            verify(restrictionRepository, never()).insertIfAbsent(any());
            verifyNoInteractions(restrictionLogRepository);
        }

        @Test
        @DisplayName("운영자가 풀어 준 뒤 환불이 또 생기면 다시 제한한다")
        void restrictsAgainAfterLift() {
            ShopGiftRestriction lifted = row(USER, true);
            lifted.lift("소명 확인", 9L, LocalDateTime.of(2026, 12, 2, 0, 0));
            givenRefundCount(3L);
            when(restrictionRepository.findByUserId(USER)).thenReturn(Optional.of(lifted));

            assertThat(service.restrictIfRefundLimitReached(USER)).isTrue();
            assertThat(lifted.isActive()).isTrue();
            assertThat(lifted.getReason()).isEqualTo("선물 관련 환불 3건");
            assertThat(lifted.getLiftedAt()).isNull();
            assertThat(lifted.getAdminId()).isNull();
        }

        @Test
        @DisplayName("행을 만들었는데도 다시 읽히지 않으면 예외 — 조용히 넘어가지 않는다")
        void rowMissingAfterInsert() {
            givenRefundCount(2L);
            when(restrictionRepository.findByUserId(USER)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.restrictIfRefundLimitReached(USER))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("운영자 제한·해제")
    class Admin {

        @Test
        @DisplayName("수동 제한 — 사유·운영자를 남기고 이력에 ADMIN 으로 기록한다 (행이 없으면 만든다)")
        void restrictByAdmin() {
            ShopGiftRestriction created = row(USER, false);
            when(restrictionRepository.findByUserId(USER))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(created));

            ShopGiftRestriction result = service.restrictByAdmin(USER, "어뷰징 의심", 9L);

            assertThat(result).isSameAs(created);
            assertThat(result.isActive()).isTrue();
            assertThat(result.getSource()).isEqualTo(ShopGiftRestrictionSource.ADMIN);
            assertThat(result.getReason()).isEqualTo("어뷰징 의심");
            assertThat(result.getAdminId()).isEqualTo(9L);
            assertThat(result.getRestrictedAt()).isNotNull();
            verify(restrictionRepository).insertIfAbsent(USER);
            ShopGiftRestrictionLog log = savedLog();
            assertThat(log.getAction()).isEqualTo(ShopGiftRestrictionAction.RESTRICT);
            assertThat(log.getSource()).isEqualTo(ShopGiftRestrictionSource.ADMIN);
            assertThat(log.getReason()).isEqualTo("어뷰징 의심");
            assertThat(log.getAdminId()).isEqualTo(9L);
        }

        @Test
        @DisplayName("이미 제한 중이면 121018 (409) — 이력을 더하지 않는다")
        void restrictAlreadyActive() {
            when(restrictionRepository.findByUserId(USER)).thenReturn(Optional.of(row(USER, true)));

            assertThatThrownBy(() -> service.restrictByAdmin(USER, "사유", 9L))
                    .isInstanceOfSatisfying(
                            ShopGiftException.class,
                            e -> {
                                assertThat(e.getError())
                                        .isEqualTo(ShopGiftError.ALREADY_RESTRICTED);
                                assertThat(e.getStatus().value()).isEqualTo(409);
                            });
            verifyNoInteractions(restrictionLogRepository);
        }

        @Test
        @DisplayName("해제 — 자동 제한도 운영자가 푼다. 어떤 제한이었는지는 남기고 사유·운영자·해제 시각을 기록한다")
        void liftByAdmin() {
            ShopGiftRestriction active = row(USER, true);
            when(restrictionRepository.findByUserId(USER)).thenReturn(Optional.of(active));

            ShopGiftRestriction result = service.liftByAdmin(USER, "소명 확인", 9L);

            assertThat(result.isActive()).isFalse();
            assertThat(result.getSource()).isEqualTo(ShopGiftRestrictionSource.AUTO_REFUND);
            assertThat(result.getReason()).isEqualTo("소명 확인");
            assertThat(result.getAdminId()).isEqualTo(9L);
            assertThat(result.getRestrictedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
            assertThat(result.getLiftedAt()).isNotNull();
            ShopGiftRestrictionLog log = savedLog();
            assertThat(log.getAction()).isEqualTo(ShopGiftRestrictionAction.LIFT);
            assertThat(log.getSource()).isEqualTo(ShopGiftRestrictionSource.ADMIN);
            assertThat(log.getReason()).isEqualTo("소명 확인");
            assertThat(log.getAdminId()).isEqualTo(9L);
        }

        @Test
        @DisplayName("제한 중이 아닌 유저(행 없음·이미 해제)를 해제하면 121017 (404)")
        void liftNotActive() {
            when(restrictionRepository.findByUserId("none")).thenReturn(Optional.empty());
            when(restrictionRepository.findByUserId(USER))
                    .thenReturn(Optional.of(row(USER, false)));

            for (String userId : List.of("none", USER)) {
                assertThatThrownBy(() -> service.liftByAdmin(userId, "사유", 9L))
                        .isInstanceOfSatisfying(
                                ShopGiftException.class,
                                e -> {
                                    assertThat(e.getError())
                                            .isEqualTo(ShopGiftError.RESTRICTION_NOT_ACTIVE);
                                    assertThat(e.getStatus().value()).isEqualTo(404);
                                });
            }
            verifyNoInteractions(restrictionLogRepository);
        }
    }
}
