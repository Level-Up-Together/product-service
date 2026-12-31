package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.enums.GuildExpSourceType;
import io.pinkspider.global.event.GuildLevelUpEvent;
import io.pinkspider.global.idempotency.IdempotencyKeys;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildExperienceResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildExperienceHistory;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.metaservice.guildlevelconfig.application.GuildLevelConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.guildlevelconfig.domain.entity.GuildLevelConfig;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.application.UserLevelConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.domain.entity.UserLevelConfig;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "guildTransactionManager")
public class GuildExperienceService {

    private final GuildRepository guildRepository;
    private final GuildLevelConfigCacheService guildLevelConfigCacheService;
    private final GuildExperienceHistoryRepository historyRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final UserLevelConfigCacheService userLevelConfigCacheService;
    private final ApplicationEventPublisher eventPublisher;
    private final GuildPointService guildPointService;

    @Transactional
    public GuildExperienceResponse addExperience(
            Long guildId,
            int expAmount,
            GuildExpSourceType sourceType,
            Long sourceId,
            String contributorId,
            String description) {
        return grantExperience(
                guildId, expAmount, sourceType, sourceId, contributorId, description, null);
    }

    /**
     * 멱등 키로 한 번만 지급한다(완료 Saga 지급 단계용). 같은 키의 지급 행이 이미 있으면 경험치도 활동 포인트도 다시 쌓지 않고 지금의 길드 경험치 정보를
     * 돌려준다. 레벨업 이벤트도 다시 내지 않는다.
     *
     * <p>같은 키의 지급이 동시에 두 번 오면 유니크 인덱스({@code uk_guild_exp_history_idempotency_key})가 한쪽의 이력 저장을 막고,
     * 막힌 쪽 트랜잭션은 통째로 롤백된다.
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildExperienceResponse addExperienceOnce(
            Long guildId,
            int expAmount,
            GuildExpSourceType sourceType,
            Long sourceId,
            String contributorId,
            String description,
            String idempotencyKey) {
        requireIdempotencyKey(idempotencyKey);
        Optional<GuildExperienceHistory> granted =
                historyRepository.findByIdempotencyKey(idempotencyKey);
        if (granted.isPresent()) {
            requireSameGuild(guildId, granted.get(), idempotencyKey);
            log.info(
                    "길드 경험치 지급 건너뜀(같은 키로 이미 지급): guildId={}, key={}, historyId={}",
                    guildId,
                    idempotencyKey,
                    granted.get().getId());
            return getGuildExperience(guildId);
        }
        return grantExperience(
                guildId,
                expAmount,
                sourceType,
                sourceId,
                contributorId,
                description,
                idempotencyKey);
    }

    private GuildExperienceResponse grantExperience(
            Long guildId,
            int expAmount,
            GuildExpSourceType sourceType,
            Long sourceId,
            String contributorId,
            String description,
            String idempotencyKey) {
        Guild guild =
                guildRepository
                        .findByIdAndIsActiveTrue(guildId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("길드를 찾을 수 없습니다: " + guildId));

        int levelBefore = guild.getCurrentLevel();

        guild.addExperience(expAmount);

        // LUT-483: 길드 미션 EXP 는 일간 활동 포인트로도 적립된다 (유저×일자 사다리, 누적 차분).
        // 레벨·랭킹의 기준은 포인트이므로 적립 직후 레벨을 재판정한다.
        if (sourceType == GuildExpSourceType.GUILD_MISSION_EXECUTION) {
            guildPointService.accruePoints(guild, contributorId, expAmount);
        }

        processLevelUp(guild);

        int levelAfter = guild.getCurrentLevel();

        GuildExperienceHistory history =
                GuildExperienceHistory.builder()
                        .guild(guild)
                        .sourceType(sourceType)
                        .sourceId(sourceId)
                        .contributorId(contributorId)
                        .expAmount(expAmount)
                        .description(description)
                        .levelBefore(levelBefore)
                        .levelAfter(levelAfter)
                        .idempotencyKey(idempotencyKey)
                        .build();
        historyRepository.save(history);

        if (levelAfter > levelBefore) {
            log.info("길드 레벨 업! guildId={}, {} -> {}", guildId, levelBefore, levelAfter);

            // 길드 레벨업 피드 프로젝션 이벤트 발행
            eventPublisher.publishEvent(
                    new GuildLevelUpEvent(contributorId, guildId, guild.getName(), levelAfter));
        }

        log.info(
                "길드 경험치 획득: guildId={}, amount={}, total={}, level={}",
                guildId,
                expAmount,
                guild.getTotalExp(),
                guild.getCurrentLevel());

        return getGuildExperienceInfo(guild);
    }

    public GuildExperienceResponse getGuildExperience(Long guildId) {
        Guild guild =
                guildRepository
                        .findByIdAndIsActiveTrue(guildId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("길드를 찾을 수 없습니다: " + guildId));

        return getGuildExperienceInfo(guild);
    }

    public Page<GuildExperienceHistory> getExperienceHistory(Long guildId, Pageable pageable) {
        return historyRepository.findByGuildIdOrderByCreatedAtDesc(guildId, pageable);
    }

    public List<GuildLevelConfig> getAllLevelConfigs() {
        return guildLevelConfigCacheService.getAllLevelConfigs();
    }

    /** 길드 레벨업에 필요한 경험치 계산 공식: 길드 인원수 * 해당 레벨의 유저 레벨업 필요 경험치 */
    public int calculateGuildRequiredExp(Long guildId, int level) {
        int memberCount = (int) guildMemberRepository.countActiveMembers(guildId);
        // 최소 1명으로 계산 (마스터만 있는 경우)
        memberCount = Math.max(1, memberCount);

        UserLevelConfig config = userLevelConfigCacheService.getLevelConfigByLevel(level);
        int userRequiredExp =
                config != null ? config.getRequiredExp() : calculateDefaultUserRequiredExp(level);

        return memberCount * userRequiredExp;
    }

