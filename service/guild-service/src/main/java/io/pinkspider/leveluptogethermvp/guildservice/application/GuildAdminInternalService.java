package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildAdminPageResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildAdminResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildMemberAdminResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildStatisticsAdminResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildStatisticsAdminResponse.DailyCountDto;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin Internal API 전용 길드 서비스 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true, transactionManager = "guildTransactionManager")
public class GuildAdminInternalService {

    private final GuildRepository guildRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final MissionCategoryService missionCategoryService;
    private final UserQueryFacade userQueryFacadeService;
    private final GuildExtraMaxMembersProperties extraMaxMembersProperties;

    public GuildAdminPageResponse searchGuilds(
            String keyword,
            Long categoryId,
            Boolean isActive,
            String visibility,
            Pageable pageable) {
        return searchGuilds(keyword, categoryId, null, isActive, visibility, pageable);
    }

    /** 멀티 카테고리 필터 지원 — categoryIds 우선, 없으면 단일 categoryId 사용 (하위 호환) */
    public GuildAdminPageResponse searchGuilds(
            String keyword,
            Long categoryId,
            List<Long> categoryIds,
            Boolean isActive,
            String visibility,
            Pageable pageable) {
        GuildVisibility guildVisibility =
                visibility != null ? GuildVisibility.valueOf(visibility) : null;

        List<Long> effectiveCategoryIds =
                categoryIds != null && !categoryIds.isEmpty()
                        ? categoryIds
                        : (categoryId != null ? List.of(categoryId) : List.of());
        boolean hasCategoryFilter = !effectiveCategoryIds.isEmpty();

        Page<Guild> guilds =
                guildRepository.searchGuildsForAdmin(
                        keyword,
                        hasCategoryFilter,
                        hasCategoryFilter ? effectiveCategoryIds : List.of(-1L),
                        isActive,
                        guildVisibility,
                        pageable);

        Map<Long, MissionCategoryResponse> categoryMap = getCategoryMap();
        Map<Long, Integer> memberCountMap =
                getMemberCountMap(
                        guilds.getContent().stream()
                                .map(Guild::getId)
                                .collect(Collectors.toList()));
        Map<String, String> masterNicknameMap =
                getMasterNicknameMap(
                        guilds.getContent().stream()
                                .map(Guild::getMasterId)
                                .filter(id -> id != null)
                                .distinct()
                                .collect(Collectors.toList()));

        Page<GuildAdminResponse> responsePage =
                guilds.map(
                        guild -> {
                            MissionCategoryResponse category =
                                    categoryMap.get(guild.getCategoryId());
                            int memberCount = memberCountMap.getOrDefault(guild.getId(), 0);
                            String masterNickname =
                                    guild.getMasterId() != null
                                            ? masterNicknameMap.get(guild.getMasterId())
                                            : null;
                            return GuildAdminResponse.from(
                                    guild,
                                    memberCount,
                                    category != null ? category.getName() : null,
                                    category != null ? category.getIcon() : null,
                                    masterNickname);
                        });

        return GuildAdminPageResponse.from(responsePage);
    }

    public GuildAdminResponse getGuild(Long id) {
        Guild guild =
                guildRepository
                        .findById(id)
                        .orElseThrow(() -> new CustomException("404", "error.guild.not_found"));

        MissionCategoryResponse category = getCategoryById(guild.getCategoryId());
        int memberCount = (int) guildMemberRepository.countActiveMembers(guild.getId());
        String masterNickname = getMasterNickname(guild.getMasterId());

        return GuildAdminResponse.from(
                guild,
                memberCount,
                category != null ? category.getName() : null,
                category != null ? category.getIcon() : null,
                masterNickname);
    }

    /** 신고 처리(CONTENT_DELETED on GUILD)로 길드 차단. 후속 멤버/콘텐츠 정리는 운영자가 수동. */
    @Transactional(transactionManager = "guildTransactionManager")
    public void banFromReport(Long guildId, String reason) {
        Guild guild =
                guildRepository
                        .findById(guildId)
                        .orElseThrow(() -> new CustomException("404", "error.guild.not_found"));
        guild.banFromReport(reason);
        guildRepository.save(guild);
        log.info("길드 차단 (신고 처리): guildId={}, reason={}", guildId, reason);
    }

