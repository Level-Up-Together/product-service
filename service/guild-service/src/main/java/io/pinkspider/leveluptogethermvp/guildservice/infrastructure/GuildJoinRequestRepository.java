package io.pinkspider.leveluptogethermvp.guildservice.infrastructure;

import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildJoinRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.JoinRequestStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface GuildJoinRequestRepository extends JpaRepository<GuildJoinRequest, Long> {

    @Query(
            "SELECT gjr FROM GuildJoinRequest gjr WHERE gjr.guild.id = :guildId AND gjr.status ="
                    + " :status ORDER BY gjr.createdAt DESC")
    List<GuildJoinRequest> findByGuildIdAndStatus(
            @Param("guildId") Long guildId, @Param("status") JoinRequestStatus status);

    @Query(
            "SELECT gjr FROM GuildJoinRequest gjr WHERE gjr.guild.id = :guildId AND gjr.status ="
                    + " 'PENDING' ORDER BY gjr.createdAt DESC")
    Page<GuildJoinRequest> findPendingRequests(@Param("guildId") Long guildId, Pageable pageable);

    Optional<GuildJoinRequest> findByGuildIdAndRequesterIdAndStatus(
            Long guildId, String requesterId, JoinRequestStatus status);

    @Query(
            "SELECT gjr FROM GuildJoinRequest gjr WHERE gjr.requesterId = :requesterId ORDER BY"
                    + " gjr.createdAt DESC")
    List<GuildJoinRequest> findByRequesterId(@Param("requesterId") String requesterId);

    boolean existsByGuildIdAndRequesterIdAndStatus(
            Long guildId, String requesterId, JoinRequestStatus status);

    /**
     * 그 사람이 그 길드에 낸 그 상태의 신청 중 가장 먼저 만든 것.
     *
     * <p>(길드, 신청자) 유니크 제약이 없어 같은 사람의 대기 신청이 둘 이상일 수 있다(동시에 온 두 요청). 한 건만 기대하는 {@link
     * #findByGuildIdAndRequesterIdAndStatus} 는 그때 예외를 내므로, 대기 신청을 다시 돌려주는 길(초대 링크 참여)은 이 메서드를 쓴다.
     */
    Optional<GuildJoinRequest> findFirstByGuildIdAndRequesterIdAndStatusOrderByIdAsc(
            Long guildId, String requesterId, JoinRequestStatus status);

    /** 특정 사용자가 여러 길드에 PENDING 상태로 가입 신청한 길드 ID 목록 조회 */
    @Query(
            "SELECT gjr.guild.id FROM GuildJoinRequest gjr WHERE gjr.requesterId = :requesterId AND"
                    + " gjr.guild.id IN :guildIds AND gjr.status = 'PENDING'")
    List<Long> findPendingGuildIdsByRequesterIdAndGuildIds(
            @Param("requesterId") String requesterId, @Param("guildIds") List<Long> guildIds);
}
