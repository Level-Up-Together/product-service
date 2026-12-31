package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AvatarPaletteRepository extends JpaRepository<AvatarPalette, Long> {

    /** 모든 종류의 색 — 보이는 순서대로 (종류별로 나누는 것은 부르는 쪽이 한다) */
    List<AvatarPalette> findAllByOrderBySortOrderAscIdAsc();

    /** 한 종류의 색 — 보이는 순서대로 */
    List<AvatarPalette> findByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType paletteType);

    /**
     * 한 종류의 색을 잠그고 읽는다. 목록을 통째로 바꾸는 저장이 겹치면 한쪽이 끝난 뒤의 목록으로 판정해야 한다(지울 색·고칠 색을 옛 목록으로 정하지 않게). 목록이
     * 비어 있을 때는 잠글 행이 없어 겹친 두 저장을 막지 못한다 — 같은 색을 동시에 넣으면 유니크 제약이 한쪽을 실패시킨다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "SELECT c FROM AvatarPalette c WHERE c.paletteType = :paletteType"
                    + " ORDER BY c.sortOrder, c.id")
    List<AvatarPalette> findByPaletteTypeForUpdate(
            @Param("paletteType") AvatarPaletteType paletteType);

    /** 그 종류의 첫 색(보이는 순서) — 색을 고르지 않은 아바타에 입히는 색. 색 목록이 비었으면 없다 */
    Optional<AvatarPalette> findFirstByPaletteTypeOrderBySortOrderAscIdAsc(
            AvatarPaletteType paletteType);

    /**
     * 유저가 고른 색을 <b>함께 쓰는 잠금</b>으로 읽는다 — 그 색을 지우는 어드민 저장({@link #findByPaletteTypeForUpdate})과 차례를
     * 맞춘다. 어드민이 먼저면 이 조회가 기다렸다가 "없는 색"으로 답하고, 유저가 먼저면 어드민이 기다렸다가 "쓰는 색"으로 거절한다. 잠그지 않으면 검사와 저장 사이에
     * 색이 지워져 유저의 저장이 외래 키 오류로 끝난다. 유저끼리는 서로 막지 않는다.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT c FROM AvatarPalette c WHERE c.id = :id")
    Optional<AvatarPalette> findByIdForShare(@Param("id") Long id);
}
