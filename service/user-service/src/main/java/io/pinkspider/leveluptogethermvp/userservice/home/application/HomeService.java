package io.pinkspider.leveluptogethermvp.userservice.home.application;

import io.pinkspider.global.enums.BannerType;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.GuildWithMemberCount;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.feign.admin.AdminBannerDto;
import io.pinkspider.global.feign.admin.AdminInternalFeignClient;
import io.pinkspider.global.translation.LocaleUtils;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.HomeBannerResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.MvpGuildResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.TodayPlayerResponse;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.UserStatus;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class HomeService {

    /** 홈 "오늘의 MVP" 표시 인원 */
    static final int TODAY_PLAYER_LIMIT = 5;

    private final AdminInternalFeignClient adminInternalFeignClient;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final UserRepository userRepository;
    private final MissionCategoryService missionCategoryService;
    private final GuildQueryFacade guildQueryFacadeService;

    /** 활성화된 배너 목록 조회 */
    public List<HomeBannerResponse> getActiveBanners() {
        List<AdminBannerDto> banners = adminInternalFeignClient.getActiveBanners();
        return banners.stream().map(HomeBannerResponse::from).collect(Collectors.toList());
    }

    /** 특정 유형의 활성화된 배너 목록 조회 */
    public List<HomeBannerResponse> getActiveBannersByType(BannerType bannerType) {
        List<AdminBannerDto> banners = adminInternalFeignClient.getBannersByType(bannerType.name());
        return banners.stream().map(HomeBannerResponse::from).collect(Collectors.toList());
    }

    /** MVP 목록 조회 (금일 00:00 ~ 24:00 기준 가장 경험치를 많이 획득한 사람 5명) */
    public List<TodayPlayerResponse> getTodayPlayers() {
        return getTodayPlayers(null, null);
    }

    /** MVP 목록 조회 - 다국어 지원 (타임존 미지정 시 기본값 사용) */
    public List<TodayPlayerResponse> getTodayPlayers(String locale) {
        return getTodayPlayers(locale, null);
    }

    /**
     * MVP 목록 조회 (금일 00:00 ~ 24:00 기준 가장 경험치를 많이 획득한 사람 5명) - 다국어 + 타임존 지원 N+1 문제 해결을 위해 배치 조회 사용
     * Redis 캐싱 적용 (5분 TTL)
     *
     * @param locale Accept-Language 헤더에서 추출한 locale (null이면 기본 한국어)
     * @param timezone 사용자 타임존 (null이면 기본 Asia/Seoul)
     */
    @Cacheable(
            value = "todayPlayers",
            key = "(#locale ?: 'ko') + '_' + (#timezone ?: 'Asia/Seoul')",
            cacheManager = "redisCacheManager")
    public List<TodayPlayerResponse> getTodayPlayers(String locale, String timezone) {
        // 사용자 타임존 기준 "오늘"을 UTC로 변환하여 DB 조회
        ZoneId userZone = ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
        LocalDate today = LocalDate.now(userZone);
        ZonedDateTime startZoned = today.atStartOfDay(userZone);
        ZonedDateTime endZoned = today.atTime(LocalTime.MAX).atZone(userZone);
        LocalDateTime startDate =
                startZoned.withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime();
        LocalDateTime endDate = endZoned.withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime();

        // 상위 5명 — 탈퇴 회원을 건너뛰어도 5명을 채우도록 후보는 2배로 뽑는다 (LUT-703)
        List<Object[]> topGainers =
                gamificationQueryFacadeService.findTopExpGainersByPeriod(
                        startDate, endDate, PageRequest.of(0, TODAY_PLAYER_LIMIT * 2));

        if (topGainers.isEmpty()) {
            return List.of();
        }

        // 1. 모든 사용자 ID 추출
        List<String> userIds =
                topGainers.stream().map(row -> (String) row[0]).collect(Collectors.toList());

        // 2. 배치 조회: 사용자 정보
        Map<String, Users> userMap =
                userRepository.findAllById(userIds).stream()
                        .collect(Collectors.toMap(Users::getId, u -> u));

        // 3. 배치 조회: 레벨 정보
        Map<String, Integer> levelMap = gamificationQueryFacadeService.getUserLevelMap(userIds);

        // 4. 배치 조회: 장착된 칭호
        Map<String, List<UserTitleDto>> titleMap =
                gamificationQueryFacadeService.getEquippedTitlesByUserIds(userIds);

        // 4-1. 배치 조회: 장착 아이템 희귀도 (LUT-424)
        Map<String, List<EquippedItemRarityDto>> itemRarityMap = loadEquippedItemRarities(userIds);

        // 5. 결과 조합
        List<TodayPlayerResponse> result = new ArrayList<>();
        int rank = 1;

        for (Object[] row : topGainers) {
            if (result.size() >= TODAY_PLAYER_LIMIT) {
                break;
            }
            String odayUserId = (String) row[0];
            Long earnedExp = ((Number) row[1]).longValue();

            Users user = userMap.get(odayUserId);
            if (!isDisplayable(user)) {
                continue; // 없는 유저·탈퇴 회원은 순위를 소비하지 않고 다음 후보로 (LUT-703)
            }

            Integer level = levelMap.getOrDefault(odayUserId, 1);
            TitleInfo titleInfo = buildTitleInfoFromList(titleMap.get(odayUserId), locale);

            result.add(
                    TodayPlayerResponse.of(
                            odayUserId,
                            user.getNickname(),
                            user.getPicture(),
                            level,
                            titleInfo.name(),
                            titleInfo.rarity(),
                            titleInfo.colorCode(),
                            titleInfo.leftTitle(),
                            titleInfo.leftRarity(),
                            titleInfo.leftColorCode(),
                            titleInfo.rightTitle(),
                            titleInfo.rightRarity(),
                            titleInfo.rightColorCode(),
                            earnedExp,
                            rank++,
                            itemRarityMap.getOrDefault(odayUserId, List.of()),
                            // LUT-905: 공개 국가(국기 표시를 켠 유저만)
                            user.getPublicCountryCode()));
        }

        markSubscribers(result);
        return result;
    }

    /**
     * 카테고리별 MVP 목록 조회 (하이브리드 선정) 1. Admin이 설정한 Featured Player 먼저 표시 2. 자동 선정 (금일 해당 카테고리에서 가장 경험치를
     * 많이 획득한 사람) 3. 중복 제거 후 최대 5명 반환
     */
    public List<TodayPlayerResponse> getTodayPlayersByCategory(Long categoryId) {
        return getTodayPlayersByCategory(categoryId, null, null);
    }

    /** 카테고리별 MVP 목록 조회 - 다국어 지원 (타임존 미지정 시 기본값 사용) */
    public List<TodayPlayerResponse> getTodayPlayersByCategory(Long categoryId, String locale) {
        return getTodayPlayersByCategory(categoryId, locale, null);
    }

    /**
     * 카테고리별 MVP 목록 조회 (하이브리드 선정) - 다국어 + 타임존 지원 Redis 캐싱 적용 (5분 TTL)
     *
     * @param categoryId 카테고리 ID
     * @param locale Accept-Language 헤더에서 추출한 locale (null이면 기본 한국어)
     * @param timezone 사용자 타임존 (null이면 기본 Asia/Seoul)
     */
    @Cacheable(
            value = "todayPlayersByCategory",
            key = "#categoryId + '_' + (#locale ?: 'ko') + '_' + (#timezone ?: 'Asia/Seoul')",
            cacheManager = "redisCacheManager")
    public List<TodayPlayerResponse> getTodayPlayersByCategory(
            Long categoryId, String locale, String timezone) {
        // 사용자 타임존 기준 "오늘"을 UTC로 변환하여 DB 조회
        ZoneId userZone = ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
        LocalDate today = LocalDate.now(userZone);
        ZonedDateTime startZoned = today.atStartOfDay(userZone);
        ZonedDateTime endZoned = today.atTime(LocalTime.MAX).atZone(userZone);
        LocalDateTime startDate =
                startZoned.withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime();
        LocalDateTime endDate = endZoned.withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime();

        List<TodayPlayerResponse> result = new ArrayList<>();
        Set<String> addedUserIds = new HashSet<>();
        int maxPlayers = 5;

        // 1. Admin Featured Players 먼저 조회 (배치 조회로 사용자별 개별 조회 N+1 방지)
        List<String> featuredUserIds =
                adminInternalFeignClient.getFeaturedPlayerUserIds(categoryId);
        appendTodayPlayersBatch(
                result,
                addedUserIds,
                featuredUserIds.stream().distinct().toList(),
                Map.of(),
                maxPlayers,
                locale);

        // 2. 자동 선정: 해당 카테고리에서 어제 가장 경험치 많이 획득한 사람
        if (result.size() < maxPlayers) {
            // 카테고리명 조회
            String categoryName;
            try {
                MissionCategoryResponse categoryResponse =
                        missionCategoryService.getCategory(categoryId);
                categoryName = categoryResponse.getName();
            } catch (Exception e) {
                categoryName = null;
            }

            if (categoryName != null) {
                int remaining = maxPlayers - result.size();
                List<Object[]> topGainers =
                        gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                                categoryName,
                                startDate,
                                endDate,
                                PageRequest.of(0, remaining + addedUserIds.size()));

                List<String> gainerUserIds =
                        topGainers.stream()
                                .map(row -> (String) row[0])
                                .filter(userId -> !addedUserIds.contains(userId))
                                .toList();
                Map<String, Long> expByUserId =
                        topGainers.stream()
                                .collect(
                                        Collectors.toMap(
                                                row -> (String) row[0],
                                                row -> ((Number) row[1]).longValue(),
                                                (a, b) -> a));

                appendTodayPlayersBatch(
                        result, addedUserIds, gainerUserIds, expByUserId, maxPlayers, locale);
            }
        }

        markSubscribers(result);
        return result;
    }

    /**
     * 후보 사용자들을 배치 조회(사용자/레벨/칭호)하여 TodayPlayerResponse 로 변환 후 result 에 추가. 존재하지 않는 사용자는 순위를 소비하지 않고
     * 건너뛴다 (기존 개별 조회 로직과 동일한 규칙).
     */
    private void appendTodayPlayersBatch(
            List<TodayPlayerResponse> result,
            Set<String> addedUserIds,
            List<String> candidateUserIds,
            Map<String, Long> expByUserId,
            int maxPlayers,
            String locale) {
        if (candidateUserIds.isEmpty() || result.size() >= maxPlayers) {
            return;
        }

        Map<String, Users> userMap =
                userRepository.findAllById(candidateUserIds).stream()
                        .collect(Collectors.toMap(Users::getId, u -> u));
        Map<String, Integer> levelMap =
                gamificationQueryFacadeService.getUserLevelMap(candidateUserIds);
        Map<String, List<UserTitleDto>> titleMap =
                gamificationQueryFacadeService.getEquippedTitlesByUserIds(candidateUserIds);
        Map<String, List<EquippedItemRarityDto>> itemRarityMap =
                loadEquippedItemRarities(candidateUserIds);

        for (String userId : candidateUserIds) {
            if (result.size() >= maxPlayers) break;
            if (addedUserIds.contains(userId)) continue;

            Users user = userMap.get(userId);
            if (!isDisplayable(user)) {
                continue; // 없는 유저·탈퇴 회원 제외 (LUT-703)
            }

            Integer level = levelMap.getOrDefault(userId, 1);
            TitleInfo titleInfo = buildTitleInfoFromList(titleMap.get(userId), locale);

            result.add(
                    TodayPlayerResponse.of(
                            userId,
                            user.getNickname(),
                            user.getPicture(),
                            level,
                            titleInfo.name(),
                            titleInfo.rarity(),
                            titleInfo.colorCode(),
                            titleInfo.leftTitle(),
                            titleInfo.leftRarity(),
                            titleInfo.leftColorCode(),
                            titleInfo.rightTitle(),
                            titleInfo.rightRarity(),
                            titleInfo.rightColorCode(),
                            expByUserId.getOrDefault(userId, 0L),
                            result.size() + 1,
                            itemRarityMap.getOrDefault(userId, List.of()),
                            // LUT-905: 공개 국가(국기 표시를 켠 유저만)
                            user.getPublicCountryCode()));
            addedUserIds.add(userId);
        }
    }

    /** LUT-703: 탈퇴(WITHDRAWN, 익명화) 회원은 홈 MVP 에 내보내지 않는다 — 경험치 이력은 남아 상위에 잡힐 수 있다 */
    private static boolean isDisplayable(Users user) {
        return user != null && user.getStatus() != UserStatus.WITHDRAWN;
    }

    /** LUT-424: 장착 아이템 희귀도 배치 조회 — 썸네일 표식용 데코 데이터라 실패해도 홈 응답은 유지한다. */
    private Map<String, List<EquippedItemRarityDto>> loadEquippedItemRarities(
            List<String> userIds) {
        try {
            return gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(userIds);
        } catch (Exception e) {
            log.warn("장착 아이템 희귀도 조회 실패 - 아이템 표식 없이 응답: {}", e.getMessage());
            return Map.of();
        }
    }

    /**
     * LUT-1037: MVP 목록의 구독자 여부(썸네일 테두리용)를 한 번에 채운다 — 완성된 목록의 유저로 조회 1번(카테고리 MVP 는 후보를 두 번에 나눠 붙이므로
     * 붙일 때마다가 아니라 끝에서 한 번). 피드·프로필과 같은 판정(활성·체험·유예 기간)이고, 표시 부가 정보라 실패해도 홈 응답은 유지한다(false). 값은 응답과
     * 함께 todayPlayers* 캐시에 들어간다.
     */
    private void markSubscribers(List<TodayPlayerResponse> players) {
        if (players.isEmpty()) {
            return;
        }
        try {
            List<String> userIds = players.stream().map(TodayPlayerResponse::getUserId).toList();
            Set<String> subscribedIds =
                    gamificationQueryFacadeService.getSubscribedUserIds(userIds);
            for (TodayPlayerResponse player : players) {
                player.setIsSubscriber(subscribedIds.contains(player.getUserId()));
            }
        } catch (Exception e) {
            log.warn("구독자 여부 조회 실패 - false 유지: {}", e.getMessage());
        }
    }

    /** MVP 길드 목록 조회 (기본 타임존) */
    public List<MvpGuildResponse> getMvpGuilds() {
        return getMvpGuilds(null);
    }

    /**
     * MVP 길드 목록 조회 (금일 00:00 ~ 24:00 기준 가장 경험치를 많이 획득한 길드 5개) - 타임존 지원 N+1 문제 해결을 위해 배치 조회 사용 Redis
     * 캐싱 적용 (5분 TTL)
     *
     * @param timezone 사용자 타임존 (null이면 기본 Asia/Seoul)
     */
    @Cacheable(
            value = "mvpGuilds",
            key = "#timezone ?: 'Asia/Seoul'",
            cacheManager = "redisCacheManager")
    public List<MvpGuildResponse> getMvpGuilds(String timezone) {
        // 사용자 타임존 기준 "오늘"을 UTC로 변환하여 DB 조회
        ZoneId userZone = ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
        LocalDate today = LocalDate.now(userZone);
        ZonedDateTime startZoned = today.atStartOfDay(userZone);
        ZonedDateTime endZoned = today.atTime(LocalTime.MAX).atZone(userZone);
        LocalDateTime startDate =
                startZoned.withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime();
        LocalDateTime endDate = endZoned.withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime();

        // 상위 5개 길드 조회
        List<Object[]> topGuilds =
                guildQueryFacadeService.getTopExpGuildsByPeriod(
                        startDate, endDate, PageRequest.of(0, 5));

        if (topGuilds.isEmpty()) {
            return List.of();
        }

        // 1. 모든 길드 ID 추출
        List<Long> guildIds =
                topGuilds.stream()
                        .map(row -> ((Number) row[0]).longValue())
                        .collect(Collectors.toList());

        // 2. 배치 조회: 길드 정보 + 멤버 수
        Map<Long, GuildWithMemberCount> guildMap =
                guildQueryFacadeService.getGuildsWithMemberCounts(guildIds).stream()
                        .collect(Collectors.toMap(GuildWithMemberCount::id, g -> g));

        // 3. 결과 조합
        List<MvpGuildResponse> result = new ArrayList<>();
        int rank = 1;

        for (Object[] row : topGuilds) {
            Long guildId = ((Number) row[0]).longValue();
            Long earnedExp = ((Number) row[1]).longValue();

            GuildWithMemberCount guild = guildMap.get(guildId);
            if (guild == null) {
                continue;
            }

            result.add(
                    MvpGuildResponse.of(
                            guildId,
                            guild.name(),
                            guild.imageUrl(),
                            guild.currentLevel(),
                            guild.memberCount(),
                            earnedExp,
                            rank++));
        }

        return result;
    }

    /**
     * 배치 조회된 칭호 리스트에서 TitleInfo 생성 (N+1 방지용)
     *
     * @param equippedTitles 사용자의 장착된 칭호 리스트 (null 가능)
     * @param locale Accept-Language 헤더에서 추출한 locale (null이면 기본 한국어)
     */
    private TitleInfo buildTitleInfoFromList(List<UserTitleDto> equippedTitles, String locale) {
        if (equippedTitles == null || equippedTitles.isEmpty()) {
            return new TitleInfo(null, null, null, null, null, null, null, null, null);
        }

        UserTitleDto leftUserTitle =
                equippedTitles.stream()
                        .filter(ut -> ut.equippedPosition() == TitlePosition.LEFT)
                        .findFirst()
                        .orElse(null);

        UserTitleDto rightUserTitle =
                equippedTitles.stream()
                        .filter(ut -> ut.equippedPosition() == TitlePosition.RIGHT)
                        .findFirst()
                        .orElse(null);

        // 로컬라이즈된 칭호 이름 가져오기
        String leftTitle =
                leftUserTitle != null ? getLocalizedTitleName(leftUserTitle, locale) : null;
        String rightTitle =
                rightUserTitle != null ? getLocalizedTitleName(rightUserTitle, locale) : null;

        // 개별 등급 및 색상 코드 추출
        TitleRarity leftRarity = leftUserTitle != null ? leftUserTitle.titleRarity() : null;
        TitleRarity rightRarity = rightUserTitle != null ? rightUserTitle.titleRarity() : null;
        String leftColorCode = leftUserTitle != null ? leftUserTitle.titleColorCode() : null;
        String rightColorCode = rightUserTitle != null ? rightUserTitle.titleColorCode() : null;

        // 가장 높은 등급 선택 (둘 중 하나만 있으면 그것 사용) - 기존 호환성 유지
        TitleRarity highestRarity = getHighestRarity(leftRarity, rightRarity);

        // 가장 높은 등급의 색상 코드 선택
        String highestColorCode = null;
        if (highestRarity != null) {
            if (leftRarity == highestRarity && leftUserTitle != null) {
                highestColorCode = leftColorCode;
            } else if (rightUserTitle != null) {
                highestColorCode = rightColorCode;
            }
        }

        String combinedTitle;
        if (leftTitle == null && rightTitle == null) {
            combinedTitle = null;
        } else if (leftTitle == null) {
            combinedTitle = rightTitle;
        } else if (rightTitle == null) {
            combinedTitle = leftTitle;
        } else {
            combinedTitle = leftTitle + " " + rightTitle;
        }

        return new TitleInfo(
                combinedTitle,
                highestRarity,
                highestColorCode,
                leftTitle,
                leftRarity,
                leftColorCode,
                rightTitle,
                rightRarity,
                rightColorCode);
    }

    /** 칭호의 로컬라이즈된 이름 반환 */
    private String getLocalizedTitleName(UserTitleDto userTitle, String locale) {
        if (userTitle == null) {
            return null;
        }
        return LocaleUtils.getLocalizedText(
                userTitle.titleName(),
                userTitle.titleNameEn(),
                userTitle.titleNameAr(),
                userTitle.titleNameJa(),
                userTitle.titleNameZh(),
                locale);
    }

    /** 두 등급 중 더 높은 등급 반환 */
    private TitleRarity getHighestRarity(TitleRarity r1, TitleRarity r2) {
        if (r1 == null) return r2;
        if (r2 == null) return r1;
        return r1.ordinal() > r2.ordinal() ? r1 : r2;
    }

    /** 칭호 정보 (이름, 등급, 색상 코드) - LEFT/RIGHT 개별 정보 포함 */
    private record TitleInfo(
            String name,
            TitleRarity rarity,
            String colorCode,
            String leftTitle,
            TitleRarity leftRarity,
            String leftColorCode,
            String rightTitle,
            TitleRarity rightRarity,
            String rightColorCode) {}
}