    /** 유저 레벨업 기본 공식 (설정이 없을 경우) */
    private int calculateDefaultUserRequiredExp(int level) {
        return 100 + (level - 1) * 50;
    }

    /**
     * 길드 경험치 차감 (Saga 보상 트랜잭션용)
     *
     * @param guildId 길드 ID
     * @param expAmount 차감할 경험치
     * @param sourceType 출처 유형
     * @param sourceId 출처 ID
     * @param contributorId 기여자 ID
     * @param description 설명
     * @return 업데이트된 길드 경험치 정보
     */
    @Transactional
    public GuildExperienceResponse subtractExperience(
            Long guildId,
            int expAmount,
            GuildExpSourceType sourceType,
            Long sourceId,
            String contributorId,
            String description) {
        Guild guild =
                guildRepository
                        .findByIdAndIsActiveTrue(guildId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("길드를 찾을 수 없습니다: " + guildId));

        int levelBefore = guild.getCurrentLevel();

        // 경험치 차감 (Saga 보상 트랜잭션용 EXP 정정).
        // LUT-483: 레벨·랭킹의 기준이 포인트로 전환되어 EXP 차감은 레벨에 영향을 주지 않는다.
        // 포인트는 정책상 단조 증가만 하므로(회수 없음) 여기서 건드리지 않는다.
        guild.setCurrentExp(Math.max(0, guild.getCurrentExp() - expAmount));
        guild.setTotalExp(Math.max(0, guild.getTotalExp() - expAmount));

        int levelAfter = guild.getCurrentLevel();

        // 히스토리 기록 (음수 경험치로 기록)
        GuildExperienceHistory history =
                GuildExperienceHistory.builder()
                        .guild(guild)
                        .sourceType(sourceType)
                        .sourceId(sourceId)
                        .contributorId(contributorId)
                        .expAmount(-expAmount) // 음수로 기록
                        .description(description)
                        .levelBefore(levelBefore)
                        .levelAfter(levelAfter)
                        .build();
        historyRepository.save(history);

        log.info(
                "길드 경험치 차감: guildId={}, amount={}, total={}, level: {} -> {}",
                guildId,
                expAmount,
                guild.getTotalExp(),
                levelBefore,
                levelAfter);

        return getGuildExperienceInfo(guild);
    }

