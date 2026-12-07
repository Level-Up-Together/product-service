package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionLogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestriction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestrictionLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionAction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftFundingRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** LUT-887: 어드민 선물 제한 — 유저 존재 확인·닉네임·환불 건수를 붙인 응답, 목록·이력. */
@ExtendWith(MockitoExtension.class)
class ShopGiftRestrictionAdminServiceTest {

    private static final String USER = "sender-1";

    @Mock private ShopGiftRestrictionService restrictionService;
    @Mock private ShopGiftRestrictionRepository restrictionRepository;
    @Mock private ShopGiftRestrictionLogRepository restrictionLogRepository;
    @Mock private ShopGiftFundingRepository fundingRepository;
    @Mock private UserQueryFacade userQueryFacade;

    @InjectMocks private ShopGiftRestrictionAdminService service;

    private static ShopGiftRestriction row(String userId, boolean active) {
        ShopGiftRestriction restriction =
                ShopGiftRestriction.builder().userId(userId).active(false).build();
        restriction.restrict(
                ShopGiftRestrictionSource.ADMIN, "어뷰징 의심", 9L, LocalDateTime.of(2026, 12, 1, 0, 0));
        if (!active) {
            restriction.lift("소명 확인", 9L, LocalDateTime.of(2026, 12, 2, 0, 0));
        }
        return restriction;
    }

