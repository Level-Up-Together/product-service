package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPartLayer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AvatarPartLayerRepository extends JpaRepository<AvatarPartLayer, Long> {

    /** 이 주소를 쓰는 그림 수 — 수정·삭제 뒤 안 쓰게 된 파일인지 확인한다 */
    long countByImageUrl(String imageUrl);
}
