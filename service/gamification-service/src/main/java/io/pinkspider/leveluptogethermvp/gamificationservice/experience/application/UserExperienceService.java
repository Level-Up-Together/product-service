package io.pinkspider.leveluptogethermvp.gamificationservice.experience.application;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.event.GuildCreationEligibleEvent;
import io.pinkspider.global.event.UserLevelUpEvent;
import io.pinkspider.global.facade.dto.DailyRewardDto;
import io.pinkspider.global.idempotency.IdempotencyKeys;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.event.AchievementCheckRequestedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.ExperienceHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserCategoryExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.domain.dto.UserExperienceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.ExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserCategoryExperienceRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.application.UserLevelConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.domain.entity.UserLevelConfig;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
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
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class UserExperienceService {

    // LUT-478: 길드 창설 가능 레벨 5 → 2 완화. 이 값은 3곳이 동기여야 한다 —
    // 여기(창설 가능 알림 임계값) / guild GuildService(창설 검증, LUT-386) / 웹 GuildHome.
    private static final int GUILD_CREATION_MIN_LEVEL = 2;

    private final UserExperienceRepository userExperienceRepository;
    private final DiamondService diamondService;
    private final ExperienceHistoryRepository experienceHistoryRepository;
    private final UserCategoryExperienceRepository userCategoryExperienceRepository;
    private final UserLevelConfigCacheService userLevelConfigCacheService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse addExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description) {
        return addExperience(userId, expAmount, sourceType, sourceId, description, null, null);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse addExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            String categoryName) {
        return addExperience(
                userId, expAmount, sourceType, sourceId, description, null, categoryName);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse addExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        return grantExperience(
                userId,
                expAmount,
                sourceType,
                sourceId,
                description,
                categoryId,
                categoryName,
                null);
    }

    /**
     * 멱등 키로 한 번만 지급한다(완료 Saga 지급 단계용). 같은 키의 지급 행이 이미 있으면 경험치를 다시 올리지 않고 그때 결과를 돌려준다 — 응답의 {@code
     * currentLevel} 은 그 지급 직후의 레벨, {@code expDeducted} 는 그 지급에서 갚은 누적 마이너스 경험치다(나머지 값은 지금 값). 레벨업
     * 이벤트·업적 판정도 다시 내지 않는다.
     *
     * <p>같은 키의 지급이 동시에 두 번 오면 유니크 인덱스({@code uk_exp_history_idempotency_key})가 한쪽의 이력 저장을 막고, 막힌 쪽
     * 트랜잭션은 통째로 롤백된다. 그 뒤의 재시도는 위의 "이미 지급"으로 끝난다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse addExperienceOnce(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName,
            String idempotencyKey) {
        requireIdempotencyKey(idempotencyKey);
        Optional<ExperienceHistory> granted =
                experienceHistoryRepository.findByIdempotencyKey(idempotencyKey);
        if (granted.isPresent()) {
            return alreadyGranted(userId, granted.get(), idempotencyKey);
        }
        return grantExperience(
                userId,
                expAmount,
                sourceType,
                sourceId,
                description,
                categoryId,
                categoryName,
                idempotencyKey);
    }

    private UserExperienceResponse alreadyGranted(
            String userId, ExperienceHistory granted, String idempotencyKey) {
        requireSameUser(userId, granted, idempotencyKey);
        UserExperience userExp = getOrCreateUserExperience(userId);
        UserExperienceResponse response =
                UserExperienceResponse.from(
                        userExp, getNextLevelRequiredExp(userExp.getCurrentLevel()));
        response.setExpDeducted(granted.getExpDeducted() == null ? 0 : granted.getExpDeducted());
        if (granted.getLevelAfter() != null) {
            response.setCurrentLevel(granted.getLevelAfter());
        }
        log.info(
                "경험치 지급 건너뜀(같은 키로 이미 지급): userId={}, key={}, historyId={}, amount={}",
                userId,
                idempotencyKey,
                granted.getId(),
                granted.getExpAmount());
        return response;
    }

    private UserExperienceResponse grantExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName,
            String idempotencyKey) {
        UserExperience userExp = getOrCreateUserExperience(userId);
        int levelBefore = userExp.getCurrentLevel();

        // LUT-860: 미션 경험치는 누적 마이너스 경험치(취소로 못 뺀 양)를 먼저 갚고 남은 만큼만 더한다.
        // 내역에는 원래 금액을 남긴다 — 취소 때 전체를 음수로 남겼으므로 기간 합계가 맞는다.
        int expDeducted =
                sourceType == ExpSourceType.MISSION_EXECUTION ? userExp.payDebt(expAmount) : 0;
        userExp.addExperience(expAmount - expDeducted);

        processLevelUp(userExp);

        int levelAfter = userExp.getCurrentLevel();

        ExperienceHistory history =
                ExperienceHistory.builder()
                        .userId(userId)
                        .sourceType(sourceType)
                        .sourceId(sourceId)
                        .expAmount(expAmount)
                        .description(description)
                        .categoryName(categoryName)
                        .levelBefore(levelBefore)
                        .levelAfter(levelAfter)
                        .expDeducted(expDeducted)
                        .idempotencyKey(idempotencyKey)
                        .build();
        experienceHistoryRepository.save(history);

        // 카테고리별 경험치 업데이트 (categoryId가 있을 때만)
        if (categoryId != null && expAmount > 0) {
            updateCategoryExperience(userId, categoryId, categoryName, expAmount);
        }

        if (levelAfter > levelBefore) {
            log.info("레벨 업! userId={}, {} -> {}", userId, levelBefore, levelAfter);

            // QA-220: 레벨업 다이아 지급 (달성 레벨당 1개, 중복 지급은 lastRewardedLevel 로 방지)
            diamondService.awardLevelUpDiamonds(userId, levelAfter);
            // 성장의 새싹은 LUT-607 부터 가입 즉시 지급(UserSignedUpEventListener) — 레벨업 트리거 없음

            // 레벨업 피드 프로젝션 이벤트 발행
            // LUT-634: 이전 레벨도 싣는다 — 탑 층 해제는 "이전 레벨 < 입장 레벨 <= 새 레벨" 로 판정(한 번에 여러 레벨 상승 대응)
            eventPublisher.publishEvent(
                    new UserLevelUpEvent(userId, levelBefore, levelAfter, userExp.getTotalExp()));

            // 프로필 캐시 무효화 + 스냅샷 동기화는 UserLevelUpProfileSyncListener에서 처리

            // 길드 창설 가능 레벨 도달 시 이벤트 발행
            if (levelAfter >= GUILD_CREATION_MIN_LEVEL && levelBefore < GUILD_CREATION_MIN_LEVEL) {
                eventPublisher.publishEvent(new GuildCreationEligibleEvent(userId, levelAfter));
                log.info("길드 창설 가능 레벨 도달: userId={}, level={}", userId, levelAfter);
            }
        }

        // 경험치/카테고리 경험치 업적 체크는 AFTER_COMMIT 리스너에서 수행한다.
        // (기존 인라인 체크는 REQUIRES_NEW 라 방금 지급된 경험치를 읽지 못해 판정이 다음 체크까지 지연됐음)
        List<String> checkDataSources =
                categoryId != null && expAmount > 0
                        ? List.of("USER_EXPERIENCE", "USER_CATEGORY_EXPERIENCE")
                        : List.of("USER_EXPERIENCE");
        eventPublisher.publishEvent(new AchievementCheckRequestedEvent(userId, checkDataSources));

        log.info(
                "경험치 획득: userId={}, amount={}, deducted={}, total={}, level={}, categoryId={}",
                userId,
                expAmount,
                expDeducted,
                userExp.getTotalExp(),
                userExp.getCurrentLevel(),
                categoryId);

        UserExperienceResponse response =
                UserExperienceResponse.from(
                        userExp, getNextLevelRequiredExp(userExp.getCurrentLevel()));
        response.setExpDeducted(expDeducted);
        return response;
    }

    /**
     * LUT-860: 오늘 완료한 미션 수행을 취소해 경험치를 되돌린다. 레벨은 내리지 않는다 — 현재 레벨 안의 경험치에서 빼고, 모자라면 남는 양을 누적 마이너스
     * 경험치로 쌓는다(다음 미션 지급에서 먼저 갚는다). 내역에는 {@code expAmount} 전체를 음수로 남겨 기간 랭킹·캘린더 합계가 바로 맞게 한다. 레벨이
     * 바뀌지 않으므로 이벤트는 내지 않는다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse cancelExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        UserExperience userExp = getOrCreateUserExperience(userId);
        int level = userExp.getCurrentLevel();

        int toDebt = userExp.cancelExperience(expAmount);

        if (expAmount > 0) {
            experienceHistoryRepository.save(
                    ExperienceHistory.builder()
                            .userId(userId)
                            .sourceType(sourceType)
                            .sourceId(sourceId)
                            .expAmount(-expAmount)
                            .description(description)
                            .categoryName(categoryName)
                            .levelBefore(level)
                            .levelAfter(level)
                            .build());
            if (categoryId != null) {
                subtractCategoryExperience(userId, categoryId, expAmount);
            }
        }

        log.info(
                "경험치 취소: userId={}, amount={}, toDebt={}, debt={}, total={}, level={}",
                userId,
                expAmount,
                toDebt,
                userExp.getExpDebt(),
                userExp.getTotalExp(),
                level);

        return UserExperienceResponse.from(userExp, getNextLevelRequiredExp(level));
    }

    /**
     * {@link #cancelExperience(String, int, ExpSourceType, Long, String, Long, String)} 와 같고, 같은
     * 트랜잭션에서 취소하는 지급의 멱등 키를 "사용 끝"으로 바꾼다 — 취소한 수행을 다시 완료할 때 같은 키로 다시 지급되게 한다. 키가 없는 지급(이 기능 전의
     * 지급·Saga 를 거치지 않은 자동 종료)이면 키 처리만 건너뛰고 그대로 취소한다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse cancelExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName,
            String grantIdempotencyKey) {
        if (grantIdempotencyKey != null && !grantIdempotencyKey.isBlank()) {
            releaseGrantKey(userId, grantIdempotencyKey);
        }
        return cancelExperience(
                userId, expAmount, sourceType, sourceId, description, categoryId, categoryName);
    }

    /**
     * {@link #addExperienceOnce} 로 지급한 경험치를 되돌린다(완료 Saga 보상용). 지급 행의 키를 "사용 끝"으로 바꾼 뒤, 그 행에 적힌 금액과
     * 갚은 누적 마이너스 경험치로 되돌린다. 키에 해당하는 지급이 없으면(이미 되돌렸거나 지급된 적이 없으면) 아무것도 하지 않는다.
     *
     * <p>키를 바꾸는 UPDATE 가 1행일 때만 되돌린다 — 되돌리기가 동시에 두 번 와도 한 번만 빠진다.
     *
     * @return 되돌렸으면 true
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public boolean revertExperienceGrant(
            String userId, String idempotencyKey, String description, Long categoryId) {
        requireIdempotencyKey(idempotencyKey);
        Optional<ExperienceHistory> released = releaseGrantKey(userId, idempotencyKey);
        if (released.isEmpty()) {
            log.info("경험치 환수 건너뜀(되돌릴 지급 없음): userId={}, key={}", userId, idempotencyKey);
            return false;
        }
        ExperienceHistory granted = released.get();
        subtractExperience(
                userId,
                granted.getExpAmount(),
                granted.getExpDeducted() == null ? 0 : granted.getExpDeducted(),
                granted.getSourceType(),
                granted.getSourceId(),
                description,
                categoryId,
                granted.getCategoryName());
        return true;
    }

    /** 지급 행의 멱등 키를 "사용 끝"으로 바꾼다. 이번 호출이 바꿨을 때만 그 지급 행을 돌려준다 */
    private Optional<ExperienceHistory> releaseGrantKey(String userId, String idempotencyKey) {
        Optional<ExperienceHistory> granted =
                experienceHistoryRepository.findByIdempotencyKey(idempotencyKey);
        if (granted.isEmpty()) {
            return Optional.empty();
        }
        ExperienceHistory row = granted.get();
        requireSameUser(userId, row, idempotencyKey);
        int released =
                experienceHistoryRepository.releaseIdempotencyKey(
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

    private static void requireSameUser(
            String userId, ExperienceHistory granted, String idempotencyKey) {
        if (!granted.getUserId().equals(userId)) {
            throw new IllegalStateException(
                    "idempotency key belongs to another user: " + idempotencyKey);
        }
    }

    /** LUT-860: 기간 안에 그 출처·출처 ID 로 기록된 경험치 순합 (지급 − 회수). 기록이 없으면 0. */
    public int sumExperienceBySource(
            String userId,
            ExpSourceType sourceType,
            Long sourceId,
            LocalDateTime fromUtc,
            LocalDateTime toUtcExclusive) {
        Long sum =
                experienceHistoryRepository.sumExpByUserIdAndSourceAndPeriod(
                        userId, sourceType, sourceId, fromUtc, toUtcExclusive);
        return sum == null ? 0 : sum.intValue();
    }

    /** 카테고리별 경험치 업데이트 */
    private void updateCategoryExperience(
            String userId, Long categoryId, String categoryName, int expAmount) {
        UserCategoryExperience categoryExp =
                userCategoryExperienceRepository
                        .findByUserIdAndCategoryId(userId, categoryId)
                        .orElseGet(
                                () ->
                                        UserCategoryExperience.create(
                                                userId, categoryId, categoryName, 0));

        categoryExp.addExperience(expAmount);

        // categoryName이 변경되었을 수 있으므로 업데이트
        if (categoryName != null && !categoryName.equals(categoryExp.getCategoryName())) {
            categoryExp.setCategoryName(categoryName);
        }

        userCategoryExperienceRepository.save(categoryExp);
        log.debug(
                "카테고리별 경험치 업데이트: userId={}, categoryId={}, categoryExp={}",
                userId,
                categoryId,
                categoryExp.getTotalExp());
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse getUserExperience(String userId) {
        UserExperience userExp = getOrCreateUserExperience(userId);
        return UserExperienceResponse.from(
                userExp, getNextLevelRequiredExp(userExp.getCurrentLevel()));
    }

    /** 사용자 레벨만 조회 (없으면 기본 1) */
    public int getUserLevel(String userId) {
        return userExperienceRepository
                .findByUserId(userId)
                .map(UserExperience::getCurrentLevel)
                .orElse(1);
    }

    /** 여러 사용자 레벨 배치 조회 */
    public Map<String, Integer> getUserLevelMap(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userExperienceRepository.findByUserIdIn(userIds).stream()
                .collect(
                        Collectors.toMap(
                                UserExperience::getUserId, UserExperience::getCurrentLevel));
    }

    /** 기간별 경험치 상위 사용자 조회 */
    public List<Object[]> findTopExpGainersByPeriod(
            LocalDateTime start, LocalDateTime end, Pageable pageable) {
        return experienceHistoryRepository.findTopExpGainersByPeriod(start, end, pageable);
    }

    /** 카테고리 + 기간별 경험치 상위 사용자 조회 */
    public List<Object[]> findTopExpGainersByCategoryAndPeriod(
            String categoryName, LocalDateTime start, LocalDateTime end, Pageable pageable) {
        return experienceHistoryRepository.findTopExpGainersByCategoryAndPeriod(
                categoryName, start, end, pageable);
    }

    /**
     * QA-217: 기간 내 일별 획득 경험치 합계 (사용자 타임존 날짜 버킷). 미션 캘린더가 출석·업적 보상 등 미션 외 경험치까지 포함해 MVP와 동일한 값을 표시하기
     * 위해 사용.
     */
    public Map<LocalDate, Long> getDailyExpSummary(
            String userId, LocalDateTime startUtc, LocalDateTime endUtc, String timezone) {
        String zone = "Asia/Seoul";
        if (timezone != null) {
            try {
                ZoneId.of(timezone);
                zone = timezone;
            } catch (Exception e) {
                log.warn("유효하지 않은 타임존, 기본값 사용: timezone={}", timezone);
            }
        }

        return experienceHistoryRepository
                .sumDailyExpByUserIdAndPeriod(userId, startUtc, endUtc, zone)
                .stream()
                .collect(
                        Collectors.toMap(
                                row -> ((java.sql.Date) row[0]).toLocalDate(),
                                row -> ((Number) row[1]).longValue()));
    }

    /** LUT-568: 기간 내 미션 외 보상 행(출석·일일 체크 미션 마일스톤) — 사용자 타임존 날짜·출처·출처 ID 단위 순합. 캘린더 날짜별 보상 행 표기용. */
    public List<DailyRewardDto> getDailyRewardSummary(
            String userId, LocalDateTime startUtc, LocalDateTime endUtc, String timezone) {
        String zone = resolveZone(timezone);

        return experienceHistoryRepository
                .findDailyRewardsByUserIdAndPeriod(userId, startUtc, endUtc, zone)
                .stream()
                .map(
                        row ->
                                new DailyRewardDto(
                                        ((java.sql.Date) row[0]).toLocalDate(),
                                        ExpSourceType.valueOf((String) row[1]),
                                        row[2] != null ? ((Number) row[2]).longValue() : null,
                                        ((Number) row[3]).longValue()))
                .toList();
    }

    private String resolveZone(String timezone) {
        if (timezone != null) {
            try {
                ZoneId.of(timezone);
                return timezone;
            } catch (Exception e) {
                log.warn("유효하지 않은 타임존, 기본값 사용: timezone={}", timezone);
            }
        }
        return "Asia/Seoul";
    }

    public Page<ExperienceHistory> getExperienceHistory(String userId, Pageable pageable) {
        return experienceHistoryRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperience getOrCreateUserExperience(String userId) {
        return userExperienceRepository
                .findByUserId(userId)
                .orElseGet(
                        () -> {
                            UserExperience newExp =
                                    UserExperience.builder()
                                            .userId(userId)
                                            .currentLevel(1)
                                            .currentExp(0)
                                            .totalExp(0)
                                            .build();
                            return userExperienceRepository.save(newExp);
                        });
    }

    private void processLevelUp(UserExperience userExp) {
        List<UserLevelConfig> levelConfigs = userLevelConfigCacheService.getAllLevelConfigs();
        if (levelConfigs.isEmpty()) {
            processLevelUpWithDefaultFormula(userExp);
            return;
        }

        while (true) {
            int currentLevel = userExp.getCurrentLevel();
            int nextLevel = currentLevel + 1;

            // 다음 레벨의 설정을 조회하여 필요 경험치 확인
            UserLevelConfig nextLevelConfig =
                    levelConfigs.stream()
                            .filter(lc -> lc.getLevel().equals(nextLevel))
                            .findFirst()
                            .orElse(null);

            // 다음 레벨 설정이 없으면 최대 레벨 도달
            if (nextLevelConfig == null) {
                break;
            }

            int requiredExp = nextLevelConfig.getRequiredExp();
            if (userExp.getCurrentExp() >= requiredExp) {
                userExp.levelUp(requiredExp);
            } else {
                break;
            }

            Integer maxLevel = userLevelConfigCacheService.getMaxLevel();
            if (maxLevel != null && userExp.getCurrentLevel() >= maxLevel) {
                break;
            }
        }
    }

    private void processLevelUpWithDefaultFormula(UserExperience userExp) {
        while (true) {
            int requiredExp = calculateDefaultRequiredExp(userExp.getCurrentLevel());
            if (userExp.getCurrentExp() >= requiredExp) {
                userExp.levelUp(requiredExp);
            } else {
                break;
            }
        }
    }

    private int calculateDefaultRequiredExp(int level) {
        return 100 + (level - 1) * 50;
    }

    /**
     * LUT-570: 다음 레벨(currentLevel + 1) 행의 required_exp — 레벨업 판정(processLevelUp)이 보는 행과 같다. 예전엔 현재
     * 레벨 행을 읽었는데 2~11 레벨이 전부 500 인 균일 곡선에선 드러나지 않았고, 새 초기 곡선에선 레벨 2 유저에게 50(레벨 2 비용)을 보여주며 실제로는
     * 150(레벨 3 비용)이 필요했다. 테이블이 비어 있으면 기본 공식, 다음 레벨 행이 없으면(최대 레벨) null.
     */
    private Integer getNextLevelRequiredExp(int currentLevel) {
        List<UserLevelConfig> configs = userLevelConfigCacheService.getAllLevelConfigs();
        if (configs == null || configs.isEmpty()) {
            return calculateDefaultRequiredExp(currentLevel);
        }
        return configs.stream()
                .filter(lc -> lc.getLevel() != null && lc.getLevel() == currentLevel + 1)
                .map(UserLevelConfig::getRequiredExp)
                .findFirst()
                .orElse(null);
    }

    public List<UserLevelConfig> getAllLevelConfigs() {
        return userLevelConfigCacheService.getAllLevelConfigs();
    }

    /**
     * 경험치 차감 (Saga 보상 트랜잭션용)
     *
     * @param userId 사용자 ID
     * @param expAmount 차감할 경험치
     * @param sourceType 출처 유형
     * @param sourceId 출처 ID
     * @param description 설명
     * @return 업데이트된 경험치 정보
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse subtractExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description) {
        return subtractExperience(userId, expAmount, sourceType, sourceId, description, null, null);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse subtractExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            String categoryName) {
        return subtractExperience(
                userId, expAmount, sourceType, sourceId, description, null, categoryName);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse subtractExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        return subtractExperience(
                userId, expAmount, 0, sourceType, sourceId, description, categoryId, categoryName);
    }

    /**
     * LUT-860: 지급을 되돌린다(완료 Saga 보상용). 지급 때 누적 마이너스 경험치로 갚은 양({@code expDeducted})은 다시 마이너스로 돌려놓고,
     * 실제로 받은 양({@code expAmount - expDeducted})만 뺀다. 내역·카테고리 경험치는 {@code expAmount} 전체로 되돌린다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceResponse subtractExperience(
            String userId,
            int expAmount,
            int expDeducted,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        UserExperience userExp = getOrCreateUserExperience(userId);
        int levelBefore = userExp.getCurrentLevel();

        int restoredDebt = Math.max(0, Math.min(expDeducted, expAmount));
        int actualAmount = expAmount - restoredDebt;
        userExp.addDebt(restoredDebt);

        // 경험치 차감
        int newCurrentExp = userExp.getCurrentExp() - actualAmount;
        int newTotalExp = userExp.getTotalExp() - actualAmount;

        // 레벨 다운 처리
        if (newCurrentExp < 0) {
            // 이전 레벨로 이동하면서 경험치 조정
            processLevelDown(userExp, newTotalExp);
        } else {
            userExp.setCurrentExp(newCurrentExp);
            userExp.setTotalExp(Math.max(0, newTotalExp));
        }

        int levelAfter = userExp.getCurrentLevel();

        // 히스토리 기록 (음수 경험치로 기록)
        ExperienceHistory history =
                ExperienceHistory.builder()
                        .userId(userId)
                        .sourceType(sourceType)
                        .sourceId(sourceId)
                        .expAmount(-expAmount) // 음수로 기록
                        .description(description)
                        .categoryName(categoryName)
                        .levelBefore(levelBefore)
                        .levelAfter(levelAfter)
                        .build();
        experienceHistoryRepository.save(history);

        // 카테고리별 경험치 차감 (categoryId가 있을 때만)
        if (categoryId != null && expAmount > 0) {
            subtractCategoryExperience(userId, categoryId, expAmount);
        }

        log.info(
                "경험치 차감: userId={}, amount={}, total={}, level: {} -> {}, categoryId={}",
                userId,
                expAmount,
                userExp.getTotalExp(),
                levelBefore,
                levelAfter,
                categoryId);

        return UserExperienceResponse.from(
                userExp, getNextLevelRequiredExp(userExp.getCurrentLevel()));
    }

    /** 카테고리별 경험치 차감 */
    private void subtractCategoryExperience(String userId, Long categoryId, int expAmount) {
        userCategoryExperienceRepository
                .findByUserIdAndCategoryId(userId, categoryId)
                .ifPresent(
                        categoryExp -> {
                            long newExp = Math.max(0, categoryExp.getTotalExp() - expAmount);
                            categoryExp.setTotalExp(newExp);
                            userCategoryExperienceRepository.save(categoryExp);
                            log.debug(
                                    "카테고리별 경험치 차감: userId={}, categoryId={}, categoryExp={}",
                                    userId,
                                    categoryId,
                                    newExp);
                        });
    }

    /** 레벨 다운 처리 (경험치 차감으로 인한) */
    private void processLevelDown(UserExperience userExp, int targetTotalExp) {
        List<UserLevelConfig> levelConfigs = userLevelConfigCacheService.getAllLevelConfigs();

        if (targetTotalExp <= 0) {
            userExp.setCurrentLevel(1);
            userExp.setCurrentExp(0);
            userExp.setTotalExp(0);
            return;
        }

        userExp.setTotalExp(targetTotalExp);

        // 누적 경험치 기반으로 레벨 재계산
        int newLevel = 1;
        int remainingExp = targetTotalExp;

        for (UserLevelConfig config : levelConfigs) {
            if (config.getCumulativeExp() != null && targetTotalExp >= config.getCumulativeExp()) {
                newLevel = config.getLevel();
                remainingExp = targetTotalExp - config.getCumulativeExp();
            } else if (config.getCumulativeExp() == null) {
                // 누적 경험치가 없으면 필요 경험치로 계산
                if (remainingExp >= config.getRequiredExp()) {
                    remainingExp -= config.getRequiredExp();
                    newLevel = config.getLevel() + 1;
                } else {
                    break;
                }
            }
        }

        userExp.setCurrentLevel(Math.max(1, newLevel));
        userExp.setCurrentExp(Math.max(0, remainingExp));
    }

    public UserLevelConfig createOrUpdateLevelConfig(
            Integer level, Integer requiredExp, Integer cumulativeExp) {
        return userLevelConfigCacheService.createOrUpdateLevelConfig(
                level, requiredExp, cumulativeExp);
    }
}
