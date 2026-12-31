package io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.dto.ShopPurchaseHistoryRow;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DiamondHistoryRepository extends JpaRepository<DiamondHistory, Long> {

    /** 어드민 다이아 탭용 — 최신 이력부터 */
    Page<DiamondHistory> findByUserIdOrderByIdDesc(String userId, Pageable pageable);

    boolean existsByUserIdAndTypeAndSourceId(String userId, DiamondType type, Long sourceId);

    /**
     * LUT-887: 이 유저가 지금까지 쓴 핑크 다이아 총합(양수) — 원장의 음수 {@code pink_amount} 합의 절댓값. 선물에 쓰인 핑크가 어느 결제 건에서
     * 왔는지(먼저 들어온 것부터 쓴다) 계산할 때 "이 선물 전에 쓴 양" 으로 쓴다.
     */
    @Query(
            "SELECT COALESCE(SUM(-dh.pinkAmount), 0) FROM DiamondHistory dh "
                    + "WHERE dh.userId = :userId AND dh.pinkAmount < 0")
    Long sumSpentPink(@Param("userId") String userId);

    /**
     * 그 유저들이 핑크를 쓴 원장 줄 전부(쓴 순서 = ID 순) — 아바타 통계가 구매마다 "그 전에 쓴 핑크"를 세어 그 핑크가 어느 결제 건에서 왔는지 가린다
     * (선물하기의 핑크 출처 계산과 같은 방식, 읽기 전용).
     */
    @Query(
            "SELECT dh FROM DiamondHistory dh WHERE dh.userId IN :userIds AND dh.pinkAmount < 0"
                    + " ORDER BY dh.id")
    List<DiamondHistory> findPinkSpendsByUserIdIn(@Param("userIds") Collection<String> userIds);

    /** QA-220 마이그레이션: 이미 지급된 미션북 템플릿 ID 목록 */
    @Query(
            "SELECT dh.sourceId FROM DiamondHistory dh "
                    + "WHERE dh.userId = :userId AND dh.type = :type AND dh.sourceId IN :sourceIds")
    List<Long> findAwardedSourceIds(
            @Param("userId") String userId,
            @Param("type") DiamondType type,
            @Param("sourceIds") Set<Long> sourceIds);

    /** LUT-328: 어드민 아이템 구매이력 — 아이템명 검색 (keyword null 이면 전체, 이름은 4개 언어 — LUT-899) */
    @Query(
            value =
                    "SELECT new"
                        + " io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.dto.ShopPurchaseHistoryRow(dh.id,"
                        + " dh.userId, dh.amount, dh.createdAt, si.id, si.name, si.rarity) FROM"
                        + " DiamondHistory dh JOIN ShopItem si ON si.id = dh.sourceId WHERE dh.type"
                        + " = :type AND (:keyword IS NULL OR si.name LIKE %:keyword% OR si.nameEn"
                        + " LIKE %:keyword% OR si.nameJa LIKE %:keyword% OR si.nameZh LIKE"
                        + " %:keyword% OR si.nameAr LIKE %:keyword%) ORDER BY dh.id DESC",
            countQuery =
                    "SELECT COUNT(dh) FROM DiamondHistory dh JOIN ShopItem si ON si.id ="
                        + " dh.sourceId WHERE dh.type = :type AND (:keyword IS NULL OR si.name LIKE"
                        + " %:keyword% OR si.nameEn LIKE %:keyword% OR si.nameJa LIKE %:keyword% OR"
                        + " si.nameZh LIKE %:keyword% OR si.nameAr LIKE %:keyword%)")
    Page<ShopPurchaseHistoryRow> searchShopPurchases(
            @Param("type") DiamondType type, @Param("keyword") String keyword, Pageable pageable);

    /** LUT-328: 어드민 아이템 구매이력 — 아이템명(5개 언어, LUT-899·918) OR 구매자(닉네임 매칭 userId) 검색 */
    @Query(
            value =
                    "SELECT new"
                        + " io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.dto.ShopPurchaseHistoryRow(dh.id,"
                        + " dh.userId, dh.amount, dh.createdAt, si.id, si.name, si.rarity) FROM"
                        + " DiamondHistory dh JOIN ShopItem si ON si.id = dh.sourceId WHERE dh.type"
                        + " = :type AND (si.name LIKE %:keyword% OR si.nameEn LIKE %:keyword% OR"
                        + " si.nameJa LIKE %:keyword% OR si.nameZh LIKE %:keyword% OR si.nameAr"
                        + " LIKE %:keyword% OR dh.userId IN :userIds) ORDER BY dh.id DESC",
            countQuery =
                    "SELECT COUNT(dh) FROM DiamondHistory dh JOIN ShopItem si ON si.id ="
                        + " dh.sourceId WHERE dh.type = :type AND (si.name LIKE %:keyword% OR"
                        + " si.nameEn LIKE %:keyword% OR si.nameJa LIKE %:keyword% OR si.nameZh"
                        + " LIKE %:keyword% OR si.nameAr LIKE %:keyword% OR dh.userId IN :userIds)")
    Page<ShopPurchaseHistoryRow> searchShopPurchasesWithUsers(
            @Param("type") DiamondType type,
            @Param("keyword") String keyword,
            @Param("userIds") List<String> userIds,
            Pageable pageable);
}
