package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse.PartStat;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Daily;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Totals;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.MessageSource;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarStatsService — 아바타 통계(요약·아이템별)")
class AvatarStatsServiceTest {

    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DEC_2 = LocalDate.of(2026, 12, 2);
    private static final LocalDate DEC_3 = LocalDate.of(2026, 12, 3);

    /** 2026-12-02(KST)가 시작하는 순간(UTC) */
    private static final LocalDateTime DEC_2_START = LocalDateTime.of(2026, 12, 1, 15, 0);

    private static final LocalDateTime START = LocalDateTime.of(2026, 11, 30, 15, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 12, 3, 15, 0);

    @Mock private AvatarPurchaseRepository purchaseRepository;
    @Mock private UserAvatarPartRepository userAvatarPartRepository;
    @Mock private UserAvatarRepository userAvatarRepository;
    @Mock private AvatarPartRepository partRepository;
    @Mock private AvatarTestPinkCalculator testPinkCalculator;
    @Mock private MessageSource messageSource;

    private final AvatarStatsExcludedUsers excludedUsers = new AvatarStatsExcludedUsers();
    private AvatarStatsService service;

    @BeforeEach
    void setUp() {
        service =
                new AvatarStatsService(
                        purchaseRepository,
                        userAvatarPartRepository,
                        userAvatarRepository,
                        partRepository,
                        excludedUsers,
                        testPinkCalculator,
                        messageSource);
        // 안내 문구는 "키(인자…)" 로 돌려준다
        lenient()
                .when(messageSource.getMessage(any(String.class), any(Object[].class), any()))
                .thenAnswer(
                        invocation -> {
                            Object[] args = invocation.getArgument(1);
                            return invocation.getArgument(0) + List.of(args).toString();
                        });
    }

    private static AvatarPurchase purchase(
            long id, String userId, Long bundleId, int blue, int pink, LocalDateTime at) {
        AvatarPurchase purchase =
                bundleId == null
                        ? AvatarPurchase.beginPart(userId, 31L, blue + pink, null)
                        : AvatarPurchase.beginBundle(userId, bundleId, blue + pink, null);
        purchase.settle(blue, pink);
        ReflectionTestUtils.setField(purchase, "id", id);
        ReflectionTestUtils.setField(purchase, "createdAt", at);
        return purchase;
    }

    private static AvatarPart part(
            long id, AvatarSlot slot, AvatarAcquireType type, AvatarSaleStatus status) {
        return AvatarTestParts.part(id, slot, type, status, 0);
    }

    @Test
    @DisplayName("요약 — 구매를 한국 시간 날짜로 묶는다: 자정 1초 전은 전날, 자정은 그날. 구매가 없는 날도 0 으로 싣는다")
    void summaryGroupsByKstDate() {
        List<AvatarPurchase> purchases =
                List.of(
                        purchase(1L, "u1", null, 30, 0, DEC_2_START.minusSeconds(1)),
                        purchase(2L, "u1", 4L, 10, 40, DEC_2_START),
                        purchase(3L, "u2", null, 0, 20, DEC_2_START.plusHours(3)));
        when(purchaseRepository.findInPeriod(eq(START), eq(END), anyCollection()))
                .thenReturn(purchases);
        when(testPinkCalculator.testPinkByPurchase(purchases)).thenReturn(Map.of());
        when(userAvatarPartRepository.countLevelGrantsByAcquiredAt(
                        eq(START), eq(END), anyCollection()))
                .thenReturn(
                        List.of(
                                new Object[] {DEC_2_START.minusSeconds(1), 2L},
                                new Object[] {DEC_2_START, 3L},
                                new Object[] {DEC_2_START.plusMinutes(5), 1L}));
        when(userAvatarPartRepository.countLevelGrantUsers(eq(START), eq(END), anyCollection()))
                .thenReturn(4L);
        when(userAvatarRepository.findCreatedAtInPeriod(eq(START), eq(END), anyCollection()))
                .thenReturn(List.of(DEC_2_START.minusSeconds(1), DEC_2_START, END.minusSeconds(1)));
        when(userAvatarRepository.countExcluding(anyCollection())).thenReturn(120L);

        AvatarStatsSummaryResponse result = service.summary(DEC_1, DEC_3);

        assertThat(result.from()).isEqualTo(DEC_1);
        assertThat(result.to()).isEqualTo(DEC_3);
        assertThat(result.totals()).isEqualTo(new Totals(3, 2, 1, 100, 40, 60, 2, 6, 4, 3, 120));
        assertThat(result.daily())
                .containsExactly(
                        new Daily(DEC_1, 1, 30, 30, 0, 1, 2, 1),
                        // 같은 날 두 유저가 샀다 — u1 은 전날에도 샀다(날짜별 구매 유저 수의 합 3 > 합계 2)
                        new Daily(DEC_2, 2, 70, 10, 60, 2, 4, 1),
                        new Daily(DEC_3, 0, 0, 0, 0, 0, 0, 1));
        assertThat(result.notes())
                .containsExactly(
                        "avatar.stats.note.basis[0]",
                        "avatar.stats.note.test_pink[0]",
                        "avatar.stats.note.current[]");
    }

