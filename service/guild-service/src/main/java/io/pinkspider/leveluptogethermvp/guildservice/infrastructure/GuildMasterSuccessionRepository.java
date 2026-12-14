package io.pinkspider.leveluptogethermvp.guildservice.infrastructure;

import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMasterSuccession;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** LUT-969: 길드 마스터 자동 승계 기록 */
@Repository
public interface GuildMasterSuccessionRepository
        extends JpaRepository<GuildMasterSuccession, Long> {

    /** 그 상태인 기록의 ID — 오래된 것부터 (배치가 한 건씩 따로 처리한다) */
    @Query("SELECT s.id FROM GuildMasterSuccession s WHERE s.status = :status ORDER BY s.id ASC")
    List<Long> findIdsByStatus(@Param("status") GuildMasterSuccessionStatus status);

    /** 그 상태인 기록이 있는 길드 ID */
    @Query("SELECT DISTINCT s.guildId FROM GuildMasterSuccession s WHERE s.status = :status")
    List<Long> findGuildIdsByStatus(@Param("status") GuildMasterSuccessionStatus status);

    /** 그 길드의 그 상태인 기록 (예고 상태는 길드마다 많아야 하나) */
    Optional<GuildMasterSuccession> findFirstByGuildIdAndStatusOrderByIdDesc(
            Long guildId, GuildMasterSuccessionStatus status);

    /** 그 길드의 기록 — 최근 것부터 */
    List<GuildMasterSuccession> findByGuildIdOrderByIdDesc(Long guildId);
}
