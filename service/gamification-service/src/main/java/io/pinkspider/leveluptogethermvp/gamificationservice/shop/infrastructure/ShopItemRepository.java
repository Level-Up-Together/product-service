package io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ShopItemRepository extends JpaRepository<ShopItem, Long> {

    /** LUT-327: 상점 노출용 — 판매중(활성) 아이템 전체 */
    List<ShopItem> findByIsActiveTrue();

    /** 어드민 검색 — 이름은 5개 언어 모두 본다(LUT-899·918, 예전엔 ko·en 만) */
    @Query(
            "SELECT s FROM ShopItem s WHERE (:keyword IS NULL OR s.name LIKE %:keyword% OR s.nameEn"
                + " LIKE %:keyword% OR s.nameJa LIKE %:keyword% OR s.nameZh LIKE %:keyword% OR"
                + " s.nameAr LIKE %:keyword%) AND (:itemType IS NULL OR s.itemType = :itemType) AND"
                + " (:rarity IS NULL OR s.rarity = :rarity) AND (:isActive IS NULL OR s.isActive ="
                + " :isActive)")
    Page<ShopItem> search(
            @Param("keyword") String keyword,
            @Param("itemType") ShopItemType itemType,
            @Param("rarity") TitleRarity rarity,
            @Param("isActive") Boolean isActive,
            Pageable pageable);

    boolean existsByName(String name);

    /** LUT-733: 판매 중인 아이템 ID 만 (탑 NPC 창 링크 확인) */
    @Query("SELECT s.id FROM ShopItem s WHERE s.id IN :ids AND s.isActive = true")
    List<Long> findOnSaleIdsByIdIn(@Param("ids") Collection<Long> ids);
}