    @Test
    @DisplayName("수동 제한 — 유저가 있으면 제한하고 닉네임·환불 건수를 붙여 응답한다")
    void restrict() {
        when(userQueryFacade.userExistsById(USER)).thenReturn(true);
        when(restrictionService.restrictByAdmin(USER, "어뷰징 의심", 9L)).thenReturn(row(USER, true));
        when(userQueryFacade.findUserNickname(USER)).thenReturn("보낸이");
        when(restrictionService.refundCount(USER)).thenReturn(1L);

        ShopGiftRestrictionResponse response = service.restrict(USER, "어뷰징 의심", 9L);

        assertThat(response.userId()).isEqualTo(USER);
        assertThat(response.nickname()).isEqualTo("보낸이");
        assertThat(response.active()).isTrue();
        assertThat(response.source()).isEqualTo(ShopGiftRestrictionSource.ADMIN);
        assertThat(response.reason()).isEqualTo("어뷰징 의심");
        assertThat(response.adminId()).isEqualTo(9L);
        assertThat(response.restrictedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
        assertThat(response.liftedAt()).isNull();
        assertThat(response.refundCount()).isEqualTo(1L);
    }

    @Test
    @DisplayName("없는 유저는 121011 (404) — 제한 행을 만들지 않는다")
    void restrictUnknownUser() {
        when(userQueryFacade.userExistsById("ghost")).thenReturn(false);

        assertThatThrownBy(() -> service.restrict("ghost", "사유", 9L))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(ShopGiftError.USER_NOT_FOUND);
                            assertThat(e.getStatus().value()).isEqualTo(404);
                        });
        verifyNoInteractions(restrictionService);
    }

    @Test
    @DisplayName("해제 — 해제된 상태에 닉네임·환불 건수를 붙여 응답한다")
    void lift() {
        when(restrictionService.liftByAdmin(USER, "소명 확인", 9L)).thenReturn(row(USER, false));
        when(userQueryFacade.findUserNickname(USER)).thenReturn("보낸이");
        when(restrictionService.refundCount(USER)).thenReturn(2L);

        ShopGiftRestrictionResponse response = service.lift(USER, "소명 확인", 9L);

        assertThat(response.active()).isFalse();
        assertThat(response.reason()).isEqualTo("소명 확인");
        assertThat(response.liftedAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 0, 0));
        assertThat(response.refundCount()).isEqualTo(2L);
    }

    @Test
    @DisplayName("목록 — 닉네임과 선물 관련 환불 건수를 채운다. active 가 없으면 전부, 제한한 시각 최신 먼저")
    void list() {
        ShopGiftRestriction a = row("u-a", true);
        ShopGiftRestriction b = row("u-b", false);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(restrictionRepository.findAll(pageable.capture()))
                .thenAnswer(inv -> new PageImpl<>(List.of(a, b), inv.getArgument(0), 2));
        when(userQueryFacade.getUserProfiles(List.of("u-a", "u-b")))
                .thenReturn(
                        Map.of("u-a", new UserProfileInfo("u-a", "에이", null, 1, null, null, null)));
        when(fundingRepository.countGiftFundingPurchasesBySender(
                        List.of("u-a", "u-b"), DiamondPurchaseStatus.REFUNDED))
                .thenReturn(List.<Object[]>of(new Object[] {"u-a", 2L}));

        ShopGiftPageResponse<ShopGiftRestrictionResponse> page = service.list(null, -1, 0);

        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.page()).isZero();
        assertThat(page.size()).isEqualTo(ShopGiftAdminService.DEFAULT_PAGE_SIZE);
        assertThat(page.content())
                .extracting(
                        ShopGiftRestrictionResponse::userId,
                        ShopGiftRestrictionResponse::nickname,
                        ShopGiftRestrictionResponse::active,
                        ShopGiftRestrictionResponse::refundCount)
                .containsExactly(tuple("u-a", "에이", true, 2L), tuple("u-b", null, false, 0L));
        assertThat(pageable.getValue().getSort())
                .isEqualTo(Sort.by(Sort.Order.desc("restrictedAt"), Sort.Order.desc("id")));
    }

    @Test
    @DisplayName("active 를 주면 그 상태만, 결과가 없으면 닉네임·건수 조회를 하지 않는다")
    void listByActiveEmpty() {
        when(restrictionRepository.findByActive(anyBoolean(), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(1), 0));

        ShopGiftPageResponse<ShopGiftRestrictionResponse> page = service.list(true, 2, 500);

        assertThat(page.content()).isEmpty();
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.size()).isEqualTo(ShopGiftAdminService.MAX_PAGE_SIZE);
        verify(restrictionRepository).findByActive(true, pageableOf(2));
        verify(restrictionRepository, never()).findAll(any(Pageable.class));
        verify(userQueryFacade, never()).getUserProfiles(anyList());
        verify(fundingRepository, never()).countGiftFundingPurchasesBySender(any(), any());
    }

    private static Pageable pageableOf(int page) {
        return org.springframework.data.domain.PageRequest.of(
                page,
                ShopGiftAdminService.MAX_PAGE_SIZE,
                Sort.by(Sort.Order.desc("restrictedAt"), Sort.Order.desc("id")));
    }

    @Test
    @DisplayName("이력 — 최신 먼저")
    void logs() {
        ShopGiftRestrictionLog lift =
                ShopGiftRestrictionLog.of(
                        USER,
                        ShopGiftRestrictionAction.LIFT,
                        ShopGiftRestrictionSource.ADMIN,
                        "소명 확인",
                        9L);
        setId(lift, 2L);
        ShopGiftRestrictionLog restrict =
                ShopGiftRestrictionLog.of(
                        USER,
                        ShopGiftRestrictionAction.RESTRICT,
                        ShopGiftRestrictionSource.AUTO_REFUND,
                        "선물 관련 환불 2건",
                        null);
        setId(restrict, 1L);
        when(restrictionLogRepository.findByUserIdOrderByIdDesc(USER))
                .thenReturn(List.of(lift, restrict));

        List<ShopGiftRestrictionLogResponse> logs = service.logs(USER);

        assertThat(logs)
                .extracting(
                        ShopGiftRestrictionLogResponse::id,
                        ShopGiftRestrictionLogResponse::userId,
                        ShopGiftRestrictionLogResponse::action,
                        ShopGiftRestrictionLogResponse::source,
                        ShopGiftRestrictionLogResponse::reason,
                        ShopGiftRestrictionLogResponse::adminId)
                .containsExactly(
                        tuple(
                                2L,
                                USER,
                                ShopGiftRestrictionAction.LIFT,
                                ShopGiftRestrictionSource.ADMIN,
                                "소명 확인",
                                9L),
                        tuple(
                                1L,
                                USER,
                                ShopGiftRestrictionAction.RESTRICT,
                                ShopGiftRestrictionSource.AUTO_REFUND,
                                "선물 관련 환불 2건",
                                null));
    }
}
