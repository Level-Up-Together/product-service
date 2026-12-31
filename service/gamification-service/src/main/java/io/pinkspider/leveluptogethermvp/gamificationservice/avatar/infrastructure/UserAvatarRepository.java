package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatar;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserAvatarRepository extends JpaRepository<UserAvatar, String> {

    /** 아바타와 입은 부위를 한 번에 읽는다(조회용) */
    @Query("SELECT a FROM UserAvatar a LEFT JOIN FETCH a.slots WHERE a.userId = :userId")
    Optional<UserAvatar> findWithSlots(@Param("userId") String userId);

    /**
     * 저장하기 전에 그 유저의 행을 잠그고 읽는다 — 같은 유저의 저장이 겹쳐도 한 번에 하나씩 반영된다(입은 부위 통째로 바꾸기가 서로 엇갈리지 않는다). 입은 부위는
     * 잠근 뒤에 읽는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM UserAvatar a WHERE a.userId = :userId")
    Optional<UserAvatar> findByUserIdForUpdate(@Param("userId") String userId);

    /**
     * 빈 행(version 0)을 넣는다. 이미 있으면 아무것도 하지 않는다 — 같은 유저의 첫 저장이 겹쳐도 예외가 나지 않는다. 충돌 대상 칸을 적지 않는다(테스트의
     * H2 는 {@code ON CONFLICT (칸)} 을 읽지 못한다. 이 표의 유니크 제약은 기본 키 하나다).
     *
     * @return 1 = 새로 넣음, 0 = 이미 있음
     */
    @Modifying
    @Query(
            value =
                    "INSERT INTO user_avatar (user_id, gender, version, created_at) VALUES"
                            + " (:userId, :gender, 0, CURRENT_TIMESTAMP)"
                            + " ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("userId") String userId, @Param("gender") String gender);

    /**
     * 피부색 ID → 그 색을 고른 유저 수 (고른 유저가 없는 색은 결과에 없다).
     *
     * @return 줄마다 [색 ID(Long), 유저 수(Long)]
     */
    @Query(
            "SELECT a.skinPaletteId, COUNT(a) FROM UserAvatar a"
                    + " WHERE a.skinPaletteId IN :paletteIds GROUP BY a.skinPaletteId")
    List<Object[]> countUsersBySkinPaletteId(@Param("paletteIds") Collection<Long> paletteIds);
}
