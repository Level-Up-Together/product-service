package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import jakarta.persistence.LockModeType;
import java.util.Collection;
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
public interface AvatarPartRepository extends JpaRepository<AvatarPart, Long> {

    /** {@code AvatarSlot} 의 패키지 이름 — JPQL 안의 enum 값은 전체 이름으로 적는다 */
    String SLOT =
            "io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot.";

    /**
     * 부위 정렬 — {@link AvatarSlot} 의 선언 순서다. 부위는 글자로 저장돼 있어(BODY·BOTTOM·HAIR…) 그대로 정렬하면 글자 순이 된다.
     *
     * <p><b>{@code AvatarSlot} 에 값을 더하면 여기에도 같은 순서로 더한다</b> — 빠진 값은 맨 뒤(99)로 간다. {@code
     * AvatarPartRepositorySlotOrderTest} 가 둘이 같은지 본다.
     */
    String SLOT_ORDER =
            "CASE"
                    + (" WHEN p.slot = " + SLOT + "BODY THEN 0")
                    + (" WHEN p.slot = " + SLOT + "HAIR THEN 1")
                    + (" WHEN p.slot = " + SLOT + "TOP THEN 2")
                    + (" WHEN p.slot = " + SLOT + "BOTTOM THEN 3")
                    + (" WHEN p.slot = " + SLOT + "SHOES THEN 4")
                    + (" WHEN p.slot = " + SLOT + "HAT THEN 5")
                    + (" WHEN p.slot = " + SLOT + "FULL_BODY THEN 6")
                    + (" WHEN p.slot = " + SLOT + "SOCKS THEN 7")
                    + (" WHEN p.slot = " + SLOT + "GLOVES THEN 8")
                    + (" WHEN p.slot = " + SLOT + "EARRINGS THEN 9")
                    + (" WHEN p.slot = " + SLOT + "NECKLACE THEN 10")
                    + (" WHEN p.slot = " + SLOT + "RING THEN 11")
                    + (" WHEN p.slot = " + SLOT + "BACK THEN 12")
                    + (" WHEN p.slot = " + SLOT + "OUTER THEN 13")
                    + (" WHEN p.slot = " + SLOT + "HAND THEN 14")
                    + (" WHEN p.slot = " + SLOT + "GLASSES THEN 15")
                    + " ELSE 99 END";

    /**
     * 고치기 전에 그 아이템 행을 잠그고 읽는다. 수정·삭제·판매 상태 변경은 "지금 상태"를 보고 판정하므로(판매 중인 아이템은 판매 조건을 지킨다 · 판매한 아이템은
     * 무료 → 유료로 못 바꾼다 · 준비 중만 지운다), 두 요청이 겹치면 한쪽이 끝난 뒤의 값으로 판정해야 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM AvatarPart p WHERE p.id = :id")
    Optional<AvatarPart> findByIdForUpdate(@Param("id") Long id);

    /**
     * 유저의 아바타를 그리고 고르는 데 쓰는 부위를 그림과 함께 한 번에 읽는다 — <b>기본 제공 부위(판매 중·판매 끝) 전부</b>와 {@code partIds} 의
     * 부위(유저가 가진 것·입은 것·입으려는 것). 기본 구성과 "기본 구성이 준비됐는가"는 이 결과로 계산한다.
     *
     * @param partIds 비어 있으면 안 된다 — 없으면 {@code -1} 하나를 넘긴다({@code IN ()} 은 DB 마다 다르게 군다)
     */
    @Query(
            "SELECT DISTINCT p FROM AvatarPart p LEFT JOIN FETCH p.layers"
                    + " WHERE (p.acquireType = "
                    + ACQUIRE_DEFAULT
                    + " AND p.saleStatus <> "
                    + STATUS_DRAFT
                    + ") OR p.id IN :partIds")
    List<AvatarPart> findWearableWithLayers(@Param("partIds") Collection<Long> partIds);

    /**
     * 상점 목록에 쓸 부위를 그림과 함께 한 번에 읽는다 — <b>판매 중인 부위 전부</b>(기본 제공·레벨 획득·다이아 구매) + 기본 제공 부위(판매가 끝났어도 —
     * 모든 유저가 가진 것으로 본다) + {@code partIds}(유저가 가진 부위 — 판매가 끝났어도). 준비 중인 부위는 유저가 가질 수 없어 오지 않는다.
     * 부위·순서로 거르고 줄 세우는 것은 부르는 쪽이 한다(성별별 기본 구성은 모든 부위로 정해야 한다).
     *
     * @param partIds 비어 있으면 안 된다({@code IN ()} 은 오류다) — 없으면 어느 부위의 ID 도 아닌 값을 넘긴다
     */
    @Query(
            "SELECT DISTINCT p FROM AvatarPart p LEFT JOIN FETCH p.layers"
                    + " WHERE p.saleStatus = "
                    + STATUS_ON_SALE
                    + " OR (p.acquireType = "
                    + ACQUIRE_DEFAULT
                    + " AND p.saleStatus <> "
                    + STATUS_DRAFT
                    + ") OR p.id IN :partIds")
    List<AvatarPart> findCatalogWithLayers(@Param("partIds") Collection<Long> partIds);

    String ACQUIRE_DEFAULT =
            "io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums"
                    + ".AvatarAcquireType.DEFAULT";

