package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.enums.ReportTargetType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.DetailedTitleInfoDto;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.feign.admin.AdminInternalFeignClient;
import io.pinkspider.global.translation.TitleNameUtils;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildMemberResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildNameTranslation;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.JoinRequestStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.policy.GuildHomeOrderPolicy;
import io.pinkspider.leveluptogethermvp.guildservice.domain.policy.GuildOrderKey;
import io.pinkspider.leveluptogethermvp.guildservice.domain.policy.GuildRecentActivity;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildJoinRequestRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.supportservice.report.application.ReportService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "guildTransactionManager", readOnly = true)
public class GuildQueryService {

    private final GuildRepository guildRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final GuildJoinRequestRepository joinRequestRepository;
    private final AdminInternalFeignClient adminInternalFeignClient;
    private final UserQueryFacade userQueryFacadeService;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final ReportService reportService;
    private final GuildHelper guildHelper;
    private final GuildTranslator guildTranslator;

    public GuildResponse getGuild(Long guildId, String userId) {
        return getGuild(guildId, userId, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 길드 상세 조회 */
    public GuildResponse getGuild(Long guildId, String userId, String locale) {
        Guild guild = guildHelper.findActiveGuildById(guildId);

        if (guild.isPrivate() && !isMember(guildId, userId)) {
            throw new IllegalStateException("비공개 길드에 접근할 수 없습니다.");
        }

        int memberCount = (int) guildMemberRepository.countActiveMembers(guildId);
        GuildResponse response =
                guildHelper.buildGuildResponseWithCategory(guild, memberCount, locale);

        // 신고 처리중 여부 확인
        response.setIsUnderReview(
                reportService.isUnderReview(ReportTargetType.GUILD, String.valueOf(guildId)));

        // 가입 신청 대기중 여부 확인 (로그인한 사용자인 경우)
        if (userId != null) {
            response.setIsPendingJoinRequest(
                    joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                            guildId, userId, JoinRequestStatus.PENDING));
        }

        // LUT-894: 이름·소개 번역 (내가 마스터인 길드는 원문)
        guildTranslator.apply(List.of(guild), List.of(response), userId, locale);
        return response;
    }

    public Page<GuildResponse> getPublicGuilds(String userId, Pageable pageable) {
        return getPublicGuilds(userId, pageable, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 공개 길드 목록(길드 랭킹) 조회 */
    public Page<GuildResponse> getPublicGuilds(String userId, Pageable pageable, String locale) {
        Page<Guild> guilds = guildRepository.findPublicGuilds(pageable);

        // 배치로 신고 상태 조회
        List<Long> guildIdLongs = guilds.getContent().stream().map(Guild::getId).toList();
        List<String> guildIds = guildIdLongs.stream().map(String::valueOf).toList();
        Map<String, Boolean> underReviewMap =
                reportService.isUnderReviewBatch(ReportTargetType.GUILD, guildIds);

        // 배치로 가입 신청 대기중 상태 조회 (로그인한 사용자인 경우)
        Set<Long> pendingGuildIds = getPendingJoinRequestGuildIds(userId, guildIdLongs);

        // 배치로 활성 멤버 수 조회 (길드별 개별 COUNT N+1 방지)
        Map<Long, Integer> memberCountMap = getActiveMemberCounts(guildIdLongs);

        Page<GuildResponse> result =
                guilds.map(
                        guild -> {
                            int memberCount = memberCountMap.getOrDefault(guild.getId(), 0);
                            GuildResponse response =
                                    guildHelper.buildGuildResponseWithCategory(
                                            guild, memberCount, locale);
                            response.setIsUnderReview(
                                    underReviewMap.getOrDefault(
                                            String.valueOf(guild.getId()), false));
                            response.setIsPendingJoinRequest(
                                    pendingGuildIds.contains(guild.getId()));
                            return response;
                        });
        guildTranslator.apply(guilds.getContent(), result.getContent(), userId, locale);
        return result;
    }

    /** LUT-483: 길드 랭킹 — 누적 활동 포인트 기준 서버 정렬. Pageable 의 sort 는 무시되고 포인트 내림차순(+동점 안정 정렬)이 강제된다. */
    public Page<GuildResponse> getGuildRanking(String userId, Pageable pageable, String locale) {
        Page<Guild> guilds =
                guildRepository.findGuildRanking(
                        org.springframework.data.domain.PageRequest.of(
                                pageable.getPageNumber(), pageable.getPageSize()));

        List<Long> guildIdLongs = guilds.getContent().stream().map(Guild::getId).toList();
        List<String> guildIds = guildIdLongs.stream().map(String::valueOf).toList();
        Map<String, Boolean> underReviewMap =
                reportService.isUnderReviewBatch(ReportTargetType.GUILD, guildIds);
        Set<Long> pendingGuildIds = getPendingJoinRequestGuildIds(userId, guildIdLongs);
        Map<Long, Integer> memberCountMap = getActiveMemberCounts(guildIdLongs);

        Page<GuildResponse> result =
                guilds.map(
                        guild -> {
                            int memberCount = memberCountMap.getOrDefault(guild.getId(), 0);
                            GuildResponse response =
                                    guildHelper.buildGuildResponseWithCategory(
                                            guild, memberCount, locale);
                            response.setIsUnderReview(
                                    underReviewMap.getOrDefault(
                                            String.valueOf(guild.getId()), false));
                            response.setIsPendingJoinRequest(
                                    pendingGuildIds.contains(guild.getId()));
                            return response;
                        });
        guildTranslator.apply(guilds.getContent(), result.getContent(), userId, locale);
        return result;
    }

    public Page<GuildResponse> searchGuilds(String userId, String keyword, Pageable pageable) {
        return searchGuilds(userId, keyword, pageable, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 길드 검색 */
    public Page<GuildResponse> searchGuilds(
            String userId, String keyword, Pageable pageable, String locale) {
        Page<Guild> guilds = guildRepository.searchPublicGuilds(keyword, pageable);

        // 배치로 신고 상태 조회
        List<Long> guildIdLongs = guilds.getContent().stream().map(Guild::getId).toList();
        List<String> guildIds = guildIdLongs.stream().map(String::valueOf).toList();
        Map<String, Boolean> underReviewMap =
                reportService.isUnderReviewBatch(ReportTargetType.GUILD, guildIds);

        // 배치로 가입 신청 대기중 상태 조회 (로그인한 사용자인 경우)
        Set<Long> pendingGuildIds = getPendingJoinRequestGuildIds(userId, guildIdLongs);

        // 배치로 활성 멤버 수 조회 (길드별 개별 COUNT N+1 방지)
        Map<Long, Integer> memberCountMap = getActiveMemberCounts(guildIdLongs);

        Page<GuildResponse> result =
                guilds.map(
                        guild -> {
                            int memberCount = memberCountMap.getOrDefault(guild.getId(), 0);
                            GuildResponse response =
                                    guildHelper.buildGuildResponseWithCategory(
                                            guild, memberCount, locale);
                            response.setIsUnderReview(
                                    underReviewMap.getOrDefault(
                                            String.valueOf(guild.getId()), false));
                            response.setIsPendingJoinRequest(
                                    pendingGuildIds.contains(guild.getId()));
                            return response;
                        });
        guildTranslator.apply(guilds.getContent(), result.getContent(), userId, locale);
        return result;
    }

    /**
     * 카테고리별 공개 길드 목록 조회 (하이브리드 선정) 1. Admin이 설정한 Featured Guild 먼저 표시 2. 자동 선정 (해당 카테고리의 공개 길드, 멤버
     * 수 순) 3. 중복 제거 후 최대 5개 반환
     */
    public List<GuildResponse> getPublicGuildsByCategory(String userId, Long categoryId) {
        return getPublicGuildsByCategory(userId, categoryId, null);
    }

    /** LUT-277: locale에 맞는 카테고리명으로 카테고리별 공개 길드 조회 */
    public List<GuildResponse> getPublicGuildsByCategory(
            String userId, Long categoryId, String locale) {
        List<Guild> selectedGuilds = new ArrayList<>();
        Set<Long> addedGuildIds = new HashSet<>();
        int maxGuilds = 5;

        // 1. Admin Featured Guilds 먼저 조회
        List<Long> featuredGuildIds = adminInternalFeignClient.getFeaturedGuildIds(categoryId);
        for (Long guildId : featuredGuildIds) {
            if (selectedGuilds.size() >= maxGuilds) break;

            if (addedGuildIds.contains(guildId)) continue;

            try {
                Guild guild = guildRepository.findByIdAndIsActiveTrue(guildId).orElse(null);
                if (guild != null && guild.isPublic()) {
                    selectedGuilds.add(guild);
                    addedGuildIds.add(guildId);
                }
            } catch (Exception e) {
                log.warn("Featured 길드 조회 실패: guildId={}", guildId, e);
            }
        }

        // 2. 자동 선정: 해당 카테고리의 공개 길드 (멤버 수 순)
        if (selectedGuilds.size() < maxGuilds) {
            int remaining = maxGuilds - selectedGuilds.size();
            List<Guild> autoGuilds =
                    guildRepository.findPublicGuildsByCategoryOrderByMemberCount(
                            categoryId, PageRequest.of(0, remaining + addedGuildIds.size()));

            for (Guild guild : autoGuilds) {
                if (selectedGuilds.size() >= maxGuilds) break;
                if (addedGuildIds.contains(guild.getId())) continue;

                selectedGuilds.add(guild);
                addedGuildIds.add(guild.getId());
            }
        }

        // 배치로 활성 멤버 수 조회 (길드별 개별 COUNT N+1 방지)
        Map<Long, Integer> memberCountMap =
                getActiveMemberCounts(selectedGuilds.stream().map(Guild::getId).toList());
        List<GuildResponse> result =
                selectedGuilds.stream()
                        .map(
                                guild ->
                                        guildHelper.buildGuildResponseWithCategory(
                                                guild,
                                                memberCountMap.getOrDefault(guild.getId(), 0),
                                                locale))
                        .collect(Collectors.toCollection(ArrayList::new));

        // 배치로 신고 상태 및 가입 신청 상태 조회
        if (!result.isEmpty()) {
            List<Long> guildIdLongs = new ArrayList<>(addedGuildIds);
            List<String> guildIds = guildIdLongs.stream().map(String::valueOf).toList();
            Map<String, Boolean> underReviewMap =
                    reportService.isUnderReviewBatch(ReportTargetType.GUILD, guildIds);
            Set<Long> pendingGuildIds = getPendingJoinRequestGuildIds(userId, guildIdLongs);

            result.forEach(
                    r -> {
                        r.setIsUnderReview(
                                underReviewMap.getOrDefault(String.valueOf(r.getId()), false));
                        r.setIsPendingJoinRequest(pendingGuildIds.contains(r.getId()));
                    });
        }

        guildTranslator.apply(selectedGuilds, result, userId, locale);
        return result;
    }

    /** LUT-877: 내가 가입한 길드 ID, 가입한 순서(먼저 가입한 길드가 앞) — 나의 미션의 길드별 묶음 순서 */
    public List<Long> getJoinedGuildIds(String userId) {
        return guildMemberRepository.findActiveGuildIdsByUserIdOrderByJoined(userId);
    }

    /**
     * LUT-915: 길드 ID → 길드 이름 번역 — 나의 미션의 길드 묶음 머리·길드 이름 태그용. 이름만 번역하고({@link
     * GuildTranslator#translateNames}) 내가 마스터인 길드는 원문이다. 없는 길드는 결과에 없다.
     */
    public Map<Long, GuildNameTranslation> translateGuildNames(
            Collection<Long> guildIds, String viewerId, String locale) {
        if (guildIds.isEmpty()) {
            return Map.of();
        }
        List<Guild> guilds = guildRepository.findAllById(guildIds);
        Map<Long, TranslationInfo> translations =
                guildTranslator.translateNames(guilds, viewerId, locale);
        Map<Long, GuildNameTranslation> result = new HashMap<>();
        for (Guild guild : guilds) {
            TranslationInfo translation = translations.get(guild.getId());
            if (translation != null) {
                result.put(guild.getId(), new GuildNameTranslation(guild.getName(), translation));
            }
        }
        return result;
    }

    public List<GuildResponse> getMyGuilds(String userId) {
        return getMyGuilds(userId, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 내 길드 목록 조회 */
    public List<GuildResponse> getMyGuilds(String userId, String locale) {
        List<GuildMember> members = guildMemberRepository.findActiveGuildsByUserId(userId);

        // 배치로 활성 멤버 수 조회 (길드별 개별 COUNT N+1 방지)
        Map<Long, Integer> memberCountMap =
                getActiveMemberCounts(
                        members.stream().map(member -> member.getGuild().getId()).toList());

        List<GuildResponse> result =
                members.stream()
                        .map(
                                member -> {
                                    Guild guild = member.getGuild();
                                    int memberCount = memberCountMap.getOrDefault(guild.getId(), 0);
                                    return guildHelper.buildGuildResponseWithCategory(
                                            guild, memberCount, locale);
                                })
                        .toList();

        // 배치로 신고 상태 조회
        if (!result.isEmpty()) {
            List<String> guildIds = result.stream().map(r -> String.valueOf(r.getId())).toList();
            Map<String, Boolean> underReviewMap =
                    reportService.isUnderReviewBatch(ReportTargetType.GUILD, guildIds);
            result.forEach(
                    r ->
                            r.setIsUnderReview(
                                    underReviewMap.getOrDefault(String.valueOf(r.getId()), false)));
        }

        // LUT-894: 내가 마스터인 길드는 원문, 가입한 다른 길드는 번역
        guildTranslator.apply(
                members.stream().map(GuildMember::getGuild).toList(), result, userId, locale);
        return result;
    }

    /**
     * LUT-853: 길드 홈 "나의 길드" — 내가 마스터인 길드를 맨 위에, 그 아래는 최근 활동한 길드 → 레벨 → 활동 포인트 순({@link
     * GuildHomeOrderPolicy}). 길드마다 방금 대화·방금 길드 미션 여부(recent_chat·recent_mission)를 채운다.
     *
     * <p>순서는 서버가 정한다 — 프론트는 다시 정렬하지 않는다. 다른 화면이 쓰는 {@link #getMyGuilds} 는 그대로다.
     */
    public List<GuildResponse> getMyGuildsForHome(
            String userId, String locale, GuildRecentActivity activity) {
        List<GuildResponse> result = new ArrayList<>(getMyGuilds(userId, locale));
        result.sort(
                Comparator.comparing(
                        GuildQueryService::orderKeyOf,
                        GuildHomeOrderPolicy.mine(userId, activity)));
        result.forEach(response -> applyRecentActivity(response, activity));
        return result;
    }

    /**
     * LUT-853: 길드 홈 "추천 길드" — 공개 길드를 최근 활동한 길드 → 레벨 → 활동 포인트 순으로 **정렬한 뒤** 페이지를 나눈다. 공개 길드의 정렬 값만
     * 읽어 순서를 정하고, 그 페이지에 든 길드만 응답으로 조립한다(신고·가입 신청 대기·멤버 수는 {@link #getPublicGuilds} 와 같다).
     */
    public Page<GuildResponse> getRecommendedGuilds(
            String userId, Pageable pageable, String locale, GuildRecentActivity activity) {
        List<GuildOrderKey> keys = new ArrayList<>(guildRepository.findPublicGuildOrderKeys());
        keys.sort(GuildHomeOrderPolicy.recommended(activity));

        int from = pageable.isPaged() ? (int) Math.min(pageable.getOffset(), keys.size()) : 0;
        int to =
                pageable.isPaged()
                        ? (int) Math.min((long) from + pageable.getPageSize(), keys.size())
                        : keys.size();
        List<Long> pageIds = keys.subList(from, to).stream().map(GuildOrderKey::id).toList();
        if (pageIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, keys.size());
        }

        // findAllById 는 순서를 보장하지 않는다 — 정렬한 ID 순서대로 다시 놓는다
        Map<Long, Guild> guildById =
                guildRepository.findAllById(pageIds).stream()
                        .collect(Collectors.toMap(Guild::getId, guild -> guild));
        List<Guild> guilds = pageIds.stream().map(guildById::get).filter(Objects::nonNull).toList();

        Map<String, Boolean> underReviewMap =
                reportService.isUnderReviewBatch(
                        ReportTargetType.GUILD, pageIds.stream().map(String::valueOf).toList());
        Set<Long> pendingGuildIds = getPendingJoinRequestGuildIds(userId, pageIds);
        Map<Long, Integer> memberCountMap = getActiveMemberCounts(pageIds);

        List<GuildResponse> content =
                guilds.stream()
                        .map(
                                guild -> {
                                    GuildResponse response =
                                            guildHelper.buildGuildResponseWithCategory(
                                                    guild,
                                                    memberCountMap.getOrDefault(guild.getId(), 0),
                                                    locale);
                                    response.setIsUnderReview(
                                            underReviewMap.getOrDefault(
                                                    String.valueOf(guild.getId()), false));
                                    response.setIsPendingJoinRequest(
                                            pendingGuildIds.contains(guild.getId()));
                                    applyRecentActivity(response, activity);
                                    return response;
                                })
                        .toList();
        guildTranslator.apply(guilds, content, userId, locale);
        return new PageImpl<>(content, pageable, keys.size());
    }

    private static GuildOrderKey orderKeyOf(GuildResponse response) {
        return new GuildOrderKey(
                response.getId(),
                response.getMasterId(),
                response.getCurrentLevel(),
                response.getTotalPoint());
    }

    private static void applyRecentActivity(GuildResponse response, GuildRecentActivity activity) {
        response.setRecentChat(activity.hasRecentChat(response.getId()));
        response.setRecentMission(activity.hasRecentMission(response.getId()));
    }

    public List<GuildMemberResponse> getGuildMembers(Long guildId, String userId) {
        return getGuildMembers(guildId, userId, null);
    }

    /** LUT-255: locale에 맞는 장착 칭호명으로 길드 멤버 목록 조회 */
    public List<GuildMemberResponse> getGuildMembers(Long guildId, String userId, String locale) {
        Guild guild = guildHelper.findActiveGuildById(guildId);

        if (guild.isPrivate() && !isMember(guildId, userId)) {
            throw new IllegalStateException("비공개 길드의 멤버 목록을 조회할 수 없습니다.");
        }

        List<GuildMember> members = guildMemberRepository.findActiveMembers(guildId);

        // 모든 멤버의 userId를 수집하여 한 번에 사용자 정보 조회
        List<String> userIds = members.stream().map(GuildMember::getUserId).toList();

        // 탈퇴한 회원 필터링
        Set<String> activeUserIds = new HashSet<>(userQueryFacadeService.getActiveUserIds(userIds));
        members =
                members.stream()
                        .filter(member -> activeUserIds.contains(member.getUserId()))
                        .toList();

        List<String> activeMemberUserIds = members.stream().map(GuildMember::getUserId).toList();
        Map<String, UserProfileInfo> profileMap =
                userQueryFacadeService.getUserProfiles(activeMemberUserIds);

        // 칭호 정보 배치 조회 (멤버별 개별 조회 N+1 방지)
        Map<String, List<UserTitleDto>> titlesMap;
        try {
            titlesMap =
                    gamificationQueryFacadeService.getEquippedTitlesByUserIds(activeMemberUserIds);
        } catch (Exception e) {
            log.warn("칭호 정보 배치 조회 실패: guildId={}, error={}", guildId, e.getMessage());
            titlesMap = Map.of();
        }
        Map<String, List<UserTitleDto>> equippedTitlesMap = titlesMap;

        // 장착 아이템 희귀도 배치 조회 (LUT-424: 썸네일 등급 표식용, 실패 시 빈 배열 유지)
        Map<String, List<EquippedItemRarityDto>> itemRarityMap;
        try {
            itemRarityMap =
                    gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            activeMemberUserIds);
        } catch (Exception e) {
            log.warn("장착 아이템 희귀도 배치 조회 실패: guildId={}, error={}", guildId, e.getMessage());
            itemRarityMap = Map.of();
        }
        Map<String, List<EquippedItemRarityDto>> equippedItemRarityMap = itemRarityMap;

        // 구독자 여부 배치 조회 (LUT-1037: 썸네일 테두리용 — 피드·프로필과 같은 판정, 실패 시 false 유지)
        Set<String> subscribedIds;
        try {
            subscribedIds =
                    activeMemberUserIds.isEmpty()
                            ? Collections.emptySet()
                            : gamificationQueryFacadeService.getSubscribedUserIds(
                                    activeMemberUserIds);
        } catch (Exception e) {
            log.warn("구독자 여부 배치 조회 실패: guildId={}, error={}", guildId, e.getMessage());
            subscribedIds = Collections.emptySet();
        }
        Set<String> subscribedMemberIds = subscribedIds;

        // 멤버 정보에 사용자 정보 추가
        return members.stream()
                .map(
                        member -> {
                            GuildMemberResponse response = GuildMemberResponse.from(member);
                            UserProfileInfo profile = profileMap.get(member.getUserId());
                            if (profile != null) {
                                response.setNickname(profile.nickname());
                                response.setProfileImageUrl(profile.picture());
                                // LUT-904: 공개 국가(국기 표시를 켠 멤버만)
                                response.setCountryCode(profile.countryCode());
                                // QA-193: UserProfileInfo.level은
                                // GamificationQueryFacade.getUserLevel()로 채워진 값
                                response.setUserLevel(
                                        profile.level() != null ? profile.level() : 1);
                                DetailedTitleInfoDto titleInfo =
                                        TitleNameUtils.buildDetailedTitleInfo(
                                                equippedTitlesMap.getOrDefault(
                                                        member.getUserId(), List.of()),
                                                locale);
                                response.setEquippedTitleName(titleInfo.combinedName());
                                response.setEquippedTitleRarity(titleInfo.highestRarity());
                                response.setLeftTitleName(titleInfo.leftTitle());
                                response.setLeftTitleRarity(titleInfo.leftRarity());
                                response.setRightTitleName(titleInfo.rightTitle());
                                response.setRightTitleRarity(titleInfo.rightRarity());
                            }
                            response.setEquippedItemRarities(
                                    equippedItemRarityMap.getOrDefault(
                                            member.getUserId(), List.of()));
                            response.setIsSubscriber(
                                    subscribedMemberIds.contains(member.getUserId()));
                            return response;
                        })
                .toList();
    }

    private boolean isMember(Long guildId, String userId) {
        return guildMemberRepository.isActiveMember(guildId, userId);
    }

    /** 여러 길드의 활성 멤버 수를 한 번의 쿼리로 조회 */
    private Map<Long, Integer> getActiveMemberCounts(List<Long> guildIds) {
        if (guildIds.isEmpty()) {
            return Map.of();
        }
        return guildMemberRepository.countActiveMembersByGuildIds(guildIds).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> ((Long) row[1]).intValue()));
    }

    /** 사용자가 가입 신청 대기중인 길드 ID Set 반환 */
    private Set<Long> getPendingJoinRequestGuildIds(String userId, List<Long> guildIds) {
        if (userId == null || guildIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(
                joinRequestRepository.findPendingGuildIdsByRequesterIdAndGuildIds(
                        userId, guildIds));
    }
}
