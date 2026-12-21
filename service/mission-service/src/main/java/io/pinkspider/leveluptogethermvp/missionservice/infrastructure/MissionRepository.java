package io.pinkspider.leveluptogethermvp.missionservice.infrastructure;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.translation.dto.SourceTextRow;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionParticipationType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionSource;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface MissionRepository extends JpaRepository<Mission, Long> {

    Optional<Mission> findByIdAndIsDeletedFalse(Long id);

    List<Mission> findByCreatorIdAndIsDeletedFalse(String creatorId);

    List<Mission> findByGuildIdAndIsDeletedFalse(String guildId);

    List<Mission> findByStatusAndIsDeletedFalse(MissionStatus status);

    List<Mission> findByTypeAndIsDeletedFalse(MissionType type);

    List<Mission> findByVisibilityAndIsDeletedFalse(MissionVisibility visibility);

    Page<Mission> findByVisibilityAndStatusAndIsDeletedFalse(
            MissionVisibility visibility, MissionStatus status, Pageable pageable);

    @Query(
            "SELECT m FROM Mission m WHERE m.visibility = :visibility AND m.status IN :statuses AND"
                    + " m.isDeleted = false")
    Page<Mission> findByVisibilityAndStatusIn(
            @Param("visibility") MissionVisibility visibility,
            @Param("statuses") List<MissionStatus> statuses,
            Pageable pageable);

    @Query(
            "SELECT m FROM Mission m WHERE m.creatorId = :creatorId AND m.isDeleted = false ORDER"
                    + " BY m.createdAt DESC")
    List<Mission> findMyMissions(@Param("creatorId") String creatorId);

    @Query(
            "SELECT m FROM Mission m WHERE m.creatorId = :userId AND m.visibility IN :visibilities"
                    + " AND m.isDeleted = false ORDER BY m.createdAt DESC")
    List<Mission> findUserMissionsByVisibility(
            @Param("userId") String userId,
            @Param("visibilities") List<MissionVisibility> visibilities);

    /**
     * 내 미션 목록 조회 (고정미션 > 길드미션 > 일반미션 순으로 정렬) 정렬 우선순위: 1. 고정미션: isPinned = true 2. 길드미션: guildId IS
     * NOT NULL 3. 일반미션: 나머지
     */
    @Query(
            "SELECT m FROM Mission m WHERE m.creatorId = :creatorId AND m.isDeleted = false "
                    + "ORDER BY "
                    + "CASE "
                    + "  WHEN m.isPinned = true THEN 1 "
                    + "  WHEN m.guildId IS NOT NULL THEN 2 "
                    + "  ELSE 3 "
                    + "END ASC, "
                    + "m.createdAt DESC")
    List<Mission> findMyMissionsSorted(@Param("creatorId") String creatorId);

    @Query(
            "SELECT m FROM Mission m WHERE m.guildId = :guildId AND m.status IN :statuses AND"
                    + " m.isDeleted = false")
    List<Mission> findGuildMissions(
            @Param("guildId") String guildId, @Param("statuses") List<MissionStatus> statuses);

    /**
     * LUT-518: 가입 시 자동 등록 대상 — 진행중인 고정(is_pinned) 길드 미션만. 일반(비고정) 길드 미션은 가입 시 생성하지 않는다(기존 동작 유지).
     */
    @Query(
            "SELECT m FROM Mission m WHERE m.guildId = :guildId AND m.isPinned = true "
                    + "AND m.status IN :statuses AND m.isDeleted = false")
    List<Mission> findActivePinnedGuildMissions(
            @Param("guildId") String guildId, @Param("statuses") List<MissionStatus> statuses);

    @Query(
            "SELECT m FROM Mission m WHERE m.visibility = 'PUBLIC' AND m.status = 'OPEN' AND"
                    + " m.isDeleted = false ORDER BY m.createdAt DESC")
    Page<Mission> findOpenPublicMissions(Pageable pageable);

    /** 공개 미션 검색 (제목, 설명에서 키워드 검색) */
    @Query(
            "SELECT m FROM Mission m WHERE m.visibility = 'PUBLIC' AND m.status = 'OPEN' AND"
                + " m.isDeleted = false AND (LOWER(m.title) LIKE LOWER(CONCAT('%', :keyword, '%'))"
                + " OR LOWER(m.description) LIKE LOWER(CONCAT('%', :keyword, '%'))) ORDER BY"
                + " m.createdAt DESC")
    Page<Mission> searchByKeyword(@Param("keyword") String keyword, Pageable pageable);

    /**
     * 사용자가 참여중인 미션 목록 조회 (활성 상태인 참여자) 활성 상태: PENDING, ACCEPTED, IN_PROGRESS (WITHDRAWN, FAILED,
     * COMPLETED 제외) 정렬 우선순위 (QA-71): 1. mp.userOrder (사용자 정의 정렬)가 있으면 그 값으로 ASC 정렬 2. userOrder
     * NULL 인 경우 기본 정렬 (고정 → 길드 → 일반, 그 안에서 createdAt DESC) COALESCE 를 통해 userOrder 가 있는 미션이 앞으로, 없는
     * 미션은 기존 카테고리 정렬에 따라 뒤로 배치
     */
    @Query(
            "SELECT m FROM Mission m JOIN MissionParticipant mp ON mp.mission = m WHERE mp.userId ="
                + " :userId AND mp.status IN"
                + " (io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.PENDING,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.ACCEPTED,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.IN_PROGRESS)"
                + " "
                    +
                    // QA-181: 길드 미션은 모집중(OPEN) 동안 '나의 미션' 비노출. 진행중(IN_PROGRESS) 이후부터 노출.
                    "AND NOT (m.type ="
                  + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType.GUILD"
                  + "          AND m.status = io.pinkspider.global.enums.MissionStatus.OPEN) "
                    +
                    // QA-192/LUT-482: 길드 미션을 마스터가 종료/삭제해도 '지금 수행 중인 execution' 이 있는
                    // 참여자에게만 마지막 인증까지 노출한다. 이전에는 mp.status = IN_PROGRESS 로 판정했는데,
                    // 참여자 상태는 한 번이라도 진행하면 IN_PROGRESS 로 남아 종료된 미션 카드가 영구히
                    // 목록을 오염시켰다 (LUT-482). execution 기준이라 수행을 마치는 즉시 목록에서 사라진다.
                    // 수락만 한(ACCEPTED) 참여자나 일반 미션은 QA-175 의도대로 isDeleted/CANCELLED/COMPLETED 미션을
                    // 숨긴다.
                    "AND (     (m.type ="
                  + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType.GUILD"
                  + "      AND EXISTS (SELECT 1 FROM MissionExecution me                  WHERE"
                  + " me.participant = mp                  AND me.status ="
                  + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus.IN_PROGRESS))"
                  + "     OR (m.isDeleted = false         AND m.status NOT IN"
                  + " (io.pinkspider.global.enums.MissionStatus.COMPLETED,                         "
                  + "     io.pinkspider.global.enums.MissionStatus.CANCELLED)) ) ORDER BY CASE WHEN"
                  + " mp.userOrder IS NULL THEN 1 ELSE 0 END ASC, mp.userOrder ASC, CASE   WHEN"
                  + " m.isPinned = true THEN 1   WHEN m.guildId IS NOT NULL THEN 2   ELSE 3 END"
                  + " ASC, m.createdAt DESC")
    List<Mission> findByParticipantUserIdSorted(@Param("userId") String userId);

    // ========== Admin Internal API용 쿼리 ==========

    Page<Mission> findAllByIsDeletedFalseOrderByCreatedAtDesc(Pageable pageable);

    List<Mission> findBySource(MissionSource source);

    @Query(
            value =
                    "SELECT * FROM mission m WHERE m.is_deleted = false AND (:keyword IS NULL OR"
                        + " LOWER(CAST(m.title AS TEXT)) LIKE LOWER('%' || CAST(:keyword AS TEXT)"
                        + " || '%') OR LOWER(CAST(m.description AS TEXT)) LIKE LOWER('%' ||"
                        + " CAST(:keyword AS TEXT) || '%')) AND (:source IS NULL OR m.source ="
                        + " CAST(:source AS TEXT)) AND (:status IS NULL OR m.status = CAST(:status"
                        + " AS TEXT)) AND (:type IS NULL OR m.type = CAST(:type AS TEXT)) AND"
                        + " (:participationType IS NULL OR m.participation_type ="
                        + " CAST(:participationType AS TEXT)) AND (:creatorId IS NULL OR"
                        + " m.creator_id = CAST(:creatorId AS TEXT)) AND (:categoryId IS NULL OR"
                        + " m.category_id = :categoryId) ORDER BY m.created_at DESC",
            countQuery =
                    "SELECT COUNT(*) FROM mission m WHERE m.is_deleted = false AND (:keyword IS"
                        + " NULL OR LOWER(CAST(m.title AS TEXT)) LIKE LOWER('%' || CAST(:keyword AS"
                        + " TEXT) || '%') OR LOWER(CAST(m.description AS TEXT)) LIKE LOWER('%' ||"
                        + " CAST(:keyword AS TEXT) || '%')) AND (:source IS NULL OR m.source ="
                        + " CAST(:source AS TEXT)) AND (:status IS NULL OR m.status = CAST(:status"
                        + " AS TEXT)) AND (:type IS NULL OR m.type = CAST(:type AS TEXT)) AND"
                        + " (:participationType IS NULL OR m.participation_type ="
                        + " CAST(:participationType AS TEXT)) AND (:creatorId IS NULL OR"
                        + " m.creator_id = CAST(:creatorId AS TEXT)) AND (:categoryId IS NULL OR"
                        + " m.category_id = :categoryId)",
            nativeQuery = true)
    Page<Mission> searchMissionsAdmin(
            @Param("keyword") String keyword,
            @Param("source") String source,
            @Param("status") String status,
            @Param("type") String type,
            @Param("participationType") String participationType,
            @Param("creatorId") String creatorId,
            @Param("categoryId") Long categoryId,
            Pageable pageable);

    List<Mission> findBySourceAndParticipationType(
            MissionSource source, MissionParticipationType participationType);

    long countBySource(MissionSource source);

    long countBySourceAndParticipationType(
            MissionSource source, MissionParticipationType participationType);

    @Query("SELECT COUNT(m) FROM Mission m WHERE m.source = :source AND m.creatorId = :creatorId")
    long countBySourceAndCreatorId(
            @Param("source") MissionSource source, @Param("creatorId") String creatorId);

    /**
     * QA-143: 미션북 재추가 중복 검증. 같은 템플릿(base_mission_id)으로 만든 미션 중, 본인이 활성
     * 참여중(PENDING/ACCEPTED/IN_PROGRESS)인 것만 있는지 본다. 완료(COMPLETED), 이탈(WITHDRAWN), 실패(FAILED), 소프트
     * 삭제는 제외하여 종료된 미션이 재추가를 막지 않도록 한다.
     */
    @Query(
            "SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END FROM Mission m JOIN"
                + " MissionParticipant mp ON mp.mission = m WHERE m.baseMissionId = :templateId AND"
                + " m.creatorId = :creatorId AND m.isDeleted = false AND mp.userId = :creatorId AND"
                + " mp.status IN"
                + " (io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.PENDING,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.ACCEPTED,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.IN_PROGRESS)")
    boolean existsActiveByBaseMissionIdAndCreatorId(
            @Param("templateId") Long templateId, @Param("creatorId") String creatorId);

    /**
     * LUT-782: 추천 미션별 성과 — [추천 미션 ID, 만든(=시작한) 미션 수, 그중 한 번이라도 완료된 미션 수]. 원탭 시작은 생성과 시작이 한 트랜잭션이라
     * 미션이 있으면 시작한 것이다. 유저가 지운 미션은 세지 않는다.
     */
    @Query(
            value =
                    "SELECT m.recommended_mission_id, COUNT(*) AS started_count, COUNT(*) FILTER"
                            + " (WHERE EXISTS (SELECT 1 FROM mission_participant p JOIN"
                            + " mission_execution e ON e.participant_id = p.id WHERE p.mission_id ="
                            + " m.id AND e.status = 'COMPLETED')) AS completed_count FROM mission m"
                            + " WHERE m.recommended_mission_id IS NOT NULL GROUP BY"
                            + " m.recommended_mission_id",
            nativeQuery = true)
    List<Object[]> countRecommendedMissionStats();

    // QA-160: 템플릿 수정 시 이미 복제된 mission 인스턴스에 어드민 정책값을 전파.
    // duration/target/bonusExp 3종 cascade. expPerCompletion 은 template 컬럼이 없어 대상 아님.
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional(
            transactionManager = "missionTransactionManager")
    @Query(
            "UPDATE Mission m SET m.durationMinutes = :durationMinutes, "
                    + "m.targetDurationMinutes = :targetDurationMinutes, "
                    + "m.bonusExpOnFullCompletion = :bonusExpOnFullCompletion "
                    + "WHERE m.baseMissionId = :templateId AND m.isDeleted = false")
    int updateRewardFieldsByBaseMissionId(
            @Param("templateId") Long templateId,
            @Param("durationMinutes") Integer durationMinutes,
            @Param("targetDurationMinutes") Integer targetDurationMinutes,
            @Param("bonusExpOnFullCompletion") Integer bonusExpOnFullCompletion);

    /**
     * 활성 개인(PERSONAL) 미션 보유 개수 조회. 생성한 미션 중 본인이 현재 사용 중인(PENDING/ACCEPTED/IN_PROGRESS) 것만 카운트.
     * 완료(COMPLETED), 이탈(WITHDRAWN), 실패(FAILED), 소프트 삭제는 제외 → UI "나의 미션" 목록과 정의 일치.
     */
    @Query(
            "SELECT COUNT(m) FROM Mission m JOIN MissionParticipant mp ON mp.mission = m WHERE"
                + " m.creatorId = :creatorId AND m.type ="
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType.PERSONAL"
                + " AND m.isDeleted = false AND mp.userId = :creatorId AND mp.status IN"
                + " (io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.PENDING,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.ACCEPTED,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.IN_PROGRESS)")
    long countActivePersonalByCreatorId(@Param("creatorId") String creatorId);

    /**
     * LUT-282: 푸시 리마인더가 설정된 활성 개인 미션 조회 (리마인더 스케줄러 전용). 완료/취소/삭제 미션 제외 — DRAFT 포함 (개인 미션은 생성 직후
     * DRAFT 상태로 목록에 노출됨).
     *
     * <p>LUT-335: 개인 미션의 종료 여부는 Mission.status 가 아니라 생성자의 참가 상태에 기록된다 (완료 시 MissionParticipant 만
     * COMPLETED 로 전이, Mission 은 DRAFT 유지). Mission.status 만 보면 이미 완료해 "나의 미션" 목록에서 사라진 미션에도 리마인더가
     * 계속 발송되므로, {@link #countActivePersonalByCreatorId} 와 동일하게 참가 상태로 활성 여부를 판정한다.
     */
    @Query(
            "SELECT m FROM Mission m JOIN MissionParticipant mp ON mp.mission = m AND mp.userId ="
                + " m.creatorId WHERE m.reminderHour IS NOT NULL AND m.reminderDaysOfWeek IS NOT"
                + " NULL AND m.type ="
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType.PERSONAL"
                + " AND m.isDeleted = false AND m.status NOT IN"
                + " (io.pinkspider.global.enums.MissionStatus.COMPLETED,                     "
                + " io.pinkspider.global.enums.MissionStatus.CANCELLED) AND mp.status IN"
                + " (io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.PENDING,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.ACCEPTED,"
                + "                  "
                + " io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus.IN_PROGRESS)")
    List<Mission> findActiveReminderMissions();

    /** LUT-894 백필: 원문 언어가 비어 있는 미션을 ID 순으로 (대표 컬럼 제목·설명만, 삭제된 미션 포함) */
    @Query(
            "SELECT new io.pinkspider.global.translation.dto.SourceTextRow(m.id, m.title,"
                    + " m.description) FROM Mission m WHERE m.sourceLocale IS NULL AND m.id >"
                    + " :afterId ORDER BY m.id ASC")
    List<SourceTextRow> findSourceLocaleBackfillRows(
            @Param("afterId") Long afterId, Pageable pageable);

    /** LUT-894 백필: 아직 비어 있는 행에만 원문 언어를 넣는다 (일괄 UPDATE — modified_at 그대로) */
    @Modifying
    @Transactional(transactionManager = "missionTransactionManager")
    @Query(
            "UPDATE Mission m SET m.sourceLocale = :sourceLocale WHERE m.id IN :ids AND"
                    + " m.sourceLocale IS NULL")
    int fillSourceLocale(@Param("sourceLocale") String sourceLocale, @Param("ids") List<Long> ids);

    /** LUT-947: ids 중 지워지지 않은 미션 ID — 원문 없는 번역문 정리 */
    @Query(
            "SELECT m.id FROM Mission m WHERE m.id IN :ids AND (m.isDeleted IS NULL OR"
                    + " m.isDeleted = false)")
    List<Long> findLiveIds(@Param("ids") Collection<Long> ids);
}
