package io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.LikeGivenLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** LUT-890: 좋아요 주기 기록 저장소 */
@Repository
public interface LikeGivenLogRepository extends JpaRepository<LikeGivenLog, Long> {

    /**
     * (유저, 종류, 대상) 기록을 "없으면 넣고, 있으면 아무것도 안 한다"로 넣는다({@code ON CONFLICT DO NOTHING}, LUT-719 와 같은 방식
     * — 중복 키 예외를 잡아 흡수하면 Hibernate·log4jdbc 가 ERROR 로그를 남긴다). 같은 대상에 동시에 두 번 눌러도 한쪽만 1 을 받는다.
     *
     * @param targetType {@code LikeTargetType} 의 이름 (FEED / COMMENT)
     * @return 1 = 새로 넣음(처음 누른 대상), 0 = 이미 있음
     */
    @Modifying
    @Query(
            value =
                    "INSERT INTO like_given_log (user_id, target_type, target_id, created_at)"
                            + " VALUES (:userId, :targetType, :targetId, CURRENT_TIMESTAMP)"
                            + " ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(
            @Param("userId") String userId,
            @Param("targetType") String targetType,
            @Param("targetId") Long targetId);

    long countByUserId(String userId);
}
