package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.event.domain.entity.Event;
import io.pinkspider.leveluptogethermvp.gamificationservice.event.infrastructure.EventRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.TitleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.dto.ShopPurchaseHistoryRow;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-899: 어드민 이름 검색이 한국어·영어 이름만 보던 것을 일본어·아랍어 이름까지 보게 했다(칭호·이벤트·상점 아이템·다이아 묶음·아이템 구매이력). 조건이 JPQL
 * 안에 있어 Mockito 단위 테스트로는 검증되지 않으므로 실제 SQL 실행 결과를 H2 로 확인한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "gamificationTransactionManager")
class AdminNameSearchQueryIntegrationTest {

    /** 다른 테스트 데이터와 겹치지 않는 일본어·아랍어 조각 */
    private static final String JA = "ルット八九九";

    private static final String AR = "لوتتسعة";

    /** LUT-918: 중국어(간체) 이름 조각 — 일본어 조각과 겹치지 않는다 */
    private static final String ZH = "路特九一八";

    private static final Pageable PAGE = PageRequest.of(0, 20);

    @Autowired private TitleRepository titleRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private ShopItemRepository shopItemRepository;
    @Autowired private DiamondBundleRepository diamondBundleRepository;
    @Autowired private DiamondHistoryRepository diamondHistoryRepository;

    @Test
    @DisplayName("칭호 — 일본어·아랍어 이름으로 찾는다(위치 조건 포함)")
    void title() {
        Long id =
                titleRepository
                        .saveAndFlush(
                                Title.builder()
                                        .name("lut899 칭호")
                                        .nameEn("lut899 title")
                                        .nameJa(JA + "の称号")
                                        .nameZh(ZH + "称号")
                                        .nameAr(AR + " لقب")
                                        .rarity(TitleRarity.COMMON)
                                        .positionType(TitlePosition.LEFT)
                                        .build())
                        .getId();

        assertThat(titleRepository.searchByKeyword(JA, PAGE).map(Title::getId)).contains(id);
        assertThat(titleRepository.searchByKeyword(AR, PAGE).map(Title::getId)).contains(id);
        assertThat(titleRepository.searchByKeyword(ZH, PAGE).map(Title::getId)).contains(id);
        assertThat(
                        titleRepository
                                .searchByKeywordAndPosition(JA, TitlePosition.LEFT, PAGE)
                                .map(Title::getId))
                .contains(id);
        assertThat(
                        titleRepository
                                .searchByKeywordAndPosition(AR, TitlePosition.RIGHT, PAGE)
                                .map(Title::getId))
                .doesNotContain(id);
        assertThat(
                        titleRepository
                                .searchByKeywordAndPosition(ZH, TitlePosition.LEFT, PAGE)
                                .map(Title::getId))
                .contains(id);
        // 기존 한국어·영어 검색은 그대로
        assertThat(titleRepository.searchByKeyword("LUT899 TITLE", PAGE).map(Title::getId))
                .contains(id);
    }

    @Test
    @DisplayName("이벤트 — 일본어·아랍어 이름으로 찾는다")
    void event() {
        Long id =
                eventRepository
                        .saveAndFlush(
                                Event.builder()
                                        .name("lut899 이벤트")
                                        .nameJa(JA + "イベント")
                                        .nameZh(ZH + "活动")
                                        .nameAr(AR + " حدث")
                                        .startAt(LocalDateTime.of(2031, 1, 1, 0, 0))
                                        .endAt(LocalDateTime.of(2031, 1, 31, 0, 0))
                                        .build())
                        .getId();

        assertThat(eventRepository.searchByKeyword(JA, PAGE).map(Event::getId)).contains(id);
        assertThat(eventRepository.searchByKeyword(AR, PAGE).map(Event::getId)).contains(id);
        assertThat(eventRepository.searchByKeyword(ZH, PAGE).map(Event::getId)).contains(id);
    }

    @Test
    @DisplayName("상점 아이템·아이템 구매이력 — 일본어·아랍어 이름으로 찾는다")
    void shopItemAndPurchases() {
        Long itemId =
                shopItemRepository
                        .saveAndFlush(
                                ShopItem.builder()
                                        .name("lut899 아이템")
                                        .nameJa(JA + "の翼")
                                        .nameZh(ZH + "之翼")
                                        .nameAr(AR + " جناح")
                                        .itemType(ShopItemType.BASIC)
                                        .rarity(TitleRarity.COMMON)
                                        .price(10)
                                        .isActive(true)
                                        .build())
                        .getId();
        diamondHistoryRepository.saveAndFlush(
                DiamondHistory.builder()
                        .userId("lut899-buyer")
                        .type(DiamondType.SHOP)
                        .sourceId(itemId)
                        .amount(-10)
                        .pinkAmount(0)
                        .balanceAfter(0)
                        .description("lut899")
                        .build());

        assertThat(shopItemRepository.search(JA, null, null, null, PAGE).map(ShopItem::getId))
                .contains(itemId);
        assertThat(shopItemRepository.search(AR, null, null, null, PAGE).map(ShopItem::getId))
                .contains(itemId);
        assertThat(shopItemRepository.search(ZH, null, null, null, PAGE).map(ShopItem::getId))
                .contains(itemId);
        assertThat(
                        diamondHistoryRepository
                                .searchShopPurchases(DiamondType.SHOP, ZH, PAGE)
                                .map(ShopPurchaseHistoryRow::shopItemId))
                .contains(itemId);
        assertThat(
                        diamondHistoryRepository
                                .searchShopPurchasesWithUsers(
                                        DiamondType.SHOP, ZH, List.of("__none__"), PAGE)
                                .map(ShopPurchaseHistoryRow::shopItemId))
                .contains(itemId);
        assertThat(
                        diamondHistoryRepository
                                .searchShopPurchases(DiamondType.SHOP, JA, PAGE)
                                .map(ShopPurchaseHistoryRow::shopItemId))
                .contains(itemId);
        assertThat(
                        diamondHistoryRepository
                                .searchShopPurchasesWithUsers(
                                        DiamondType.SHOP, AR, List.of("__none__"), PAGE)
                                .map(ShopPurchaseHistoryRow::shopItemId))
                .contains(itemId);
    }

    @Test
    @DisplayName("다이아 묶음 — 일본어·아랍어 이름으로 찾는다")
    void diamondBundle() {
        Long id =
                diamondBundleRepository
                        .saveAndFlush(
                                DiamondBundle.builder()
                                        .name("lut899 묶음")
                                        .nameJa(JA + "ダイヤ")
                                        .nameZh(ZH + "钻石")
                                        .nameAr(AR + " ماس")
                                        .diamondCount(10)
                                        .isActive(true)
                                        .build())
                        .getId();

        assertThat(diamondBundleRepository.search(JA, null, PAGE).map(DiamondBundle::getId))
                .contains(id);
        assertThat(diamondBundleRepository.search(AR, null, PAGE).map(DiamondBundle::getId))
                .contains(id);
        assertThat(diamondBundleRepository.search(ZH, null, PAGE).map(DiamondBundle::getId))
                .contains(id);
    }
}
