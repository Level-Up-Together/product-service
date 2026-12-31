package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse.GrantedPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPurchaseKind;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarPurchaseHistoryService — 아바타 구매 이력")
class AvatarPurchaseHistoryServiceTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 30, 4, 12, 33);

    @Mock private AvatarPurchaseRepository purchaseRepository;
    @Mock private UserAvatarPartRepository userAvatarPartRepository;
    @Mock private AvatarPartRepository partRepository;
    @Mock private AvatarBundleRepository bundleRepository;
    @Mock private UserQueryFacade userQueryFacade;

    private final AvatarStatsExcludedUsers excludedUsers = new AvatarStatsExcludedUsers();
    private AvatarPurchaseHistoryService service;

    private final AvatarPart hoodie =
            AvatarTestParts.part(
                    31L, AvatarSlot.TOP, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ON_SALE, 0);
    private final AvatarPart sneakers =
            AvatarTestParts.part(
                    44L, AvatarSlot.SHOES, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ENDED, 0);

    @BeforeEach
    void setUp() {
        service =
                new AvatarPurchaseHistoryService(
                        purchaseRepository,
                        userAvatarPartRepository,
                        partRepository,
                        bundleRepository,
                        excludedUsers,
                        userQueryFacade);
        lenient()
                .when(partRepository.findAllById(anyIterable()))
                .thenReturn(List.of(hoodie, sneakers));
        lenient().when(bundleRepository.findAllById(anyIterable())).thenReturn(List.of());
    }

    private static AvatarPurchase partPurchase(
            long id, String userId, long partId, int blue, int pink) {
        AvatarPurchase purchase = AvatarPurchase.beginPart(userId, partId, blue + pink, null);
        purchase.settle(blue, pink);
        ReflectionTestUtils.setField(purchase, "id", id);
        ReflectionTestUtils.setField(purchase, "createdAt", AT);
        return purchase;
    }

    private static AvatarPurchase bundlePurchase(
            long id, String userId, long bundleId, int blue, int pink) {
        AvatarPurchase purchase = AvatarPurchase.beginBundle(userId, bundleId, blue + pink, null);
        purchase.settle(blue, pink);
        ReflectionTestUtils.setField(purchase, "id", id);
        ReflectionTestUtils.setField(purchase, "createdAt", AT);
        return purchase;
    }

    private static AvatarBundle bundle(long id, String name) {
        AvatarBundle bundle =
                AvatarBundle.draft(
                        new AvatarPartTexts(
                                name, null, null, null, null, null, null, null, null, null),
                        80,
                        0);
        TestReflectionUtils.setId(bundle, id);
        return bundle;
    }

    private static UserProfileInfo profile(String userId, String nickname) {
        return new UserProfileInfo(userId, nickname, null, 3, null, null, null);
    }

    private void found(AvatarPurchase... purchases) {
        when(purchaseRepository.searchHistory(any(), any(), any(), any(), any(), any()))
                .thenAnswer(
                        invocation ->
                                new PageImpl<>(
                                        List.of(purchases),
                                        invocation.getArgument(5),
                                        purchases.length));
    }

    @Test
    @DisplayName("낱개·묶음 구매를 한 줄씩 — 산 것의 한국어 이름, 그 구매로 받은 부위, 닉네임, 통계 제외 여부")
    void mapsPurchases() {
        excludedUsers.setExcludedUserIds(Set.of("team-1"));
        found(bundlePurchase(812L, "u-123", 4L, 10, 40), partPurchase(811L, "team-1", 31L, 30, 0));
        when(userAvatarPartRepository.findGrantedByPurchaseIds(List.of(812L, 811L)))
                .thenReturn(
                        List.of(
                                new Object[] {811L, 31L},
                                new Object[] {812L, 31L},
                                new Object[] {812L, 44L}));
        when(bundleRepository.findAllById(anyIterable()))
                .thenReturn(List.of(bundle(4L, "봄 나들이 한 벌")));
        when(userQueryFacade.getUserProfiles(List.of("u-123", "team-1")))
                .thenReturn(Map.of("u-123", profile("u-123", "달리는곰")));

        AvatarPurchaseHistoryPageResponse result =
                service.search(null, null, null, null, null, 0, 20);

        assertThat(result.content())
                .containsExactly(
                        new AvatarPurchaseHistoryResponse(
                                812L,
                                "u-123",
                                "달리는곰",
                                false,
                                AvatarPurchaseKind.BUNDLE,
                                null,
                                4L,
                                "봄 나들이 한 벌",
                                50,
                                10,
                                40,
                                List.of(
                                        new GrantedPart(31L, AvatarSlot.TOP, "부위31"),
                                        new GrantedPart(44L, AvatarSlot.SHOES, "부위44")),
                                AT),
                        // 프로필을 못 읽은 유저는 닉네임이 null, 통계 제외 유저는 표시만 한다
                        new AvatarPurchaseHistoryResponse(
                                811L,
                                "team-1",
                                null,
                                true,
                                AvatarPurchaseKind.PART,
                                31L,
                                null,
                                "부위31",
                                30,
                                30,
                                0,
                                List.of(new GrantedPart(31L, AvatarSlot.TOP, "부위31")),
                                AT));
        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(20);
        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.totalPages()).isEqualTo(1);
        assertThat(result.first()).isTrue();
        assertThat(result.last()).isTrue();
    }

    @Test
    @DisplayName("거르기 값과 기간(UTC 구간)을 그대로 넘긴다 — 빈 유저 ID 는 없는 것으로, 쪽 크기는 1~100, 쪽 번호는 0 이상")
    void passesFilters() {
        found();

        service.search(
                "  u-1 ", 31L, 4L, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 1), -1, 500);

        verify(purchaseRepository)
                .searchHistory(
                        "u-1",
                        31L,
                        4L,
                        LocalDateTime.of(2026, 11, 30, 15, 0),
                        LocalDateTime.of(2026, 12, 3, 15, 0),
                        PageRequest.of(0, 100));

        service.search(" ", null, null, null, null, 2, 0);

        verify(purchaseRepository)
                .searchHistory(
                        isNull(),
                        isNull(),
                        isNull(),
                        org.mockito.ArgumentMatchers.eq(AvatarStatsPeriod.ALL_START),
                        org.mockito.ArgumentMatchers.eq(AvatarStatsPeriod.ALL_END),
                        org.mockito.ArgumentMatchers.eq(PageRequest.of(2, 20)));
        // 결과가 없으면 이름·닉네임을 읽지 않는다
        verifyNoInteractions(
                userAvatarPartRepository, partRepository, bundleRepository, userQueryFacade);
    }

    @Test
    @DisplayName("기간을 한쪽만 주면 400 — 아무것도 읽지 않는다")
    void incompletePeriod() {
        assertThatThrownBy(
                        () ->
                                service.search(
                                        null, null, null, LocalDate.of(2026, 12, 1), null, 0, 20))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e ->
                                assertThat(e.getError())
                                        .isEqualTo(AvatarError.STATS_PERIOD_INCOMPLETE));

        verifyNoInteractions(purchaseRepository);
    }

    @Test
    @DisplayName("닉네임을 읽다 실패해도(또는 아무것도 못 받아도) 목록은 응답한다 — 닉네임만 null")
    void nicknameFailureIsTolerated() {
        found(partPurchase(811L, "u-1", 31L, 30, 0));
        when(userAvatarPartRepository.findGrantedByPurchaseIds(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[] {811L, 31L}));
        when(userQueryFacade.getUserProfiles(anyList()))
                .thenThrow(new IllegalStateException("user db down"))
                .thenReturn(null);

        assertThat(service.search(null, null, null, null, null, 0, 20).content())
                .singleElement()
                .satisfies(row -> assertThat(row.nickname()).isNull());
        assertThat(service.search(null, null, null, null, null, 0, 20).content())
                .singleElement()
                .satisfies(row -> assertThat(row.nickname()).isNull());
    }

    @Test
    @DisplayName("구매 기록을 가리키는 보유 행이 없는 낱개 구매는 산 부위를 받은 부위로 본다. 행을 못 찾은 부위·묶음은 이름 없이 싣는다")
    void fallbacks() {
        found(
                partPurchase(1L, "u-1", 31L, 30, 0),
                partPurchase(2L, "u-1", 777L, 30, 0),
                bundlePurchase(3L, "u-1", 9L, 50, 0));
        when(userAvatarPartRepository.findGrantedByPurchaseIds(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[] {2L, 777L}));
        when(userQueryFacade.getUserProfiles(anyList())).thenReturn(Map.of());

        List<AvatarPurchaseHistoryResponse> rows =
                service.search(null, null, null, null, null, 0, 20).content();

        // 보유 행이 없다 → 산 부위 하나
        assertThat(rows.get(0).grantedParts())
                .containsExactly(new GrantedPart(31L, AvatarSlot.TOP, "부위31"));
        // 부위 행을 못 찾았다
        assertThat(rows.get(1).itemName()).isNull();
        assertThat(rows.get(1).grantedParts()).containsExactly(new GrantedPart(777L, null, null));
        // 묶음 행을 못 찾았고 받은 부위 기록도 없다
        assertThat(rows.get(2).kind()).isEqualTo(AvatarPurchaseKind.BUNDLE);
        assertThat(rows.get(2).itemName()).isNull();
        assertThat(rows.get(2).grantedParts()).isEmpty();
    }
}