    String STATUS_ON_SALE =
            "io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums"
                    + ".AvatarSaleStatus.ON_SALE";

    String STATUS_DRAFT =
            "io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums"
                    + ".AvatarSaleStatus.DRAFT";

    String ACQUIRE_LEVEL =
            "io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums"
                    + ".AvatarAcquireType.LEVEL";

    /**
     * 레벨 달성 보상의 대상 — <b>판매 중인 레벨 획득 부위 중 그 유저가 아직 안 가진 것</b>. 뒤에 "획득 레벨 ≤ (유저 레벨)"의 오른쪽을 붙여 쓴다. 레벨
     * 보상을 고르는 두 쿼리(지급할 부위·빠진 것이 있는가)가 이 조건 하나를 함께 쓴다 — 준비 중·판매 끝 부위는 주지 않는다.
     */
    String MISSING_LEVEL_REWARD =
            " FROM AvatarPart p WHERE p.acquireType = "
                    + ACQUIRE_LEVEL
                    + " AND p.saleStatus = "
                    + STATUS_ON_SALE
                    + " AND NOT EXISTS (SELECT up.id FROM UserAvatarPart up"
                    + " WHERE up.userId = :userId AND up.partId = p.id)"
                    + " AND p.acquireLevel <= ";

    /** 그 레벨의 유저가 받아야 하는데 아직 안 가진 레벨 획득 부위 — 획득 레벨 → ID 순 */
    @Query("SELECT p" + MISSING_LEVEL_REWARD + ":level ORDER BY p.acquireLevel, p.id")
    List<AvatarPart> findMissingLevelRewards(
            @Param("userId") String userId, @Param("level") int level);

    /**
     * 그 유저가 <b>지금 레벨</b>로 받아야 하는데 아직 안 가진 레벨 획득 부위의 수 — 읽을 때 채우기가 "빠진 것이 있는가"를 조회 한 번으로 본다. 레벨은 경험치
     * 행에서 읽고, 행이 없는 유저는 레벨 1 이다({@code UserExperienceService.getUserLevel} 과 같다).
     */
    @Query(
            "SELECT COUNT(p)"
                    + MISSING_LEVEL_REWARD
                    + "COALESCE((SELECT ue.currentLevel FROM UserExperience ue"
                    + " WHERE ue.userId = :userId), 1)")
    long countMissingLevelRewardsAtCurrentLevel(@Param("userId") String userId);

    /**
     * 통계에 싣는 부위 — 준비 중을 뺀 모든 부위(판매 중·판매 끝). 부위(선언 순서) → 정렬 순서 → ID 순.
     *
     * @param slot 그 부위만(null = 전체)
     */
    @Query(
            "SELECT p FROM AvatarPart p WHERE p.saleStatus <> "
                    + STATUS_DRAFT
                    + " AND (:slot IS NULL OR p.slot = :slot) ORDER BY "
                    + SLOT_ORDER
                    + ", p.sortOrder, p.id")
    List<AvatarPart> findForStats(@Param("slot") AvatarSlot slot);

    /** 판매 중인 레벨 획득 부위의 가장 낮은 획득 레벨 — 없으면 null (레벨 보상이 아직 없다) */
    @Query(
            "SELECT MIN(p.acquireLevel) FROM AvatarPart p WHERE p.acquireType = "
                    + ACQUIRE_LEVEL
                    + " AND p.saleStatus = "
                    + STATUS_ON_SALE)
    Integer findLowestLevelRewardLevel();

    /** 이름 검색에서 {@code %}·{@code _} 를 글자 그대로 찾기 위한 이스케이프 문자 */
    char LIKE_ESCAPE = '!';

    String SEARCH_WHERE =
            " WHERE (:slot IS NULL OR p.slot = :slot)"
                    + " AND (:saleStatus IS NULL OR p.saleStatus = :saleStatus)"
                    + " AND (:keyword IS NULL"
                    + " OR LOWER(p.name) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(p.nameEn) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(p.nameJa) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(p.nameZh) LIKE :keyword ESCAPE '!'"
                    + " OR LOWER(p.nameAr) LIKE :keyword ESCAPE '!')";

    /**
     * 어드민 목록 — 부위·판매 상태로 거르고 이름(5개 언어)으로 찾는다. 정렬은 부위(선언 순서) → 정렬 순서 → ID 로 고정이다({@code pageable} 의
     * 정렬은 쓰지 않는다 — 정렬 없는 {@code PageRequest} 를 넘길 것).
     *
     * @param keyword 소문자로 바꾸고 {@code %}·{@code _}·{@code !} 앞에 {@code !} 를 붙인 뒤 양쪽에 {@code %} 를 붙인
     *     값, 검색하지 않으면 null ({@code AvatarPartAdminService.likePattern})
     */
    @Query(
            value =
                    "SELECT p FROM AvatarPart p"
                            + SEARCH_WHERE
                            + " ORDER BY "
                            + SLOT_ORDER
                            + ", p.sortOrder, p.id",
            countQuery = "SELECT COUNT(p) FROM AvatarPart p" + SEARCH_WHERE)
    Page<AvatarPart> search(
            @Param("slot") AvatarSlot slot,
            @Param("saleStatus") AvatarSaleStatus saleStatus,
            @Param("keyword") String keyword,
            Pageable pageable);
}
