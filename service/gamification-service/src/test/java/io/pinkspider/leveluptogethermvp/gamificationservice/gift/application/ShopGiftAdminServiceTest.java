package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftAdminResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRevokeReason;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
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
import org.springframework.data.jpa.domain.Specification;

/** LUT-887: 어드민 선물 내역 — 검색 조건 조립·닉네임/아이템/회수 결제 건 채우기. */
@ExtendWith(MockitoExtension.class)
class ShopGiftAdminServiceTest {

    @Mock private ShopGiftRepository giftRepository;
    @Mock private ShopItemRepository shopItemRepository;
    @Mock private DiamondBundlePurchaseRepository purchaseRepository;
    @Mock private UserQueryFacade userQueryFacade;

    @InjectMocks private ShopGiftAdminService service;

    private static UserProfileInfo profile(String userId, String nickname) {
        return new UserProfileInfo(userId, nickname, null, 1, null, null, null);
    }

    @Test
    @DisplayName("내역 — 보낸 사람·받는 사람 닉네임, 아이템 이름, 회수를 일으킨 결제 건 정보를 채운다. 최신 먼저")
    @SuppressWarnings("unchecked")
    void search_fillsRows() {
        ShopGift delivered = ShopGift.deliver("s1", "r1", 7L, 30, "축하해", null);
        setId(delivered, 2L);
        ShopGift revoked = ShopGift.deliver("s1", "r2", 8L, 50, null, null);
        setId(revoked, 1L);
        revoked.revokeByRefund(11L, LocalDateTime.of(2026, 12, 2, 1, 0));

        ShopItem item =
                ShopItem.builder()
                        .name("별빛 날개")
                        .itemType(ShopItemType.BASIC)
                        .rarity(TitleRarity.RARE)
                        .price(30)
                        .isActive(true)
                        .build();
        setId(item, 7L);
        DiamondBundlePurchase purchase =
                DiamondBundlePurchase.builder()
                        .userId("s1")
                        .bundleId(1L)
                        .platform("ios")
                        .storeProductId("diamond_box_1")
                        .storeTransactionId("2000001")
                        .diamondCount(100)
                        .status(DiamondPurchaseStatus.REFUNDED)
                        .refundedAt(LocalDateTime.of(2026, 12, 2, 0, 59))
                        .build();
        setId(purchase, 11L);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(giftRepository.findAll(any(Specification.class), pageable.capture()))
                .thenAnswer(
                        inv -> new PageImpl<>(List.of(delivered, revoked), inv.getArgument(1), 2));
        when(userQueryFacade.getUserProfiles(List.of("s1", "r1", "r2")))
                .thenReturn(Map.of("s1", profile("s1", "보낸이"), "r1", profile("r1", "받는이")));
        when(shopItemRepository.findAllById(any())).thenReturn(List.of(item));
        when(purchaseRepository.findAllById(any())).thenReturn(List.of(purchase));

        ShopGiftPageResponse<ShopGiftAdminResponse> page =
                service.search(null, null, null, null, null, null, null, 0, 20);

        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(pageable.getValue().getSort())
                .isEqualTo(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

        ShopGiftAdminResponse first = page.content().get(0);
        assertThat(first.giftId()).isEqualTo(2L);
        assertThat(first.senderId()).isEqualTo("s1");
        assertThat(first.senderNickname()).isEqualTo("보낸이");
        assertThat(first.recipientId()).isEqualTo("r1");
        assertThat(first.recipientNickname()).isEqualTo("받는이");
        assertThat(first.itemId()).isEqualTo(7L);
        assertThat(first.itemName()).isEqualTo("별빛 날개");
        assertThat(first.pricePink()).isEqualTo(30);
        assertThat(first.message()).isEqualTo("축하해");
        assertThat(first.status()).isEqualTo(ShopGiftStatus.DELIVERED);
        assertThat(first.revokedPurchaseId()).isNull();
        assertThat(first.platform()).isNull();
        assertThat(first.storeTransactionId()).isNull();
        assertThat(first.refundedAt()).isNull();

        ShopGiftAdminResponse second = page.content().get(1);
        assertThat(second.recipientNickname()).isNull(); // 프로필이 없는 유저
        assertThat(second.itemName()).isNull(); // 지워진 아이템
        assertThat(second.status()).isEqualTo(ShopGiftStatus.REVOKED);
        assertThat(second.revokeReason()).isEqualTo(ShopGiftRevokeReason.REFUND);
        assertThat(second.revokedAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 1, 0));
        assertThat(second.revokedPurchaseId()).isEqualTo(11L);
        assertThat(second.platform()).isEqualTo("ios");
        assertThat(second.storeTransactionId()).isEqualTo("2000001");
        assertThat(second.refundedAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 0, 59));
    }

    @Test
    @DisplayName("닉네임에 맞는 유저가 없으면 조회하지 않고 빈 페이지")
    @SuppressWarnings("unchecked")
    void search_nicknameNoMatch() {
        when(userQueryFacade.findUserIdsByNicknameContaining("없는닉")).thenReturn(List.of());

        ShopGiftPageResponse<ShopGiftAdminResponse> page =
                service.search(null, null, null, " 없는닉 ", null, null, null, 0, 20);

        assertThat(page.content()).isEmpty();
        assertThat(page.totalElements()).isZero();
        verify(giftRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @DisplayName("결과가 없으면 닉네임·아이템·결제 건을 읽지 않는다. 페이지·크기는 범위 안으로 맞춘다")
    @SuppressWarnings("unchecked")
    void search_emptyResult() {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(giftRepository.findAll(any(Specification.class), pageable.capture()))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(1), 0));
        when(userQueryFacade.findUserIdsByNicknameContaining("보낸")).thenReturn(List.of("s1"));

        // from > to 로 넘어와도 바꿔서 처리한다
        ShopGiftPageResponse<ShopGiftAdminResponse> page =
                service.search(
                        " u1 ",
                        "",
                        null,
                        "보낸",
                        ShopGiftStatus.REVOKED,
                        LocalDate.of(2026, 12, 5),
                        LocalDate.of(2026, 12, 1),
                        -3,
                        9_999);

        assertThat(page.content()).isEmpty();
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(ShopGiftAdminService.MAX_PAGE_SIZE);
        verify(userQueryFacade, never()).getUserProfiles(any());
        verifyNoInteractions(shopItemRepository, purchaseRepository);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    @DisplayName("검색 조건: 넘긴 것만 AND — 유저는 보낸 사람 OR 받는 사람, 기간은 KST 날짜를 UTC 로")
    void specification() {
        Root root = mock(Root.class);
        CriteriaQuery query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path path = mock(Path.class);
        Predicate predicate = mock(Predicate.class);
        when(root.get(anyString())).thenReturn(path);
        when(path.in(any(Collection.class))).thenReturn(predicate);
        when(cb.equal(any(Expression.class), any(Object.class))).thenReturn(predicate);
        when(cb.or(any(Expression.class), any(Expression.class))).thenReturn(predicate);
        when(cb.greaterThanOrEqualTo(any(Expression.class), any(LocalDateTime.class)))
                .thenReturn(predicate);
        when(cb.lessThan(any(Expression.class), any(LocalDateTime.class))).thenReturn(predicate);
        when(cb.and(any(Predicate[].class))).thenReturn(predicate);

        Specification<ShopGift> full =
                ShopGiftAdminService.specification(
                        "u1",
                        "s1",
                        "r1",
                        List.of("n1", "n2"),
                        ShopGiftStatus.REVOKED,
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 2));
        assertThat(full.toPredicate(root, query, cb)).isSameAs(predicate);

        // 유저 조건은 보낸 사람 OR 받는 사람 — 같은 값으로 두 번 비교한다
        verify(cb, times(2)).equal(path, "u1");
        verify(cb).equal(path, "s1");
        verify(cb).equal(path, "r1");
        verify(cb).equal(path, ShopGiftStatus.REVOKED);
        // KST 12/1 0시 = UTC 11/30 15시, KST 12/2 끝 = UTC 12/2 15시 직전
        verify(cb).greaterThanOrEqualTo(path, LocalDateTime.of(2026, 11, 30, 15, 0));
        verify(cb).lessThan(path, LocalDateTime.of(2026, 12, 2, 15, 0));
        ArgumentCaptor<Predicate[]> all = ArgumentCaptor.forClass(Predicate[].class);
        verify(cb).and(all.capture());
        assertThat(all.getValue()).hasSize(7);

        CriteriaBuilder none = mock(CriteriaBuilder.class);
        when(none.and(any(Predicate[].class))).thenReturn(predicate);
        ShopGiftAdminService.specification(null, null, null, null, null, null, null)
                .toPredicate(root, query, none);
        ArgumentCaptor<Predicate[]> empty = ArgumentCaptor.forClass(Predicate[].class);
        verify(none).and(empty.capture());
        assertThat(empty.getValue()).isEmpty();
        verifyNoInteractions(query);
    }
}