    @Test
    @DisplayName("요약 — 테스트 결제로 산 핑크는 핑크·다이아 합계에서 뺀다. 구매 건수·구매 유저 수에는 그대로 센다")
    void summaryLeavesOutTestPink() {
        List<AvatarPurchase> purchases =
                List.of(
                        purchase(1L, "u1", null, 10, 40, DEC_2_START),
                        purchase(2L, "u2", null, 0, 30, DEC_2_START.plusHours(1)));
        when(purchaseRepository.findInPeriod(any(), any(), anyCollection())).thenReturn(purchases);
        // 구매 1 의 핑크 40 중 25, 구매 2 의 핑크 30 전부가 테스트 결제에서 왔다
        when(testPinkCalculator.testPinkByPurchase(purchases)).thenReturn(Map.of(1L, 25, 2L, 30));
        when(userAvatarPartRepository.countLevelGrantsByAcquiredAt(any(), any(), anyCollection()))
                .thenReturn(List.of());
        when(userAvatarRepository.findCreatedAtInPeriod(any(), any(), anyCollection()))
                .thenReturn(List.of());

        AvatarStatsSummaryResponse result = service.summary(DEC_2, DEC_2);

        assertThat(result.totals()).isEqualTo(new Totals(2, 2, 0, 25, 10, 15, 2, 0, 0, 0, 0));
        assertThat(result.daily()).containsExactly(new Daily(DEC_2, 2, 25, 10, 15, 2, 0, 0));
        // 뺀 양을 안내 문구에 싣는다
        assertThat(result.notes()).contains("avatar.stats.note.test_pink[55]");
    }

    @Test
    @DisplayName("요약 — 통계 제외 유저 목록을 모든 쿼리에 넘긴다(비어 있으면 아무와도 맞지 않는 값 하나)")
    void summaryPassesExcludedUsers() {
        excludedUsers.setExcludedUserIds(Set.of("team-1", "qa-1"));
        Collection<String> excluded = excludedUsers.sqlValues();
        when(purchaseRepository.findInPeriod(any(), any(), anyCollection())).thenReturn(List.of());
        when(testPinkCalculator.testPinkByPurchase(List.of())).thenReturn(Map.of());

        AvatarStatsSummaryResponse result = service.summary(DEC_3, DEC_1);

        // 뒤바뀐 기간은 바꿔 받는다
        assertThat(result.from()).isEqualTo(DEC_1);
        verify(purchaseRepository).findInPeriod(START, END, excluded);
        verify(userAvatarPartRepository).countLevelGrantsByAcquiredAt(START, END, excluded);
        verify(userAvatarPartRepository).countLevelGrantUsers(START, END, excluded);
        verify(userAvatarRepository).findCreatedAtInPeriod(START, END, excluded);
        verify(userAvatarRepository).countExcluding(excluded);
        assertThat(result.daily())
                .hasSize(3)
                .allSatisfy(day -> assertThat(day.purchaseCount()).isZero());
        assertThat(result.notes()).contains("avatar.stats.note.basis[2]");
    }

