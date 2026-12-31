package io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondSpendResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondBalanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondHistoryAdminPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserDiamond;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserDiamondRepository;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class DiamondServiceTest {

    @Mock private UserDiamondRepository userDiamondRepository;

    @Mock private DiamondHistoryRepository diamondHistoryRepository;

    @InjectMocks private DiamondService diamondService;

    private static final String USER_ID = "user-1";

    private UserDiamond diamond(int balance, int lastRewardedLevel) {
        return UserDiamond.builder()
                .userId(USER_ID)
                .balance(balance)
                .lastRewardedLevel(lastRewardedLevel)
                .build();
    }

    @Nested
    @DisplayName("awardLevelUpDiamonds 테스트")
    class AwardLevelUpTest {

        @Test
        @DisplayName("레벨 1→2 레벨업 시 1개 지급하고 lastRewardedLevel 을 갱신한다")
        void awardsSingleLevelUp() {
            UserDiamond diamond = diamond(0, 1);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int granted = diamondService.awardLevelUpDiamonds(USER_ID, 2);

            assertThat(granted).isEqualTo(1);
            assertThat(diamond.getBalance()).isEqualTo(1);
            assertThat(diamond.getLastRewardedLevel()).isEqualTo(2);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            DiamondHistory history = captor.getValue();
            assertThat(history.getType()).isEqualTo(DiamondType.LEVEL_UP);
            assertThat(history.getAmount()).isEqualTo(1);
            assertThat(history.getBalanceAfter()).isEqualTo(1);
            assertThat(history.getDescription()).isEqualTo("Lv.2 레벨업 보상");
        }

        @Test
        @DisplayName("여러 레벨 점프 시 레벨당 1개씩 지급한다")
        void awardsMultipleLevels() {
            UserDiamond diamond = diamond(5, 3);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int granted = diamondService.awardLevelUpDiamonds(USER_ID, 6);

            assertThat(granted).isEqualTo(3); // Lv.4, 5, 6
            assertThat(diamond.getBalance()).isEqualTo(8);
            assertThat(diamond.getLastRewardedLevel()).isEqualTo(6);
            verify(diamondHistoryRepository, times(3)).save(any(DiamondHistory.class));
        }

        @Test
        @DisplayName("이미 보상 지급된 레벨 이하로는 지급하지 않는다 (레벨다운 후 재상승 중복 방지)")
        void skipsAlreadyRewardedLevels() {
            UserDiamond diamond = diamond(10, 10);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int granted = diamondService.awardLevelUpDiamonds(USER_ID, 8);

            assertThat(granted).isZero();
            verify(diamondHistoryRepository, never()).save(any());
        }

        @Test
        @DisplayName("레벨업 보상은 Lv.1000(총 999개)까지만 지급된다")
        void capsAtMaxRewardedLevel() {
            UserDiamond diamond = diamond(998, 999);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int granted = diamondService.awardLevelUpDiamonds(USER_ID, 1500);

            assertThat(granted).isEqualTo(1); // Lv.1000 몫만
            assertThat(diamond.getLastRewardedLevel()).isEqualTo(1000);
            assertThat(diamond.getBalance()).isEqualTo(999);
        }

        @Test
        @DisplayName("user_diamond 행이 없으면 생성 후 지급한다")
        void createsUserDiamondIfAbsent() {
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
            when(userDiamondRepository.save(any(UserDiamond.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            int granted = diamondService.awardLevelUpDiamonds(USER_ID, 2);

            assertThat(granted).isEqualTo(1);
            verify(userDiamondRepository).save(any(UserDiamond.class));
        }
    }

    @Nested
    @DisplayName("awardLevelUpDiamondsAggregated 테스트 (마이그레이션)")
    class AwardAggregatedTest {

        @Test
        @DisplayName("여러 레벨 몫을 한 행으로 일괄 지급한다")
        void aggregatesIntoSingleRow() {
            UserDiamond diamond = diamond(0, 1);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int granted = diamondService.awardLevelUpDiamondsAggregated(USER_ID, 37);

            assertThat(granted).isEqualTo(36); // Lv.2~Lv.37
            assertThat(diamond.getBalance()).isEqualTo(36);
            assertThat(diamond.getLastRewardedLevel()).isEqualTo(37);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getAmount()).isEqualTo(36);
            assertThat(captor.getValue().getDescription()).isEqualTo("Lv.2~Lv.37 레벨업 보상");
        }

        @Test
        @DisplayName("레벨 1 유저는 지급 대상이 아니다")
        void skipsLevelOneUser() {
            UserDiamond diamond = diamond(0, 1);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int granted = diamondService.awardLevelUpDiamondsAggregated(USER_ID, 1);

            assertThat(granted).isZero();
            verify(diamondHistoryRepository, never()).save(any());
        }

        @Test
        @DisplayName("재실행 시 이미 지급된 몫은 지급하지 않는다 (멱등)")
        void idempotentOnRerun() {
            UserDiamond diamond = diamond(36, 37);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int granted = diamondService.awardLevelUpDiamondsAggregated(USER_ID, 37);

            assertThat(granted).isZero();
            verify(diamondHistoryRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("awardMissionBookDiamond 테스트")
    class AwardMissionBookTest {

        @Test
        @DisplayName("최초 목표달성 시 1개 지급하고 '{미션명} 목표달성' 설명을 기록한다")
        void awardsFirstAchievement() {
            when(diamondHistoryRepository.existsByUserIdAndTypeAndSourceId(
                            USER_ID, DiamondType.MISSION_BOOK, 77L))
                    .thenReturn(false);
            UserDiamond diamond = diamond(3, 5);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            boolean awarded = diamondService.awardMissionBookDiamond(USER_ID, 77L, "아침 스트레칭");

            assertThat(awarded).isTrue();
            assertThat(diamond.getBalance()).isEqualTo(4);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            DiamondHistory history = captor.getValue();
            assertThat(history.getType()).isEqualTo(DiamondType.MISSION_BOOK);
            assertThat(history.getSourceId()).isEqualTo(77L);
            assertThat(history.getDescription()).isEqualTo("아침 스트레칭 목표달성");
        }

        @Test
        @DisplayName("이미 지급된 템플릿에는 재지급하지 않는다")
        void skipsAlreadyAwardedTemplate() {
            when(diamondHistoryRepository.existsByUserIdAndTypeAndSourceId(
                            USER_ID, DiamondType.MISSION_BOOK, 77L))
                    .thenReturn(true);

            boolean awarded = diamondService.awardMissionBookDiamond(USER_ID, 77L, "아침 스트레칭");

            assertThat(awarded).isFalse();
            verify(diamondHistoryRepository, never()).save(any());
        }

        @Test
        @DisplayName("templateId 가 null 이면 지급하지 않는다")
        void skipsNullTemplateId() {
            boolean awarded = diamondService.awardMissionBookDiamond(USER_ID, null, "미션");

            assertThat(awarded).isFalse();
            verify(diamondHistoryRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("awardSubscriptionStipend 테스트 (LUT-453)")
    class AwardSubscriptionStipendTest {

        @Test
        @DisplayName("블루 다이아를 지급하고 원장에 type=SUBSCRIPTION + 구독 ID 를 기록한다")
        void awardsStipendWithSubscriptionSource() {
            UserDiamond diamond = diamond(3, 5);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int balanceAfter = diamondService.awardSubscriptionStipend(USER_ID, 77L, 1);

            assertThat(diamond.getBalance()).isEqualTo(4); // 블루(무상) 지급
            assertThat(balanceAfter).isEqualTo(diamond.getTotalBalance());

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            DiamondHistory history = captor.getValue();
            assertThat(history.getType()).isEqualTo(DiamondType.SUBSCRIPTION);
            assertThat(history.getSourceId()).isEqualTo(77L);
            assertThat(history.getAmount()).isEqualTo(1);
            assertThat(history.getPinkAmount()).isZero(); // 핑크(유상) 아님
            assertThat(history.getDescription()).isEqualTo("구독 일일 스티펜드");
        }

        @Test
        @DisplayName("다이아 행이 없는 유저는 생성 후 지급한다")
        void createsUserDiamondIfAbsent() {
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
            when(userDiamondRepository.save(any(UserDiamond.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            int balanceAfter = diamondService.awardSubscriptionStipend(USER_ID, 77L, 1);

            assertThat(balanceAfter).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("spendDiamonds 테스트")
    class SpendTest {

        @Test
        @DisplayName("차감 시 음수 amount 와 '{아이템 이름} 구매' 설명으로 기록한다")
        void spendsWithNegativeAmount() {
            UserDiamond diamond = diamond(10, 5);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int balanceAfter = diamondService.spendDiamonds(USER_ID, 3, 9L, "프로필 테두리");

            assertThat(balanceAfter).isEqualTo(7);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            DiamondHistory history = captor.getValue();
            assertThat(history.getType()).isEqualTo(DiamondType.SHOP);
            assertThat(history.getAmount()).isEqualTo(-3);
            assertThat(history.getBalanceAfter()).isEqualTo(7);
            assertThat(history.getDescription()).isEqualTo("프로필 테두리 구매");
        }

        @Test
        @DisplayName("잔액 부족 시 예외가 발생한다")
        void failsOnInsufficientBalance() {
            UserDiamond diamond = diamond(2, 5);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            assertThatThrownBy(() -> diamondService.spendDiamonds(USER_ID, 3, 9L, "프로필 테두리"))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("가격 0원도 잔액 변동 없이 SHOP 이력을 기록한다 (LUT-328)")
        void recordsZeroAmountSpend() {
            UserDiamond diamond = diamond(10, 5);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(diamond));

            int balanceAfter = diamondService.spendDiamonds(USER_ID, 0, 9L, "무료 아이템");

            assertThat(balanceAfter).isEqualTo(10);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getAmount()).isZero();
            assertThat(captor.getValue().getBalanceAfter()).isEqualTo(10);
            assertThat(captor.getValue().getDescription()).isEqualTo("무료 아이템 구매");
        }

        @Test
        @DisplayName("음수 차감량은 예외가 발생한다")
        void failsOnNegativeAmount() {
            assertThatThrownBy(() -> diamondService.spendDiamonds(USER_ID, -1, 9L, "프로필 테두리"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("getUserDiamondHistory 테스트")
    class GetHistoryTest {

        @Test
        @DisplayName("이력과 현재 잔액을 함께 반환한다")
        void returnsHistoryWithBalance() {
            DiamondHistory history =
                    DiamondHistory.builder()
                            .userId(USER_ID)
                            .type(DiamondType.LEVEL_UP)
                            .sourceId(2L)
                            .amount(1)
                            .balanceAfter(1)
                            .description("Lv.2 레벨업 보상")
                            .build();
            when(diamondHistoryRepository.findByUserIdOrderByIdDesc(USER_ID, PageRequest.of(0, 10)))
                    .thenReturn(new PageImpl<>(List.of(history)));
            when(userDiamondRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(diamond(1, 2)));

            UserDiamondHistoryAdminPageResponse result =
                    diamondService.getUserDiamondHistory(USER_ID, PageRequest.of(0, 10));

            assertThat(result.content()).hasSize(1);
            assertThat(result.content().get(0).type()).isEqualTo("LEVEL_UP");
            assertThat(result.content().get(0).amount()).isEqualTo(1);
            assertThat(result.content().get(0).balanceAfter()).isEqualTo(1);
            assertThat(result.currentBalance()).isEqualTo(1);
        }

        @Test
        @DisplayName("이력이 없으면 빈 목록과 잔액 0을 반환한다")
        void returnsEmptyForNoHistory() {
            Pageable pageable = PageRequest.of(0, 10);
            when(diamondHistoryRepository.findByUserIdOrderByIdDesc(USER_ID, pageable))
                    .thenReturn(new PageImpl<>(List.of()));
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            UserDiamondHistoryAdminPageResponse result =
                    diamondService.getUserDiamondHistory(USER_ID, pageable);

            assertThat(result.content()).isEmpty();
            assertThat(result.currentBalance()).isZero();
        }
    }

    @Nested
    @DisplayName("getBalance 테스트 (LUT-248)")
    class GetBalanceTest {

        @Test
        @DisplayName("현재 보유 다이아 잔액을 반환한다")
        void returnsBalance() {
            when(userDiamondRepository.findByUserId(USER_ID))
                    .thenReturn(Optional.of(diamond(42, 42)));

            assertThat(diamondService.getBalance(USER_ID)).isEqualTo(42);
        }

        @Test
        @DisplayName("지급 이력이 없으면 0을 반환한다")
        void returnsZeroWhenAbsent() {
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            assertThat(diamondService.getBalance(USER_ID)).isZero();
        }
    }

    @Nested
    @DisplayName("spendDiamonds 합산 차감 테스트 (LUT-354: 블루 우선 소진)")
    class SpendCombinedTest {

        @Test
        @DisplayName("블루가 충분하면 블루만 차감하고 pink_amount는 0이다")
        void blueSufficient_spendsBlueOnly() {
            UserDiamond d = diamond(100, 5);
            d.setPinkBalance(50);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            int balanceAfter = diamondService.spendDiamonds(USER_ID, 80, 1L, "날개");

            assertThat(balanceAfter).isEqualTo(70); // (100-80) + 50
            assertThat(d.getBalance()).isEqualTo(20);
            assertThat(d.getPinkBalance()).isEqualTo(50);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getAmount()).isEqualTo(-80);
            assertThat(captor.getValue().getPinkAmount()).isZero();
            assertThat(captor.getValue().getBalanceAfter()).isEqualTo(70);
        }

        @Test
        @DisplayName("블루가 부족하면 블루 전량 소진 후 부족분만 핑크에서 뺀다")
        void blueInsufficient_spendsPinkRemainder() {
            UserDiamond d = diamond(30, 5);
            d.setPinkBalance(100);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            int balanceAfter = diamondService.spendDiamonds(USER_ID, 80, 1L, "날개");

            assertThat(balanceAfter).isEqualTo(50); // 0 + (100-50)
            assertThat(d.getBalance()).isZero();
            assertThat(d.getPinkBalance()).isEqualTo(50);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getAmount()).isEqualTo(-80);
            assertThat(captor.getValue().getPinkAmount()).isEqualTo(-50); // 유상 소진분 구분 기록
        }

        @Test
        @DisplayName("합산 잔액이 부족하면 예외가 발생하고 아무것도 차감되지 않는다")
        void totalInsufficient_throws() {
            UserDiamond d = diamond(30, 5);
            d.setPinkBalance(20);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            assertThatThrownBy(() -> diamondService.spendDiamonds(USER_ID, 80, 1L, "날개"))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(d.getBalance()).isEqualTo(30);
            assertThat(d.getPinkBalance()).isEqualTo(20);
            verify(diamondHistoryRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("grantPinkDiamonds 테스트 (LUT-354: IAP 지급)")
    class GrantPinkTest {

        @Test
        @DisplayName("핑크다이아를 지급하고 PINK_PURCHASE 원장을 남긴다")
        void grantsPinkAndRecordsLedger() {
            UserDiamond d = diamond(10, 5);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            int balanceAfter = diamondService.grantPinkDiamonds(USER_ID, 100, 3L, "핑크다이아 100개");

            assertThat(balanceAfter).isEqualTo(110);
            assertThat(d.getPinkBalance()).isEqualTo(100);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getType()).isEqualTo(DiamondType.PINK_PURCHASE);
            assertThat(captor.getValue().getAmount()).isEqualTo(100);
            assertThat(captor.getValue().getPinkAmount()).isEqualTo(100);
            assertThat(captor.getValue().getBalanceAfter()).isEqualTo(110);
        }
    }

    @Nested
    @DisplayName("spendForAvatar 테스트 (아바타 상점: 블루 먼저, 모자란 만큼 핑크)")
    class SpendForAvatarTest {

        private UserDiamond wallet(int blue, int pink) {
            UserDiamond d = diamond(blue, 5);
            d.setPinkBalance(pink);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));
            return d;
        }

        @Test
        @DisplayName("블루가 모자라면 블루를 다 쓰고 나머지를 핑크로 낸다 — 원장에 AVATAR_SHOP·구매 기록 ID·핑크 음수")
        void blueFirstThenPink() {
            UserDiamond d = wallet(10, 35);

            DiamondSpendResult result = diamondService.spendForAvatar(USER_ID, 30, 700L, "초록 후드");

            assertThat(result).isEqualTo(new DiamondSpendResult(10, 20, 0, 15));
            assertThat(d.getBalance()).isZero();
            assertThat(d.getPinkBalance()).isEqualTo(15);
            ArgumentCaptor<DiamondHistory> history = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(history.capture());
            assertThat(history.getValue().getType()).isEqualTo(DiamondType.AVATAR_SHOP);
            assertThat(history.getValue().getSourceId()).isEqualTo(700L);
            assertThat(history.getValue().getAmount()).isEqualTo(-30);
            // 선물하기의 핑크 출처 계산이 이 값을 센다 — 핑크에서 나간 양만 음수로
            assertThat(history.getValue().getPinkAmount()).isEqualTo(-20);
            assertThat(history.getValue().getBalanceAfter()).isEqualTo(15);
            assertThat(history.getValue().getDescription()).isEqualTo("초록 후드 구매");
        }

        @Test
        @DisplayName("블루로 다 낼 수 있으면 핑크를 쓰지 않는다 — 원장의 핑크는 0")
        void blueOnly() {
            UserDiamond d = wallet(100, 50);

            DiamondSpendResult result = diamondService.spendForAvatar(USER_ID, 30, 701L, "초록 후드");

            assertThat(result).isEqualTo(new DiamondSpendResult(30, 0, 70, 50));
            assertThat(d.getPinkBalance()).isEqualTo(50);
            ArgumentCaptor<DiamondHistory> history = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(history.capture());
            assertThat(history.getValue().getPinkAmount()).isZero();
            assertThat(history.getValue().getBalanceAfter()).isEqualTo(120);
        }

        @Test
        @DisplayName("블루가 없으면 전부 핑크로 낸다")
        void pinkOnly() {
            wallet(0, 30);

            DiamondSpendResult result = diamondService.spendForAvatar(USER_ID, 30, 702L, "초록 후드");

            assertThat(result).isEqualTo(new DiamondSpendResult(0, 30, 0, 0));
        }

        @Test
        @DisplayName("블루 + 핑크가 모자라면 예외 — 잔액도 원장도 그대로다")
        void insufficient() {
            UserDiamond d = wallet(8, 10);

            assertThatThrownBy(() -> diamondService.spendForAvatar(USER_ID, 30, 703L, "초록 후드"))
                    .isInstanceOf(IllegalStateException.class);

            assertThat(d.getBalance()).isEqualTo(8);
            assertThat(d.getPinkBalance()).isEqualTo(10);
            verify(diamondHistoryRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("spendPinkForGift 테스트 (LUT-887: 선물은 핑크만 차감)")
    class SpendPinkForGiftTest {

        @Test
        @DisplayName("핑크만 차감하고 블루는 그대로 둔다 — 원장은 GIFT, amount = pink_amount = -가격")
        void spendsPinkOnly() {
            UserDiamond d = diamond(100, 5);
            d.setPinkBalance(50);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            UserDiamondBalanceResponse balances =
                    diamondService.spendPinkForGift(USER_ID, 30, 7L, "별빛 날개");

            assertThat(balances.getBlueBalance()).isEqualTo(100);
            assertThat(balances.getPinkBalance()).isEqualTo(20);
            assertThat(balances.getBalance()).isEqualTo(120);
            assertThat(d.getBalance()).isEqualTo(100);
            assertThat(d.getPinkBalance()).isEqualTo(20);

            ArgumentCaptor<DiamondHistory> captor = ArgumentCaptor.forClass(DiamondHistory.class);
            verify(diamondHistoryRepository).save(captor.capture());
            DiamondHistory history = captor.getValue();
            // SHOP 이 아니다 — 어드민 구매 이력(SHOP 행)에 보낸 사람의 구매로 보이지 않게
            assertThat(history.getType()).isEqualTo(DiamondType.GIFT);
            assertThat(history.getSourceId()).isEqualTo(7L);
            assertThat(history.getAmount()).isEqualTo(-30);
            assertThat(history.getPinkAmount()).isEqualTo(-30);
            assertThat(history.getBalanceAfter()).isEqualTo(120);
            assertThat(history.getDescription()).isEqualTo("별빛 날개 선물");
        }

        @Test
        @DisplayName("블루가 많아도 핑크가 모자라면 예외 — 아무것도 차감·기록하지 않는다")
        void pinkInsufficient_throwsEvenWithBlue() {
            UserDiamond d = diamond(9_999, 5);
            d.setPinkBalance(29);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            assertThatThrownBy(() -> diamondService.spendPinkForGift(USER_ID, 30, 7L, "별빛 날개"))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(d.getBalance()).isEqualTo(9_999);
            assertThat(d.getPinkBalance()).isEqualTo(29);
            verify(diamondHistoryRepository, never()).save(any());
        }

        @Test
        @DisplayName("가격 0 도 원장은 남긴다, 음수는 예외")
        void zeroAndNegative() {
            UserDiamond d = diamond(0, 5);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            UserDiamondBalanceResponse balances =
                    diamondService.spendPinkForGift(USER_ID, 0, 7L, "무료 아이템");
            assertThat(balances.getBalance()).isZero();
            verify(diamondHistoryRepository, times(1)).save(any());

            assertThatThrownBy(() -> diamondService.spendPinkForGift(USER_ID, -1, 7L, "무료 아이템"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("getSpentPinkTotal — 원장의 음수 pink_amount 합(양수), 없으면 0")
        void spentPinkTotal() {
            when(diamondHistoryRepository.sumSpentPink(USER_ID)).thenReturn(45L);
            when(diamondHistoryRepository.sumSpentPink("nobody")).thenReturn(null);

            assertThat(diamondService.getSpentPinkTotal(USER_ID)).isEqualTo(45L);
            assertThat(diamondService.getSpentPinkTotal("nobody")).isZero();
        }
    }

    @Nested
    @DisplayName("getBalances 테스트 (LUT-356: 블루/핑크 분리)")
    class GetBalancesTest {

        @Test
        @DisplayName("블루/핑크 잔액과 합계를 반환한다")
        void returnsSplitBalances() {
            UserDiamond d = diamond(1000, 5);
            d.setPinkBalance(200);
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.of(d));

            var result = diamondService.getBalances(USER_ID);

            assertThat(result.getBalance()).isEqualTo(1200);
            assertThat(result.getBlueBalance()).isEqualTo(1000);
            assertThat(result.getPinkBalance()).isEqualTo(200);
        }

        @Test
        @DisplayName("행이 없으면 전부 0을 반환한다")
        void returnsZeroWhenAbsent() {
            when(userDiamondRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            var result = diamondService.getBalances(USER_ID);

            assertThat(result.getBalance()).isZero();
            assertThat(result.getBlueBalance()).isZero();
            assertThat(result.getPinkBalance()).isZero();
        }
    }
}