    /**
     * {@link #addExperienceOnce} 로 지급한 길드 경험치를 되돌린다(완료 Saga 보상용, {@link #subtractExperience} 와 같은
     * 계산 — 활동 포인트는 건드리지 않는다). 지급 행의 키를 "사용 끝"으로 바꾼 뒤 그 행에 적힌 금액을 뺀다. 키에 해당하는 지급이 없으면(이미 되돌렸거나 지급된
     * 적이 없으면) 아무것도 하지 않는다.
     *
     * <p>길드 행에는 버전 칸이 없다. 그래서 키를 바꾸는 UPDATE 가 1행일 때만 되돌린다 — 되돌리기가 동시에 두 번 와도 한 번만 빠진다.
     *
     * @return 되돌렸으면 true
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public boolean revertExperienceGrant(Long guildId, String idempotencyKey, String description) {
        requireIdempotencyKey(idempotencyKey);
        Optional<GuildExperienceHistory> released = releaseGrantKey(guildId, idempotencyKey);
        if (released.isEmpty()) {
            log.info("길드 경험치 환수 건너뜀(되돌릴 지급 없음): guildId={}, key={}", guildId, idempotencyKey);
            return false;
        }
        GuildExperienceHistory granted = released.get();
        subtractExperience(
                guildId,
                granted.getExpAmount(),
                granted.getSourceType(),
                granted.getSourceId(),
                granted.getContributorId(),
                description);
        return true;
    }

    /**
     * {@link #cancelMissionExperience(Long, int, Long, String, String, java.time.LocalDateTime)} 와
     * 같고, 같은 트랜잭션에서 취소하는 지급의 멱등 키를 "사용 끝"으로 바꾼다 — 취소한 수행을 다시 완료할 때 같은 키로 다시 지급되게 한다. 키가 없는 지급이면 키
     * 처리만 건너뛰고 그대로 취소한다.
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildExperienceResponse cancelMissionExperience(
            Long guildId,
            int expAmount,
            Long sourceId,
            String contributorId,
            String description,
            java.time.LocalDateTime completedAtUtc,
            String grantIdempotencyKey) {
        if (grantIdempotencyKey != null && !grantIdempotencyKey.isBlank()) {
            releaseGrantKey(guildId, grantIdempotencyKey);
        }
        return cancelMissionExperience(
                guildId, expAmount, sourceId, contributorId, description, completedAtUtc);
    }

    /** 지급 행의 멱등 키를 "사용 끝"으로 바꾼다. 이번 호출이 바꿨을 때만 그 지급 행을 돌려준다 */
    private Optional<GuildExperienceHistory> releaseGrantKey(Long guildId, String idempotencyKey) {
        Optional<GuildExperienceHistory> granted =
                historyRepository.findByIdempotencyKey(idempotencyKey);
        if (granted.isEmpty()) {
            return Optional.empty();
        }
        GuildExperienceHistory row = granted.get();
        requireSameGuild(guildId, row, idempotencyKey);
        int released =
                historyRepository.releaseIdempotencyKey(
                        row.getId(),
                        idempotencyKey,
                        IdempotencyKeys.released(idempotencyKey, row.getId()));
        return released == 1 ? granted : Optional.empty();
    }

    private static void requireIdempotencyKey(String idempotencyKey) {
        if (!IdempotencyKeys.isValid(idempotencyKey)) {
            throw new IllegalArgumentException("invalid idempotency key: " + idempotencyKey);
        }
    }