    public GuildStatisticsAdminResponse getStatistics() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfToday = LocalDate.now().atStartOfDay();
        LocalDateTime startOfWeek = LocalDate.now().minusDays(7).atStartOfDay();
        LocalDateTime startOfMonth = LocalDate.now().minusDays(30).atStartOfDay();

        long totalGuilds = guildRepository.count();
        long activeGuilds = guildRepository.countByIsActiveTrue();
        long inactiveGuilds = guildRepository.countByIsActiveFalse();
        long publicGuilds = guildRepository.countByVisibility(GuildVisibility.PUBLIC);
        long privateGuilds = guildRepository.countByVisibility(GuildVisibility.PRIVATE);

        long newGuildsToday = guildRepository.countByCreatedAtAfter(startOfToday);
        long newGuildsThisWeek = guildRepository.countByCreatedAtAfter(startOfWeek);
        long newGuildsThisMonth = guildRepository.countByCreatedAtAfter(startOfMonth);

        Map<Long, MissionCategoryResponse> categoryMap = getCategoryMap();
        List<Object[]> categoryStats = guildRepository.countGuildsByCategory();
        Map<String, Long> guildsByCategory = new HashMap<>();
        for (Object[] stat : categoryStats) {
            Long categoryId = (Long) stat[0];
            Long count = (Long) stat[1];
            MissionCategoryResponse category = categoryMap.get(categoryId);
            String categoryName = category != null ? category.getName() : "Unknown";
            guildsByCategory.put(categoryName, count);
        }

        List<Object[]> dailyStats = guildRepository.countDailyNewGuilds(startOfMonth, now);
        List<DailyCountDto> dailyNewGuilds =
                dailyStats.stream()
                        .map(
                                stat ->
                                        DailyCountDto.builder()
                                                .date(stat[0].toString())
                                                .count((Long) stat[1])
                                                .build())
                        .collect(Collectors.toList());