    @Test
    @DisplayName("요약 — 기간이 없거나 한쪽만 주거나 400일을 넘으면 400, 아무것도 읽지 않는다")
    void summaryRejectsBadPeriod() {
        assertThatThrownBy(() -> service.summary(null, null))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> assertThat(e.getError()).isEqualTo(AvatarError.STATS_PERIOD_REQUIRED));
        assertThatThrownBy(() -> service.summary(DEC_1, null))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e ->
                                assertThat(e.getError())
                                        .isEqualTo(AvatarError.STATS_PERIOD_INCOMPLETE));
        assertThatThrownBy(() -> service.summary(DEC_1, DEC_1.plusDays(400)))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> assertThat(e.getError()).isEqualTo(AvatarError.STATS_PERIOD_TOO_LONG));

        verifyNoInteractions(purchaseRepository, userAvatarPartRepository, userAvatarRepository);
    }

    @Test
    @DisplayName("아이템별 — 기본 제공 부위는 가진 유저 수가 null, 착용률은 입은 유저 ÷ 가진 유저(소수 넷째 자리)")
    void partsStats() {
        AvatarPart basicTop =
                part(12L, AvatarSlot.TOP, AvatarAcquireType.DEFAULT, AvatarSaleStatus.ON_SALE);
        AvatarPart hoodie =
                part(31L, AvatarSlot.TOP, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ON_SALE);
        AvatarPart levelHat =
                part(40L, AvatarSlot.HAT, AvatarAcquireType.LEVEL, AvatarSaleStatus.ENDED);
        AvatarPart unsold =
                part(41L, AvatarSlot.HAT, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ON_SALE);
        when(partRepository.findForStats(null))
                .thenReturn(List.of(basicTop, hoodie, levelHat, unsold));
        when(userAvatarPartRepository.summarizeByPart(eq(START), eq(END), anyCollection()))
                .thenReturn(
                        List.of(
                                new Object[] {31L, 9L, 5L, 0L},
                                new Object[] {40L, 3L, 0L, 2L},
                                // 준비 중으로 돌아간 적은 없지만, 목록에 없는 부위의 줄은 버린다
                                new Object[] {999L, 1L, 1L, 0L}));
        when(userAvatarRepository.countWearingByPart(anyCollection()))
                .thenReturn(List.of(new Object[] {12L, 70L}, new Object[] {31L, 4L}));

        AvatarPartStatsResponse result = service.parts(DEC_1, DEC_3, null);

        assertThat(result.from()).isEqualTo(DEC_1);
        assertThat(result.to()).isEqualTo(DEC_3);
        assertThat(result.parts())
                .containsExactly(
                        new PartStat(
                                12L,
                                AvatarSlot.TOP,
                                "부위12",
                                AvatarAcquireType.DEFAULT,
                                AvatarSaleStatus.ON_SALE,
                                null,
                                0,
                                0,
                                null,
                                70,
                                null),
                        new PartStat(
                                31L,
                                AvatarSlot.TOP,
                                "부위31",
                                AvatarAcquireType.PURCHASE,
                                AvatarSaleStatus.ON_SALE,
                                30,
                                5,
                                0,
                                9L,
                                4,
                                0.4444),
                        new PartStat(
                                40L,
                                AvatarSlot.HAT,
                                "부위40",
                                AvatarAcquireType.LEVEL,
                                AvatarSaleStatus.ENDED,
                                null,
                                0,
                                2,
                                3L,
                                0,
                                0.0),
                        // 아무도 안 가진 부위 — 가진 유저 0, 착용률 null
                        new PartStat(
                                41L,
                                AvatarSlot.HAT,
                                "부위41",
                                AvatarAcquireType.PURCHASE,
                                AvatarSaleStatus.ON_SALE,
                                30,
                                0,
                                0,
                                0L,
                                0,
                                null));
        assertThat(result.notes())
                .containsExactly("avatar.stats.note.basis[0]", "avatar.stats.note.current[]");
    }

    @Test
    @DisplayName("아이템별 — 기간을 비우면 전체 기간(from·to null), 부위로 거를 수 있다. 한쪽만 주면 400")
    void partsWithoutPeriod() {
        when(partRepository.findForStats(AvatarSlot.HAT)).thenReturn(List.of());
        when(userAvatarPartRepository.summarizeByPart(any(), any(), anyCollection()))
                .thenReturn(List.of());
        when(userAvatarRepository.countWearingByPart(anyCollection())).thenReturn(List.of());

        AvatarPartStatsResponse result = service.parts(null, null, AvatarSlot.HAT);

        assertThat(result.from()).isNull();
        assertThat(result.to()).isNull();
        assertThat(result.parts()).isEmpty();
        verify(userAvatarPartRepository)
                .summarizeByPart(
                        AvatarStatsPeriod.ALL_START,
                        AvatarStatsPeriod.ALL_END,
                        excludedUsers.sqlValues());
        assertThatThrownBy(() -> service.parts(null, DEC_1, null))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e ->
                                assertThat(e.getError())
                                        .isEqualTo(AvatarError.STATS_PERIOD_INCOMPLETE));
    }

    @Test
    @DisplayName("착용률 — 소수 넷째 자리까지 반올림, 가진 유저가 없으면(0·null) null")
    void wearRate() {
        assertThat(AvatarStatsService.wearRate(4, 9L)).isEqualTo(0.4444);
        assertThat(AvatarStatsService.wearRate(2, 3L)).isEqualTo(0.6667);
        assertThat(AvatarStatsService.wearRate(5, 5L)).isEqualTo(1.0);
        assertThat(AvatarStatsService.wearRate(0, 7L)).isEqualTo(0.0);
        assertThat(AvatarStatsService.wearRate(3, 0L)).isNull();
        assertThat(AvatarStatsService.wearRate(3, null)).isNull();
    }
}
