package io.pinkspider.leveluptogethermvp.towerservice.infrastructure;

import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpc;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** LUT-693: 탑 NPC */
public interface TowerNpcRepository extends JpaRepository<TowerNpc, Long> {

    @EntityGraph(attributePaths = "lines")
    List<TowerNpc> findAllByFloorIdOrderBySortOrderAscIdAsc(Long floorId);

    /** 입장 스냅샷용 — 공개 NPC 만 */
    @EntityGraph(attributePaths = "lines")
    List<TowerNpc> findAllByFloorIdAndIsPublicTrueOrderBySortOrderAscIdAsc(Long floorId);

    Optional<TowerNpc> findByIdAndFloorId(Long id, Long floorId);

    /** 지운 프로필 이미지를 다른 NPC 가 쓰는지 */
    long countByProfileImageUrl(String profileImageUrl);

    /** LUT-733: 창 이미지로 쓰는 NPC 수 (파일 정리 전 확인) */
    long countByCardImageUrl(String cardImageUrl);

    /** LUT-864: 움직이는 그림 시트를 아직 쓰는 NPC 수(안 쓰게 된 파일 정리) */
    long countByMotionSheetUrl(String motionSheetUrl);

    /** LUT-879: 걷는 그림 시트로 아직 쓰는 NPC 수 — 같은 시트를 서 있는 그림·걷는 그림이 함께 쓸 수 있어 둘 다 본다 */
    long countByWalkMotionSheetUrl(String walkMotionSheetUrl);

    /** LUT-879: 산책 영역 마스크로 아직 쓰는 NPC 수 */
    long countByWalkMaskUrl(String walkMaskUrl);

    List<TowerNpc> findAllByFloorId(Long floorId);
}
