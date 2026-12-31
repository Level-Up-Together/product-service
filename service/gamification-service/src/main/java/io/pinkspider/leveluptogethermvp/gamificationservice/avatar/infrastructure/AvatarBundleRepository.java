package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AvatarBundleRepository extends JpaRepository<AvatarBundle, Long> {

    String SEARCH_WHERE =
            " WHERE (:saleStatus IS NULL OR b.saleStatus = :saleStatus)"
                    + " AND (:keyword IS NULL"
                    + " OR LOWER(b.name) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(b.nameEn) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(b.nameJa) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(b.nameZh) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(b.nameAr) LIKE :keyword ESCAPE '!')";

    /**
     * 어드민 목록 — 판매 상태로 거르고 이름(5개 언어)으로 찾는다. 정렬은 정렬 순서 → ID 로 고정이다(정렬 없는 {@code PageRequest} 를 넘길 것).
     *
     * @param keyword {@code AvatarPartAdminService.likePattern} 이 만든 값(검색하지 않으면 null)
     */
    @Query(
            value = "SELECT b FROM AvatarBundle b" + SEARCH_WHERE + " ORDER BY b.sortOrder, b.id",
            countQuery = "SELECT COUNT(b) FROM AvatarBundle b" + SEARCH_WHERE)
    Page<AvatarBundle> search(
            @Param("saleStatus") AvatarSaleStatus saleStatus,
            @Param("keyword") String keyword,
            Pageable pageable);

    /** 고치는 요청은 행을 잠그고 읽는다 — 겹친 요청이 서로 옛 상태로 판정하지 않게 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM AvatarBundle b WHERE b.id = :id")
    Optional<AvatarBundle> findByIdForUpdate(@Param("id") Long id);

    /** 그 판매 상태의 묶음을 든 부위와 함께 한 번에 읽는다 — 정렬 순서 → ID */
    @Query(
            "SELECT DISTINCT b FROM AvatarBundle b LEFT JOIN FETCH b.parts"
                    + " WHERE b.saleStatus = :saleStatus ORDER BY b.sortOrder, b.id")
    List<AvatarBundle> findWithPartsBySaleStatus(@Param("saleStatus") AvatarSaleStatus saleStatus);

    /** 묶음 하나를 든 부위와 함께 */
    @Query("SELECT b FROM AvatarBundle b LEFT JOIN FETCH b.parts WHERE b.id = :id")
    Optional<AvatarBundle> findWithParts(@Param("id") Long id);

    /** 그 부위가 든 묶음의 ID — 묶음에 든 부위는 지울 수 없다 */
    @Query(
            "SELECT bp.bundle.id FROM AvatarBundlePart bp WHERE bp.partId = :partId ORDER BY"
                    + " bp.bundle.id")
    List<Long> findBundleIdsByPartId(@Param("partId") Long partId);
}
