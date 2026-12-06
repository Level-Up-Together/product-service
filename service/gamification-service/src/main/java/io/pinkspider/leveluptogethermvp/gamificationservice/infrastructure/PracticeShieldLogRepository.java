package io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.PracticeShieldLog;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** LUT-924: 연속 실천 방어권이 쓰인 날 기록 저장소 */
@Repository
public interface PracticeShieldLogRepository extends JpaRepository<PracticeShieldLog, Long> {

    /**
     * (유저, 방어된 날) 기록을 "없으면 넣고, 있으면 아무것도 안 한다"로 넣는다({@code ON CONFLICT DO NOTHING}). 알림 대기({@code
     * notified_at} NULL)로 들어간다.
     *
     * @return 1 = 새로 넣음, 0 = 이미 있음
     */
    @Modifying
    @Query(
            value =
                    "INSERT INTO practice_shield_log (user_id, shield_date, created_at)"
                            + " VALUES (:userId, :shieldDate, CURRENT_TIMESTAMP)"
                            + " ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("userId") String userId, @Param("shieldDate") LocalDate shieldDate);

    /** 그 기간(양끝 포함)에 방어된 날 — 오름차순 */
    @Query(
            "SELECT l.shieldDate FROM PracticeShieldLog l WHERE l.userId = :userId"
                    + " AND l.shieldDate >= :from AND l.shieldDate <= :to ORDER BY l.shieldDate")
    List<LocalDate> findShieldDates(
            @Param("userId") String userId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    /** 알림 대기 행 — 오래된 것부터 */
    List<PracticeShieldLog> findByNotifiedAtIsNullOrderByIdAsc();

    /** 그 날 뒤의 기록을 지운다 — 미션 취소로 방어권 사용이 되돌려졌을 때 */
    @Modifying
    @Query("DELETE FROM PracticeShieldLog l WHERE l.userId = :userId AND l.shieldDate > :after")
    int deleteByUserIdAndShieldDateAfter(
            @Param("userId") String userId, @Param("after") LocalDate after);
}
