package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatar;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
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

    /**
     * 그 기간(UTC, 끝은 미포함)에 아바타를 처음 만든 유저들의 만든 시각 — 통계가 자바에서 날짜별로 묶는다. 저장을 끝내지 못한 빈 행({@code version
     * 0})은 만든 유저가 아니라 세지 않는다.
     *
     * @param excluded 비어 있으면 안 된다({@code AvatarStatsExcludedUsers.sqlValues})
     */
    @Query(
            "SELECT a.createdAt FROM UserAvatar a WHERE a.createdAt >= :start AND a.createdAt <"
                    + " :end AND a.version > 0 AND a.userId NOT IN :excluded")
    List<LocalDateTime> findCreatedAtInPeriod(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("excluded") Collection<String> excluded);

    /** 지금까지 아바타를 만든 유저 수(통계 제외 유저를 뺀다) — 빈 행({@code version 0})은 세지 않는다 */
    @Query("SELECT COUNT(a) FROM UserAvatar a WHERE a.version > 0 AND a.userId NOT IN :excluded")
    long countExcluding(@Param("excluded") Collection<String> excluded);

    /**
     * 부위마다 지금 그 부위를 입고 있는 유저 수(저장된 아바타 기준). 입은 유저가 없는 부위는 결과에 없다.
     *
     * @return 줄마다 [부위 ID(Long), 유저 수(Long)]
     */
    @Query(
            "SELECT s.partId, COUNT(s) FROM UserAvatarSlot s"
                    + " WHERE s.avatar.userId NOT IN :excluded GROUP BY s.partId")
    List<Object[]> countWearingByPart(@Param("excluded") Collection<String> excluded);

    /**
     * 그 유저가 지금 입은 부위를 모두 지운다 — 아바타 행({@link #deleteByUserIdInBulk})보다 먼저 부른다(입은 부위가 아바타 행을 가리킨다).
     *
     * @return 지운 행 수
     */
    @Modifying
    @Query("DELETE FROM UserAvatarSlot s WHERE s.avatar.userId = :userId")
    int deleteSlotsByUserId(@Param("userId") String userId);

    /**
     * 그 유저의 아바타 행을 지운다. 이미 없으면 아무것도 지우지 않는다.
     *
     * @return 지운 행 수(1 또는 0)
     */
    @Modifying
    @Query("DELETE FROM UserAvatar a WHERE a.userId = :userId")
    int deleteByUserIdInBulk(@Param("userId") String userId);
}
