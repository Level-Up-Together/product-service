package io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.AttendanceRecord;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    Optional<AttendanceRecord> findByUserIdAndAttendanceDate(String userId, LocalDate date);

    boolean existsByUserIdAndAttendanceDate(String userId, LocalDate date);

    List<AttendanceRecord> findByUserIdAndYearMonthOrderByDayOfMonthAsc(
            String userId, String yearMonth);

    @Query(
            "SELECT ar FROM AttendanceRecord ar WHERE ar.userId = :userId "
                    + "AND ar.attendanceDate BETWEEN :startDate AND :endDate "
                    + "ORDER BY ar.attendanceDate ASC")
    List<AttendanceRecord> findByUserIdAndDateRange(
            @Param("userId") String userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query(
            "SELECT COUNT(ar) FROM AttendanceRecord ar WHERE ar.userId = :userId AND ar.yearMonth ="
                    + " :yearMonth")
    int countByUserIdAndYearMonth(
            @Param("userId") String userId, @Param("yearMonth") String yearMonth);

    /** QA-221: 프로필 "함께한 일수" — 가입 후 실제 출석한 총 일수 (userId+date unique 행 수) */
    long countByUserId(String userId);

    @Query(
            "SELECT ar FROM AttendanceRecord ar WHERE ar.userId = :userId "
                    + "ORDER BY ar.attendanceDate DESC LIMIT 1")
    Optional<AttendanceRecord> findLatestByUserId(@Param("userId") String userId);

    @Query("SELECT MAX(ar.consecutiveDays) FROM AttendanceRecord ar WHERE ar.userId = :userId")
    Optional<Integer> findMaxConsecutiveDaysByUserId(@Param("userId") String userId);

    /**
     * LUT-969: 그 시각 이후 출석한 적이 있는 유저 ID — 길드 마스터 자동 승계 판정용. 정확한 시각은 출석 행이 만들어진 시각({@code
     * created_at}, UTC)으로 본다. 출석 날짜({@code attendance_date})는 유저 시간대의 날짜라 UTC 날짜와 하루까지 어긋나므로,
     * {@code fromDate} 는 호출부가 하루 여유를 두고 넘겨 (user_id, attendance_date) 인덱스만 타게 한다.
     */
    @Query(
            "SELECT DISTINCT ar.userId FROM AttendanceRecord ar "
                    + "WHERE ar.userId IN :userIds "
                    + "AND ar.attendanceDate >= :fromDate "
                    + "AND ar.createdAt >= :since")
    List<String> findUserIdsAttendedSince(
            @Param("userIds") Collection<String> userIds,
            @Param("fromDate") LocalDate fromDate,
            @Param("since") LocalDateTime since);
}
