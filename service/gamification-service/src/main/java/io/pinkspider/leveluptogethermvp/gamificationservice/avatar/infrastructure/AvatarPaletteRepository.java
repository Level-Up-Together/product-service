package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import jakarta.persistence.LockModeType;
import java.util.List;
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
}