    private static void requireSameGuild(
            Long guildId, GuildExperienceHistory granted, String idempotencyKey) {
        if (!granted.getGuild().getId().equals(guildId)) {
            throw new IllegalStateException(
                    "idempotency key belongs to another guild: " + idempotencyKey);
        }
    }

    /**
     * LUT-860: 완료한 길드 미션 수행을 취소해 길드 경험치와 그 수행으로 쌓인 활동 포인트를 되돌린다. Saga 보상({@link
     * #subtractExperience})과 달리 포인트도 뺀다 — 취소한 수행이 길드 랭킹에 남지 않게 한다. 길드 레벨은 내리지 않는다. 내역에는 수행 경험치의 음수
     * 행으로 남긴다({@code guild_experience_history.source_type} 에 CHECK 제약이 있어 새 값을 만들지 않았다).
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildExperienceResponse cancelMissionExperience(
            Long guildId,
            int expAmount,
            Long sourceId,
            String contributorId,
            String description,
            java.time.LocalDateTime completedAtUtc) {
        Guild guild =
                guildRepository
                        .findByIdAndIsActiveTrue(guildId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("길드를 찾을 수 없습니다: " + guildId));

        int level = guild.getCurrentLevel();
        guild.setCurrentExp(Math.max(0, guild.getCurrentExp() - expAmount));
        guild.setTotalExp(Math.max(0, guild.getTotalExp() - expAmount));

        historyRepository.save(
                GuildExperienceHistory.builder()
                        .guild(guild)
                        .sourceType(GuildExpSourceType.GUILD_MISSION_EXECUTION)
                        .sourceId(sourceId)
                        .contributorId(contributorId)
                        .expAmount(-expAmount)
                        .description(description)
                        .levelBefore(level)
                        .levelAfter(level)
                        .build());

        int revokedPoints =
                completedAtUtc == null
                        ? 0
                        : guildPointService.revokePoints(
                                guild,
                                contributorId,
                                expAmount,
                                GuildPointService.pointDateOf(completedAtUtc));

        log.info(
                "길드 경험치 취소: guildId={}, amount={}, total={}, -{}점",
                guildId,
                expAmount,
                guild.getTotalExp(),
                revokedPoints);

        return getGuildExperienceInfo(guild);
    }

    public GuildLevelConfig createOrUpdateLevelConfig(
            Integer level,
            Integer requiredExp,
            Integer cumulativeExp,
            Integer maxMembers,
            String title,
            String description) {
        return guildLevelConfigCacheService.createOrUpdateLevelConfig(
                level, requiredExp, cumulativeExp, maxMembers, title, description);
    }

    /** 그 레벨의 누적 포인트 기준 — 설정이 없거나 값이 비었으면 null */
    private static Integer cumulativePointOf(List<GuildLevelConfig> levelConfigs, int level) {
        if (levelConfigs == null) {
            return null;
        }
        for (GuildLevelConfig config : levelConfigs) {
            if (config.getLevel() != null && config.getLevel() == level) {
                return config.getCumulativePoint();
            }
        }
        return null;
    }