        return GuildStatisticsAdminResponse.builder()
                .totalGuilds(totalGuilds)
                .activeGuilds(activeGuilds)
                .inactiveGuilds(inactiveGuilds)
                .publicGuilds(publicGuilds)
                .privateGuilds(privateGuilds)
                .newGuildsToday(newGuildsToday)
                .newGuildsThisWeek(newGuildsThisWeek)
                .newGuildsThisMonth(newGuildsThisMonth)
                .guildsByCategory(guildsByCategory)
                .dailyNewGuilds(dailyNewGuilds)
                .build();
    }

    public List<GuildMemberAdminResponse> getGuildMembers(Long guildId) {
        if (!guildRepository.existsById(guildId)) {
            throw new CustomException("404", "error.guild.not_found");
        }

        List<GuildMember> members =
                guildMemberRepository.findByGuildIdAndStatus(
                        guildId,
                        io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus
                                .ACTIVE);

        List<String> userIds =
                members.stream()
                        .map(GuildMember::getUserId)
                        .distinct()
                        .collect(Collectors.toList());
        Map<String, UserProfileInfo> profileMap = userQueryFacadeService.getUserProfiles(userIds);

        return members.stream()
                .map(
                        member -> {
                            UserProfileInfo profile = profileMap.get(member.getUserId());
                            return GuildMemberAdminResponse.from(
                                    member,
                                    profile != null ? profile.nickname() : null,
                                    profile != null ? profile.picture() : null);
                        })
                .collect(Collectors.toList());
    }

    @Transactional(transactionManager = "guildTransactionManager")
    public GuildAdminResponse toggleActive(Long id) {
        Guild guild =
                guildRepository
                        .findById(id)
                        .orElseThrow(() -> new CustomException("404", "error.guild.not_found"));

        guild.setIsActive(!guild.getIsActive());
        Guild saved = guildRepository.save(guild);
        log.info("길드 활성 상태 변경: id={}, isActive={}", id, saved.getIsActive());

        MissionCategoryResponse category = getCategoryById(guild.getCategoryId());
        int memberCount = (int) guildMemberRepository.countActiveMembers(guild.getId());
        String masterNickname = getMasterNickname(guild.getMasterId());

        return GuildAdminResponse.from(
                saved,
                memberCount,
                category != null ? category.getName() : null,
                category != null ? category.getIcon() : null,
                masterNickname);
    }

    /**
     * LUT-962: 길드의 추가 정원을 정한다. 정원({@code max_members}) = 레벨 정원 + 추가 정원이고, 가입·초대의 정원 검사가 읽는 {@code
     * max_members} 도 이 자리에서 다시 계산한다.
     *
     * <p>거절은 {@link GuildCapacityException} — 값이 비었거나 범위(0 ~ {@code guild.extra-max-members.max}) 밖
     * 400 {@code 040102}, 길드 없음 404 {@code 040101}, 새 정원이 지금 활성 길드원 수보다 작음 400 {@code 040103}(늘리든
     * 줄이든 같다 — 저장한 뒤에는 늘 "정원 ≥ 길드원 수"다). 비활성·차단 길드에도 정할 수 있다(상세 조회·활성 토글과 같은 범위).
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildAdminResponse updateExtraMaxMembers(Long id, Integer extraMaxMembers) {
        int max = extraMaxMembersProperties.getMax();
        if (extraMaxMembers == null
                || extraMaxMembers < GuildCapacityException.MIN_EXTRA_MAX_MEMBERS
                || extraMaxMembers > max) {
            throw GuildCapacityException.extraOutOfRange(max);
        }

        Guild guild =
                guildRepository.findById(id).orElseThrow(GuildCapacityException::guildNotFound);

        int memberCount = (int) guildMemberRepository.countActiveMembers(guild.getId());
        int levelMaxMembers = guild.levelMaxMembers();
        if (levelMaxMembers + extraMaxMembers < memberCount) {
            throw GuildCapacityException.belowMemberCount(
                    memberCount, levelMaxMembers, extraMaxMembers);
        }

        int extraBefore = guild.extraMaxMembersOrZero();
        Integer maxBefore = guild.getMaxMembers();
        guild.changeExtraMaxMembers(extraMaxMembers);
        Guild saved = guildRepository.save(guild);
        log.info(
                "길드 추가 정원 변경: id={}, extra {} -> {}, maxMembers {} -> {}, level={}, members={}",
                id,
                extraBefore,
                saved.extraMaxMembersOrZero(),
                maxBefore,
                saved.getMaxMembers(),
                saved.getCurrentLevel(),
                memberCount);

        MissionCategoryResponse category = getCategoryById(saved.getCategoryId());
        String masterNickname = getMasterNickname(saved.getMasterId());

        return GuildAdminResponse.from(
                saved,
                memberCount,
                category != null ? category.getName() : null,
                category != null ? category.getIcon() : null,
                masterNickname);
    }

    public Map<Long, String> getGuildNamesByIds(List<Long> guildIds) {
        if (guildIds == null || guildIds.isEmpty()) {
            return new HashMap<>();
        }
        return guildRepository.findAllById(guildIds).stream()
                .collect(Collectors.toMap(Guild::getId, Guild::getName));
    }

    // ========== Private helpers ==========

    private Map<Long, MissionCategoryResponse> getCategoryMap() {
        try {
            List<MissionCategoryResponse> categories = missionCategoryService.getAllCategories();
            return categories.stream()
                    .collect(Collectors.toMap(MissionCategoryResponse::getId, c -> c));
        } catch (Exception e) {
            log.warn("카테고리 목록 조회 실패", e);
        }
        return new HashMap<>();
    }

    private MissionCategoryResponse getCategoryById(Long categoryId) {
        try {
            return missionCategoryService.getCategory(categoryId);
        } catch (Exception e) {
            log.warn("카테고리 조회 실패 - categoryId: {}", categoryId, e);
            return null;
        }
    }

    private Map<Long, Integer> getMemberCountMap(List<Long> guildIds) {
        if (guildIds.isEmpty()) return new HashMap<>();
        List<Object[]> memberCounts = guildMemberRepository.countActiveMembersByGuildIds(guildIds);
        return memberCounts.stream()
                .collect(Collectors.toMap(arr -> (Long) arr[0], arr -> ((Long) arr[1]).intValue()));
    }

    private Map<String, String> getMasterNicknameMap(List<String> masterIds) {
        if (masterIds.isEmpty()) return new HashMap<>();
        Map<String, UserProfileInfo> profiles = userQueryFacadeService.getUserProfiles(masterIds);
        Map<String, String> result = new HashMap<>();
        profiles.forEach(
                (userId, profile) -> {
                    if (profile != null) {
                        result.put(userId, profile.nickname());
                    }
                });
        return result;
    }

    private String getMasterNickname(String masterId) {
        if (masterId == null) return null;
        UserProfileInfo profile = userQueryFacadeService.getUserProfile(masterId);
        return profile != null ? profile.nickname() : null;
    }
}
