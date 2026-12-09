package io.pinkspider.leveluptogethermvp.notificationservice.infrastructure;

import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query(
            "SELECT n FROM Notification n WHERE n.userId = :userId "
                    + "AND (n.expiresAt IS NULL OR n.expiresAt > CURRENT_TIMESTAMP) "
                    + "ORDER BY n.createdAt DESC")
    Page<Notification> findByUserIdOrderByCreatedAtDesc(
            @Param("userId") String userId, Pageable pageable);

    @Query(
            "SELECT n FROM Notification n WHERE n.userId = :userId AND n.isRead = false "
                    + "AND (n.expiresAt IS NULL OR n.expiresAt > CURRENT_TIMESTAMP) "
                    + "ORDER BY n.createdAt DESC")
    List<Notification> findUnreadByUserId(@Param("userId") String userId);

    /** 미읽음 수 — 알림 summary 의 unread_count 이자 앱 아이콘 숫자(LUT-891)의 유일한 출처. */
    @Query(
            "SELECT COUNT(n) FROM Notification n WHERE n.userId = :userId AND n.isRead = false "
                    + "AND (n.expiresAt IS NULL OR n.expiresAt > CURRENT_TIMESTAMP)")
    int countUnreadByUserId(@Param("userId") String userId);

    /**
     * 여러 유저의 미읽음 수를 한 번에 센다 (LUT-891 — 다중 유저 푸시의 아이콘 숫자). 미읽음이 0 인 유저는 결과에 없다. 조건은 {@link
     * #countUnreadByUserId} 와 같다.
     */
    @Query(
            "SELECT n.userId AS userId, COUNT(n) AS unreadCount FROM Notification n "
                    + "WHERE n.userId IN :userIds AND n.isRead = false "
                    + "AND (n.expiresAt IS NULL OR n.expiresAt > CURRENT_TIMESTAMP) "
                    + "GROUP BY n.userId")
    List<UserUnreadCount> countUnreadByUserIds(@Param("userIds") Collection<String> userIds);

    /** 유저별 미읽음 수 (LUT-891 {@link #countUnreadByUserIds} 결과) */
    interface UserUnreadCount {
        String getUserId();

        long getUnreadCount();
    }

    /**
     * 참조로 지울 알림 중 미읽음(summary 에 잡히는 것)을 가진 유저 — 지운 뒤 그 유저들의 아이콘 숫자를 다시 맞춘다 (LUT-891). 조건은 {@link
     * #deleteByReference} + {@link #countUnreadByUserId} 와 같다.
     */
    @Query(
            "SELECT DISTINCT n.userId FROM Notification n WHERE n.referenceType = :referenceType "
                    + "AND n.referenceId = :referenceId AND n.isRead = false "
                    + "AND (n.expiresAt IS NULL OR n.expiresAt > CURRENT_TIMESTAMP)")
    List<String> findUnreadUserIdsByReference(
            @Param("referenceType") String referenceType, @Param("referenceId") Long referenceId);

    /**
     * 커밋 뒤 푸시 스트림 적재가 실패한 알림의 is_pushed/pushed_at 을 되돌린다 (LUT-891). 마킹은 커밋 전에 미리 해 두고 적재는 커밋 뒤에
     * 하므로, 적재가 실패한 경우에만 부른다.
     */
    @Modifying
    @Query("UPDATE Notification n SET n.isPushed = false, n.pushedAt = NULL WHERE n.id = :id")
    int revertPushMark(@Param("id") Long id);

    @Modifying
    @Query(
            "UPDATE Notification n SET n.isRead = true, n.readAt = CURRENT_TIMESTAMP "
                    + "WHERE n.userId = :userId AND n.isRead = false")
    int markAllAsRead(@Param("userId") String userId);

    @Modifying
    @Query("DELETE FROM Notification n WHERE n.expiresAt IS NOT NULL AND n.expiresAt < :now")
    int deleteExpiredNotifications(@Param("now") LocalDateTime now);

    @Query(
            "SELECT n FROM Notification n WHERE n.userId = :userId "
                    + "AND n.notificationType = :type "
                    + "ORDER BY n.createdAt DESC")
    Page<Notification> findByUserIdAndType(
            @Param("userId") String userId,
            @Param("type") NotificationType type,
            Pageable pageable);

    @Query(
            "SELECT n FROM Notification n WHERE n.userId = :userId "
                    + "AND n.notificationType IN :types "
                    + "AND (n.expiresAt IS NULL OR n.expiresAt > CURRENT_TIMESTAMP) "
                    + "ORDER BY n.createdAt DESC")
    Page<Notification> findByUserIdAndTypeIn(
            @Param("userId") String userId,
            @Param("types") List<NotificationType> types,
            Pageable pageable);

    @Modifying
    @Query(
            "DELETE FROM Notification n WHERE n.userId = :userId "
                    + "AND n.referenceType = :referenceType "
                    + "AND n.referenceId = :referenceId")
    int deleteByUserIdAndReference(
            @Param("userId") String userId,
            @Param("referenceType") String referenceType,
            @Param("referenceId") Long referenceId);

    @Modifying
    @Query(
            "DELETE FROM Notification n WHERE n.referenceType = :referenceType "
                    + "AND n.referenceId = :referenceId")
    int deleteByReference(
            @Param("referenceType") String referenceType, @Param("referenceId") Long referenceId);

    /**
     * LUT-949: 알림 하나를 지우고 지운 행 수를 돌려준다(0 = 이미 없음). 같은 알림 삭제가 동시에 두 번 와도 늦은 쪽은 앞 트랜잭션이 끝나기를 기다렸다 0 을
     * 받는다 — 엔티티 삭제({@code delete(entity)})는 이때 "다른 트랜잭션이 지운 행" 예외로 500 을 냈다.
     */
    @Modifying
    @Query("DELETE FROM Notification n WHERE n.id = :id AND n.userId = :userId")
    int deleteByIdAndUserId(@Param("id") Long id, @Param("userId") String userId);

    /** LUT-929: 한 유저의 알림을 모두 지운다 (알림 페이지 '전체 삭제' — 읽음·만료 여부와 상관없이, 다른 유저의 알림은 그대로). */
    @Modifying
    @Query("DELETE FROM Notification n WHERE n.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);

    /** 동일한 사용자, 알림 타입, 참조 ID로 알림이 존재하는지 확인 (업적, 칭호, 미션 자동종료 경고 등 중복 알림 방지용) */
    boolean existsByUserIdAndNotificationTypeAndReferenceId(
            String userId, NotificationType notificationType, Long referenceId);
}