    /**
     * 길드 레벨/현재 포인트 재계산.
     *
     * <p>QA-204: 어드민 설정(guild_level_config)을 단일 기준으로 레벨을 계산한다. LUT-483: 레벨 기준을 누적 경험치(totalExp) →
     * 누적 활동 포인트(totalPoint)로 전환. 누적 EXP 는 카테고리별 하루 획득 총량 차이로 순위·레벨이 편향되므로, 상한 있는 일간 포인트 사다리의
     * 누적값(cumulative_point)으로 판정한다. EXP 필드(currentExp/totalExp)는 표기용으로만 유지되며 레벨과 무관해진다.
     */
    private void processLevelUp(Guild guild) {
        List<GuildLevelConfig> levelConfigs = guildLevelConfigCacheService.getAllLevelConfigs();
        int totalPoint = Math.max(0, guild.getTotalPoint());

        int newLevel = 1;
        int cumulativeForLevel = 0;
        if (levelConfigs != null) {
            for (GuildLevelConfig config : levelConfigs) {
                Integer level = config.getLevel();
                Integer cumulative = config.getCumulativePoint();
                if (level != null
                        && cumulative != null
                        && level > newLevel
                        && totalPoint >= cumulative) {
                    newLevel = level;
                    cumulativeForLevel = cumulative;
                }
            }
        }

        // LUT-534: 포인트는 단조 증가만 하므로 레벨도 내려가지 않는다. 설정 캐시가 스테일(cumulativePoint 없는
        // 옛 직렬화본)이거나 어드민이 임계값을 올려도 기존 레벨은 유지한다 — prod 에서 TTL 없는 Redis 캐시가
        // LUT-483 컬럼 추가 전 JSON 을 돌려줘 활성 길드가 3→1 로 강등된 사고의 재발 방지.
        int currentLevel = guild.getCurrentLevel();
        if (newLevel < currentLevel) {
            Integer currentLevelCumulative = cumulativePointOf(levelConfigs, currentLevel);
            if (currentLevelCumulative != null) {
                // LUT-860: 설정은 멀쩡한데 포인트가 현재 레벨 기준 밑이다 — 길드 미션 수행 취소로 포인트를 뺐거나 어드민이 기준을 올린
                // 정상 경우. 레벨은 유지하고, 레벨 안 포인트는 기준을 다시 넘을 때까지 0 으로 둔다(안 맞추면 적립마다 1·2·3 으로 어긋난다).
                guild.setCurrentPoint(Math.max(0, totalPoint - currentLevelCumulative));
                log.debug(
                        "길드 포인트가 현재 레벨 기준 밑이라 레벨을 유지합니다: guildId={}, level={}, totalPoint={},"
                                + " required={}",
                        guild.getId(),
                        currentLevel,
                        totalPoint,
                        currentLevelCumulative);
                return;
            }
            // 현재 레벨의 기준값을 읽지 못했다 = 설정 캐시가 스테일하다는 신호(LUT-534)
            log.warn(
                    "길드 레벨 재판정 결과가 현재 레벨보다 낮아 유지합니다: guildId={}, current={}, computed={},"
                            + " totalPoint={}, configs={}",
                    guild.getId(),
                    currentLevel,
                    newLevel,
                    totalPoint,
                    levelConfigs == null ? 0 : levelConfigs.size());
            return;
        }

        guild.setCurrentLevel(Math.max(1, newLevel));
        guild.setCurrentPoint(Math.max(0, totalPoint - cumulativeForLevel));

        // LUT-526: 레벨 정원 = 기본 인원(10) + (길드 레벨 - 1). 레벨당 +1, 관리자 per-level 설정보다 공식 우선.
        // LUT-962: 정원 = 레벨 정원 + 추가 정원(어드민이 길드마다 정한 값) — 레벨이 올라도 추가 정원은 그대로 얹는다.
        // 위의 강등하지 않는 두 경로는 레벨이 그대로라 정원도 손대지 않는다(다시 판정한 낮은 레벨로 정원을 줄이지 않는다).
        guild.recalculateMaxMembers();
    }

    private GuildExperienceResponse getGuildExperienceInfo(Guild guild) {
        GuildLevelConfig levelConfig =
                guildLevelConfigCacheService.getLevelConfigByLevel(guild.getCurrentLevel());

        // QA-204: 다음 레벨까지 필요한 경험치는 어드민 설정(required_exp)을 사용한다.
        // 기존 "인원수 × 유저 레벨 필요 경험치" 공식은 어드민 설정과 어긋났다.
        int requiredExp =
                levelConfig != null && levelConfig.getRequiredExp() != null
                        ? levelConfig.getRequiredExp()
                        : calculateDefaultUserRequiredExp(guild.getCurrentLevel());

        String levelTitle =
                levelConfig != null ? levelConfig.getTitle() : "Lv." + guild.getCurrentLevel();

        return GuildExperienceResponse.from(guild, requiredExp, levelTitle);
    }
}
