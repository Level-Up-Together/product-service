package io.pinkspider.leveluptogethermvp.userservice.mypage.application;

import io.pinkspider.global.domain.ContentReviewChecker;
import io.pinkspider.global.enums.ReportTargetType;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.event.UserProfileChangedEvent;
import io.pinkspider.global.event.UserWithdrawnEvent;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.MissionQueryFacade;
import io.pinkspider.global.facade.dto.GuildMembershipInfo;
import io.pinkspider.global.facade.dto.PracticeStreakDto;
import io.pinkspider.global.facade.dto.TitleChangeResultDto;
import io.pinkspider.global.facade.dto.UserExperienceDto;
import io.pinkspider.global.facade.dto.UserStatsDto;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.moderation.annotation.ModerateImage;
import io.pinkspider.global.policy.LevelRarityPolicy;
import io.pinkspider.global.translation.ContentLanguageDetector;
import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationCacheIds;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.application.UserLevelConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.domain.entity.UserLevelConfig;
import io.pinkspider.leveluptogethermvp.userservice.core.application.UserExistsCacheService;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.entity.Friendship;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.enums.FriendshipStatus;
import io.pinkspider.leveluptogethermvp.userservice.friend.infrastructure.FriendshipRepository;
import io.pinkspider.leveluptogethermvp.userservice.mypage.application.exception.CountrySettingException;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.CountrySettingRequest;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.CountrySettingResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.MyPageResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.MyPageResponse.EquippedTitleInfo;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.MyPageResponse.ExperienceInfo;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.MyPageResponse.ProfileInfo;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.MyPageResponse.UserInfo;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.ProfileUpdateRequest;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.PublicProfileResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.TitleChangeRequest;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.TitleChangeResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.UserTitleListResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.UserTitleListResponse.UserTitleItem;
import io.pinkspider.leveluptogethermvp.userservice.oauth.application.MultiDeviceTokenService;
import io.pinkspider.leveluptogethermvp.userservice.profile.application.UserProfileCacheService;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.policy.CountryCodePolicy;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.policy.NicknameUniqueIndex;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.policy.ReservedNicknamePolicy;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyPageService {

    private final UserRepository userRepository;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final FriendshipRepository friendshipRepository;
    private final UserLevelConfigCacheService userLevelConfigCacheService;
    private final ProfileImageStorageService profileImageStorageService;
    private final GuildQueryFacade guildQueryFacadeService;
    private final MissionQueryFacade missionQueryFacadeService;
    private final io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService
            missionCategoryService;
    private final ContentReviewChecker contentReviewChecker;
    private final ApplicationEventPublisher eventPublisher;
    private final UserMessageTranslator userMessageTranslator;
    private final TranslationService translationService;
    private final MissionTitleTranslationSource missionTitleTranslationSource;
    private final UserProfileCacheService userProfileCacheService;
    private final UserExistsCacheService userExistsCacheService;
    private final MultiDeviceTokenService multiDeviceTokenService;
    private final io.pinkspider.leveluptogethermvp.userservice.oauth.application.SocialUnlinkService
            socialUnlinkService;

    /** MyPage 전체 데이터 조회 */
    public MyPageResponse getMyPage(String userId) {
        Users user = findUserOrThrow(userId);

        return MyPageResponse.builder()
                .profile(buildProfileInfo(user, userId))
                .experience(buildExperienceInfo(userId))
                .userInfo(buildUserInfo(user, userId))
                .build();
    }

    /**
     * 공개 프로필 조회 (타인이 볼 수 있는 정보)
     *
     * @param targetUserId 조회할 사용자 ID
     * @param currentUserId 현재 로그인한 사용자 ID (null 가능)
     * @return 공개 프로필 정보
     */
    public PublicProfileResponse getPublicProfile(String targetUserId, String currentUserId) {
        return getPublicProfile(targetUserId, currentUserId, null);
    }

    /** LUT-257: locale은 진행중 미션 카테고리명 다국어 처리(Accept-Language)에 사용 */
    public PublicProfileResponse getPublicProfile(
            String targetUserId, String currentUserId, String locale) {
        Users user = findUserOrThrow(targetUserId);

        // 장착된 칭호 조회
        List<UserTitleDto> equippedTitles =
                gamificationQueryFacadeService.getEquippedTitlesByUserId(targetUserId);
        PublicProfileResponse.EquippedTitleInfo leftTitle = null;
        PublicProfileResponse.EquippedTitleInfo rightTitle = null;

        for (UserTitleDto ut : equippedTitles) {
            if (ut.equippedPosition() == TitlePosition.LEFT) {
                leftTitle = toPublicEquippedTitleInfo(ut);
            } else if (ut.equippedPosition() == TitlePosition.RIGHT) {
                rightTitle = toPublicEquippedTitleInfo(ut);
            }
        }

        // 레벨 정보
        int level = gamificationQueryFacadeService.getUserLevel(targetUserId);

        // 통계 정보
        UserStatsDto stats = gamificationQueryFacadeService.getOrCreateUserStats(targetUserId);

        LocalDate startDate =
                user.getCreatedAt() != null ? user.getCreatedAt().toLocalDate() : LocalDate.now();
        // QA-221: 함께한 일수 = 가입일부터의 경과일이 아니라 실제 출석한 일수
        long daysSinceJoined = gamificationQueryFacadeService.countAttendanceDays(targetUserId);
        // LUT-555: 연속 출석 일수 — 업적 화면과 같은 출석 체인 (user_stats streak 아님)
        int consecutiveDays =
                gamificationQueryFacadeService.getCurrentAttendanceStreak(targetUserId);
        // LUT-717: 연속 실천(미션 완료 기준) — 조회 실패는 프로필을 막지 않는다
        PracticeStreakDto practice = safePracticeStreak(targetUserId);

        // 보유 칭호 수
        long titlesCount = gamificationQueryFacadeService.countUserTitles(targetUserId);

        // LUT-340: 친구 수 (프로필 통계 노출용, 탈퇴 유저 제외)
        int friendsCount = friendshipRepository.countFriends(targetUserId);

        // 소속 길드 목록 조회
        List<GuildMembershipInfo> guildMemberships =
                guildQueryFacadeService.getUserGuildMemberships(targetUserId);
        List<Long> guildIds = guildMemberships.stream().map(GuildMembershipInfo::guildId).toList();
        // LUT-722: 프로필에는 공개 길드만 — 비공개 길드는 응답에서도 뺀다(공유 링크로 외부에 노출되는 화면이라 본인·같은 길드원도 같게).
        // 진행 중 미션 공개 범위(GUILD_ONLY) 판정은 비공개 길드까지 포함한 guildIds 를 그대로 쓴다
        List<GuildMembershipInfo> publicMemberships =
                guildMemberships.stream()
                        .filter(m -> guildQueryFacadeService.isGuildPublic(m.guildId()))
                        .toList();
        Map<Long, Integer> memberCountMap =
                publicMemberships.isEmpty()
                        ? Map.of()
                        : guildQueryFacadeService.countActiveMembersByGuildIds(
                                publicMemberships.stream()
                                        .map(GuildMembershipInfo::guildId)
                                        .toList());
        // LUT-945: 길드 이름을 읽는 사람 언어로 (길드 화면 번역과 같은 캐시)
        Map<Long, TranslationInfo> guildNameTranslations =
                translateGuildNames(publicMemberships, targetUserId.equals(currentUserId), locale);
        List<PublicProfileResponse.GuildInfo> guilds =
                publicMemberships.stream()
                        .map(
                                m ->
                                        toGuildInfo(
                                                m,
                                                memberCountMap.getOrDefault(m.guildId(), 0),
                                                guildNameTranslations.get(m.guildId())))
                        .collect(Collectors.toList());

        // 본인 여부
        boolean isOwner = targetUserId.equals(currentUserId);
        log.debug(
                "getPublicProfile: targetUserId={}, currentUserId={}, isOwner={}",
                targetUserId,
                currentUserId,
                isOwner);

        // 친구 관계 상태 조회 (본인이 아니고 로그인한 경우에만)
        String friendshipStatusStr = "NONE";
        Long friendRequestId = null;
        if (!isOwner && currentUserId != null) {
            try {
                Optional<Friendship> friendshipOpt =
                        friendshipRepository.findFriendship(currentUserId, targetUserId);
                if (friendshipOpt.isPresent()) {
                    Friendship friendship = friendshipOpt.get();
                    FriendshipStatus status = friendship.getStatus();
                    if (status == FriendshipStatus.ACCEPTED) {
                        friendshipStatusStr = "ACCEPTED";
                    } else if (status == FriendshipStatus.PENDING) {
                        // 내가 보낸 요청인지, 받은 요청인지 구분
                        if (friendship.getUserId().equals(currentUserId)) {
                            friendshipStatusStr = "PENDING_SENT";
                        } else {
                            friendshipStatusStr = "PENDING_RECEIVED";
                            friendRequestId = friendship.getId();
                        }
                    } else if (status == FriendshipStatus.REJECTED) {
                        // 거절된 경우: 새로운 친구 요청 가능 (NONE으로 표시)
                        friendshipStatusStr = "NONE";
                        log.debug(
                                "Friendship was rejected: currentUserId={}, targetUserId={}",
                                currentUserId,
                                targetUserId);
                    } else if (status == FriendshipStatus.BLOCKED) {
                        // LUT-367: 차단 주체 구분 — 내가 차단한 경우만 BLOCKED 노출.
                        // 피차단자에게는 차단 사실을 드러내지 않는다 (NONE — 친구요청은 서버가 차단)
                        friendshipStatusStr =
                                friendship.getUserId().equals(currentUserId) ? "BLOCKED" : "NONE";
                    }
                }
            } catch (Exception e) {
                log.error(
                        "친구 관계 조회 중 오류 발생: currentUserId={}, targetUserId={}, error={}",
                        currentUserId,
                        targetUserId,
                        e.getMessage(),
                        e);
                // 오류 발생 시 기본값 NONE 유지
            }
        }

        // 신고 처리중 여부 확인
        boolean isUnderReview =
                contentReviewChecker.isUnderReview(ReportTargetType.USER_PROFILE, targetUserId);

        // LUT-257: 현재 실시간 진행중인 미션 (공개범위 판정 후 마스킹)
        PublicProfileResponse.InProgressMissionInfo inProgressMission =
                buildInProgressMission(
                        targetUserId,
                        currentUserId,
                        isOwner,
                        "ACCEPTED".equals(friendshipStatusStr),
                        guildIds,
                        locale);

        // LUT-296: 장착중 아이템 (조회 실패 시 빈 목록 — 프로필 응답 자체는 유지)
        java.util.List<PublicProfileResponse.EquippedItemInfo> equippedItems;
        try {
            equippedItems =
                    gamificationQueryFacadeService.getEquippedItemsByUserId(targetUserId).stream()
                            .map(this::toPublicEquippedItemInfo)
                            .collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("장착 아이템 조회 실패 - 빈 목록으로 대체: userId={}, error={}", targetUserId, e.getMessage());
            equippedItems = java.util.List.of();
        }

        return PublicProfileResponse.builder()
                .userId(targetUserId)
                .nickname(user.getDisplayName())
                .profileImageUrl(user.getPicture())
                .bio(user.getBio())
                // LUT-937: 다른 사람 프로필에서만 자기소개 번역 (본인은 원문)
                .translation(isOwner ? null : translateBio(targetUserId, user.getBio(), locale))
                .leftTitle(leftTitle)
                .rightTitle(rightTitle)
                // LUT-904: 표시를 켠 경우에만 — 숨긴 국가는 본인 프로필 조회에도 내리지 않는다(내 값은 마이페이지 user_info)
                .countryCode(user.getPublicCountryCode())
                .level(level)
                .rarity(LevelRarityPolicy.fromLevel(level).name())
                .startDate(startDate)
                .daysSinceJoined(daysSinceJoined)
                .clearedMissionsCount(stats.totalMissionCompletions())
                .acquiredTitlesCount((int) titlesCount)
                .friendsCount(friendsCount)
                .consecutiveDays(consecutiveDays)
                .practiceStreakDays(practice.currentDays())
                .maxPracticeStreakDays(practice.maxDays())
                .guilds(guilds)
                .isOwner(isOwner)
                .isSubscriber(safeIsSubscriber(targetUserId))
                .friendshipStatus(friendshipStatusStr)
                .friendRequestId(friendRequestId)
                .isUnderReview(isUnderReview)
                .inProgressMission(inProgressMission)
                .equippedItems(equippedItems)
                .build();
    }

    /** LUT-455: 구독자 뱃지 여부 — 표시 부가 정보라 실패 시 false 폴백 */
    private boolean safeIsSubscriber(String userId) {
        try {
            return gamificationQueryFacadeService.isSubscriptionEntitled(userId);
        } catch (Exception e) {
            log.warn("구독자 여부 조회 실패 - false 폴백: userId={}, error={}", userId, e.getMessage());
            return false;
        }
    }

    /** LUT-296: 파사드 아이템 DTO → 프로필 장착 아이템 정보 */
    private PublicProfileResponse.EquippedItemInfo toPublicEquippedItemInfo(
            io.pinkspider.global.facade.dto.UserItemDto item) {
        return PublicProfileResponse.EquippedItemInfo.builder()
                .shopItemId(item.shopItemId())
                .name(item.name())
                .nameEn(item.nameEn())
                .nameAr(item.nameAr())
                .nameJa(item.nameJa())
                .nameZh(item.nameZh())
                .description(item.description())
                .descriptionEn(item.descriptionEn())
                .descriptionAr(item.descriptionAr())
                .descriptionJa(item.descriptionJa())
                .descriptionZh(item.descriptionZh())
                .itemType(item.itemType())
                .rarity(item.rarity() != null ? item.rarity().name() : null)
                .imageUrl(item.imageUrl())
                .imagePosition(item.imagePosition())
                .effectCode(item.effectCode())
                .build();
    }

    /**
     * LUT-257: 진행중 미션의 공개범위 판정. PUBLIC=전원, FRIENDS_ONLY=친구, GUILD_ONLY=대상과 같은 길드,
     * FRIENDS_AND_GUILD=친구∪길드, PRIVATE=본인만. 비노출 시 미션ID/미션명을 null 로 마스킹하고 is_visible=false 로 내린다.
     * 카테고리는 공개범위와 무관하게 항상 내려간다 (LUT-283).
     */
    private PublicProfileResponse.InProgressMissionInfo buildInProgressMission(
            String targetUserId,
            String currentUserId,
            boolean isOwner,
            boolean isFriend,
            java.util.List<Long> targetGuildIds,
            String locale) {
        try {
            return missionQueryFacadeService
                    .findInProgressMission(targetUserId, locale)
                    .map(
                            m -> {
                                boolean visible =
                                        isOwner
                                                || isMissionVisibleToViewer(
                                                        m.visibility(),
                                                        currentUserId,
                                                        isFriend,
                                                        targetGuildIds);
                                return PublicProfileResponse.InProgressMissionInfo.builder()
                                        .missionId(visible ? m.missionId() : null)
                                        .categoryId(m.categoryId())
                                        .categoryName(
                                                localizeCategoryName(
                                                        m.categoryId(), m.categoryName(), locale))
                                        .title(visible ? m.title() : null)
                                        .visibility(m.visibility())
                                        .isVisible(visible)
                                        .startedAt(m.startedAt())
                                        .translation(
                                                visible
                                                        ? translateMissionTitle(
                                                                m.missionId(),
                                                                currentUserId,
                                                                locale)
                                                        : null)
                                        .build();
                            })
                    .orElse(null);
        } catch (Exception e) {
            log.warn(
                    "진행중 미션 조회 실패 - 프로필에서 생략: targetUserId={}, error={}",
                    targetUserId,
                    e.getMessage());
            return null;
        }
    }

    /** LUT-946: 진행 중 미션 이름 번역 — 실패하면 원문(진행 중 미션은 그대로 내려간다) */
    private TranslationInfo translateMissionTitle(
            Long missionId, String currentUserId, String acceptLanguage) {
        if (missionId == null) {
            return null;
        }
        try {
            return missionTitleTranslationSource
                    .translateTitles(List.of(missionId), currentUserId, acceptLanguage)
                    .get(missionId);
        } catch (Exception e) {
            log.warn("진행 중 미션 이름 번역 실패 — 원문으로: missionId={}, error={}", missionId, e.getMessage());
            return null;
        }
    }

    private boolean isMissionVisibleToViewer(
            String visibility,
            String currentUserId,
            boolean isFriend,
            java.util.List<Long> targetGuildIds) {
        if ("PUBLIC".equals(visibility)) {
            return true;
        }
        if (currentUserId == null) {
            return false;
        }
        boolean friendAllowed =
                "FRIENDS_ONLY".equals(visibility) || "FRIENDS_AND_GUILD".equals(visibility);
        if (friendAllowed && isFriend) {
            return true;
        }
        boolean guildAllowed =
                "GUILD_ONLY".equals(visibility) || "FRIENDS_AND_GUILD".equals(visibility);
        if (guildAllowed && targetGuildIds != null && !targetGuildIds.isEmpty()) {
            java.util.Set<Long> viewerGuildIds =
                    guildQueryFacadeService.getUserGuildMemberships(currentUserId).stream()
                            .map(io.pinkspider.global.facade.dto.GuildMembershipInfo::guildId)
                            .collect(java.util.stream.Collectors.toSet());
            return targetGuildIds.stream().anyMatch(viewerGuildIds::contains);
        }
        return false;
    }

    /** LUT-257: 카테고리명 다국어 — categoryId가 있으면 메타에서 locale 반영, 없으면(커스텀) 스냅샷 사용 */
    private String localizeCategoryName(Long categoryId, String fallbackName, String locale) {
        if (categoryId == null || locale == null) {
            return fallbackName;
        }
        try {
            var category = missionCategoryService.getCategory(categoryId);
            return category != null ? category.getLocalizedName(locale) : fallbackName;
        } catch (Exception e) {
            return fallbackName;
        }
    }

    /**
     * 자기소개 수정
     *
     * @param userId 사용자 ID
     * @param bio 새 자기소개
     * @return 업데이트된 프로필 정보
     */
    @Transactional
    public void updatePreferredLocale(String userId, String locale) {
        if (!io.pinkspider.global.translation.enums.SupportedLocale.isSupported(locale)) {
            throw new CustomException("LOCALE_001", "error.locale.unsupported");
        }
        Users user = findUserOrThrow(userId);
        user.updatePreferredLocale(locale);
        userRepository.save(user);
        log.info("언어 설정 변경: userId={}, locale={}", userId, locale);
    }

    /** 선호 언어 조회 (LUT-256) — 웹뷰 쿠키 유실 시 복원용. 미설정(레거시) 유저는 기본값 'en'. */
    public String getPreferredLocale(String userId) {
        Users user = findUserOrThrow(userId);
        String locale = user.getPreferredLocale();
        return locale != null && !locale.isBlank() ? locale : "en";
    }

    public String getPreferredFeedVisibility(String userId) {
        Users user = findUserOrThrow(userId);
        return user.getPreferredFeedVisibility();
    }

    @Transactional
    public void updatePreferredFeedVisibility(String userId, String feedVisibility) {
        if (feedVisibility == null || feedVisibility.isBlank()) {
            throw new CustomException("VISIBILITY_001", "error.visibility.empty");
        }
        try {
            io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedVisibility.valueOf(
                    feedVisibility);
        } catch (IllegalArgumentException e) {
            throw new CustomException("VISIBILITY_002", "error.visibility.invalid");
        }
        Users user = findUserOrThrow(userId);
        user.updatePreferredFeedVisibility(feedVisibility);
        userRepository.save(user);
        log.info("피드 공개범위 설정 변경: userId={}, feedVisibility={}", userId, feedVisibility);
    }

    @Transactional
    public void updatePreferredTimezone(String userId, String timezone) {
        if (!io.pinkspider.global.translation.enums.SupportedTimezone.isValid(timezone)) {
            throw new CustomException("TIMEZONE_001", "error.timezone.unsupported");
        }
        Users user = findUserOrThrow(userId);
        user.updatePreferredTimezone(timezone);
        userRepository.save(user);
        log.info("타임존 설정 변경: userId={}, timezone={}", userId, timezone);
    }

    @Transactional
    public ProfileInfo updateBio(String userId, String bio) {
        Users user = findUserOrThrow(userId);

        // 길이 검증
        if (bio != null && bio.length() > 200) {
            throw new CustomException("BIO_001", "error.bio.too_long");
        }

        boolean bioChanged = !java.util.Objects.equals(user.getBio(), bio);
        user.updateBio(bio);
        userRepository.save(user);
        if (bioChanged) {
            // LUT-937: 고친 자기소개의 옛 번역문은 커밋 뒤 지운다 (다음 조회 때 새로 번역)
            eventPublisher.publishEvent(
                    TranslationInvalidatedEvent.of(
                            ContentType.USER_BIO, TranslationCacheIds.ofString(userId)));
        }

        log.info("자기소개 변경: userId={}", userId);

        return buildProfileInfo(user, userId);
    }

    /** 프로필 이미지 변경 (URL 직접 지정) */
    @Transactional
    public ProfileInfo updateProfileImage(String userId, ProfileUpdateRequest request) {
        Users user = findUserOrThrow(userId);

        user.updatePicture(request.getProfileImageUrl());
        userRepository.save(user);

        userProfileCacheService.evictUserProfileCache(userId);
        int level = gamificationQueryFacadeService.getUserLevel(userId);
        eventPublisher.publishEvent(
                new UserProfileChangedEvent(
                        userId,
                        user.getNickname(),
                        request.getProfileImageUrl(),
                        level,
                        user.getPublicCountryCode()));

        log.info("프로필 이미지 변경: userId={}", userId);

        return buildProfileInfo(user, userId);
    }

    /**
     * 프로필 이미지 업로드
     *
     * @param userId 사용자 ID
     * @param imageFile 업로드할 이미지 파일
     * @return 업데이트된 프로필 정보
     */
    @ModerateImage
    @Transactional
    public ProfileInfo uploadProfileImage(String userId, MultipartFile imageFile) {
        Users user = findUserOrThrow(userId);

        // 유효성 검증
        if (!profileImageStorageService.isValidImage(imageFile)) {
            throw new CustomException("PROFILE_002", "error.profile.invalid_image");
        }

        // 기존 이미지 삭제 (로컬 저장 이미지만)
        String oldImageUrl = user.getPicture();
        if (oldImageUrl != null) {
            profileImageStorageService.delete(oldImageUrl);
        }

        // 새 이미지 저장
        String newImageUrl = profileImageStorageService.store(imageFile, userId);

        // 사용자 정보 업데이트
        user.updatePicture(newImageUrl);
        userRepository.save(user);

        userProfileCacheService.evictUserProfileCache(userId);
        int level = gamificationQueryFacadeService.getUserLevel(userId);
        eventPublisher.publishEvent(
                new UserProfileChangedEvent(
                        userId,
                        user.getNickname(),
                        newImageUrl,
                        level,
                        user.getPublicCountryCode()));

        log.info("프로필 이미지 업로드: userId={}, newImageUrl={}", userId, newImageUrl);

        return buildProfileInfo(user, userId);
    }

    /** 보유 칭호 목록 조회 */
    public UserTitleListResponse getUserTitles(String userId) {
        List<UserTitleDto> userTitles =
                gamificationQueryFacadeService.getUserTitlesWithTitleInfo(userId);

        Long equippedLeftId = null;
        Long equippedRightId = null;

        for (UserTitleDto ut : userTitles) {
            if (ut.isEquipped() && ut.equippedPosition() != null) {
                if (ut.equippedPosition() == TitlePosition.LEFT) {
                    equippedLeftId = ut.id();
                } else if (ut.equippedPosition() == TitlePosition.RIGHT) {
                    equippedRightId = ut.id();
                }
            }
        }

        List<UserTitleItem> titleItems =
                userTitles.stream().map(this::toUserTitleItem).collect(Collectors.toList());

        return UserTitleListResponse.builder()
                .totalCount(titleItems.size())
                .titles(titleItems)
                .equippedLeftId(equippedLeftId)
                .equippedRightId(equippedRightId)
                .build();
    }

    /**
     * 닉네임 중복 확인
     *
     * @param nickname 확인할 닉네임
     * @param userId 현재 사용자 ID (자신은 제외, null이면 전체 검사)
     * @return 사용 가능 여부
     */
    public boolean isNicknameAvailable(String nickname, String userId) {
        if (nickname == null || nickname.trim().isEmpty()) {
            return false;
        }
        if (ReservedNicknamePolicy.isReserved(nickname)) {
            return false; // LUT-705: 방문객 표기로 시작하는 닉네임
        }

        if (userId != null) {
            // 자신 제외하고 중복 확인 (수정 시) — LUT-873: 대소문자 무시
            return !userRepository.existsByNicknameIgnoreCaseAndIdNot(nickname, userId);
        } else {
            // 전체 중복 확인 (회원가입 시)
            return !userRepository.existsByNicknameIgnoreCase(nickname);
        }
    }

    /**
     * 닉네임 변경
     *
     * @param userId 사용자 ID
     * @param nickname 새 닉네임
     * @return 업데이트된 프로필 정보
     */
    @Transactional
    public ProfileInfo updateNickname(String userId, String nickname) {
        // 닉네임 유효성 검사
        validateNickname(nickname);

        // 중복 확인
        if (!isNicknameAvailable(nickname, userId)) {
            throw new CustomException("NICKNAME_001", "error.nickname.already_in_use");
        }

        Users user = findUserOrThrow(userId);
        user.updateNickname(nickname);
        // LUT-873: 동시에 들어온 같은 닉네임(대소문자만 다름)은 DB 유니크 인덱스가 막는다 — 바로 flush 해 여기서 잡는다
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (NicknameUniqueIndex.isViolatedBy(e)) {
                throw new CustomException("NICKNAME_001", "error.nickname.already_in_use");
            }
            throw e;
        }

        userProfileCacheService.evictUserProfileCache(userId);
        int level = gamificationQueryFacadeService.getUserLevel(userId);
        eventPublisher.publishEvent(
                new UserProfileChangedEvent(
                        userId, nickname, user.getPicture(), level, user.getPublicCountryCode()));

        log.info("닉네임 변경: userId={}, newNickname={}", userId, nickname);

        return buildProfileInfo(user, userId);
    }

    /**
     * LUT-904: 닉네임 옆 국기 설정 — 국가(ISO 3166-1 alpha-2)와 표시 여부를 저장한다.
     *
     * <ul>
     *   <li>국가는 공백을 지우고 대문자로 받는다({@link CountryCodePolicy}). 목록에 없으면 400 {@code 030201}
     *   <li>국가가 null·빈 값이면 국가를 지우고 표시도 끈다. 국가 없이 표시를 켜면 400 {@code 030202}
     *   <li>표시 여부가 빠지면 false
     * </ul>
     *
     * <p>저장 뒤 닉네임 변경과 같은 경로로 알린다 — 프로필 캐시를 비우고(커밋 뒤에도 한 번 더) {@code UserProfileChangedEvent} 에
     * <b>공개</b> 국가를 실어 피드 글·댓글 스냅샷과 탑 이름표가 따라 바뀐다.
     */
    @Transactional
    public CountrySettingResponse updateCountry(String userId, CountrySettingRequest request) {
        String countryCode = CountryCodePolicy.normalize(request.countryCode());
        boolean show = Boolean.TRUE.equals(request.showCountryFlag());
        if (countryCode != null && !CountryCodePolicy.isKnown(countryCode)) {
            throw CountrySettingException.invalidCountry();
        }
        if (countryCode == null && show) {
            throw CountrySettingException.flagRequiresCountry();
        }

        Users user = findUserOrThrow(userId);
        user.updateCountry(countryCode, show);
        userRepository.save(user);

        evictProfileCacheNowAndAfterCommit(userId);
        int level = gamificationQueryFacadeService.getUserLevel(userId);
        eventPublisher.publishEvent(
                new UserProfileChangedEvent(
                        userId,
                        user.getNickname(),
                        user.getPicture(),
                        level,
                        user.getPublicCountryCode()));

        log.info(
                "국기 설정 변경: userId={}, countryCode={}, show={}",
                userId,
                user.getCountryCode(),
                user.isShowCountryFlag());
        return new CountrySettingResponse(user.getCountryCode(), user.isShowCountryFlag());
    }

    /**
     * LUT-904: 프로필 캐시({@code userProfile}, 5분)를 지금 비우고 커밋 뒤에 한 번 더 비운다. 트랜잭션 안에서만 비우면 커밋 전에 다른 요청이
     * 옛 값을 다시 채울 수 있다 — 국기를 끈 사람의 국가가 랭킹·길드원·탑에 최대 5분 남지 않게 한다. 커밋 뒤 비우기는 이벤트 발행보다 먼저 등록해 리스너보다 먼저
     * 돈다.
     */
    private void evictProfileCacheNowAndAfterCommit(String userId) {
        userProfileCacheService.evictUserProfileCache(userId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            userProfileCacheService.evictUserProfileCache(userId);
                        }
                    });
        }
    }

    /**
     * 닉네임 설정 필요 여부 확인 OAuth 가입 시 닉네임이 중복되어 자동 생성된 경우 true 반환
     *
     * @param userId 사용자 ID
     * @return 닉네임 설정 필요 여부
     */
    public boolean needsNicknameSetup(String userId) {
        Users user = findUserOrThrow(userId);
        return !user.isNicknameSet();
    }

    /** 닉네임 유효성 검사 */
    private void validateNickname(String nickname) {
        if (nickname == null || nickname.trim().isEmpty()) {
            throw new CustomException("NICKNAME_002", "error.nickname.empty");
        }
        if (nickname.length() < 2) {
            throw new CustomException("NICKNAME_003", "error.nickname.too_short");
        }
        if (nickname.length() > 10) {
            throw new CustomException("NICKNAME_004", "error.nickname.too_long");
        }
        // 한글, 영문, 숫자, 아랍어 허용
        if (!nickname.matches("^[가-힣a-zA-Z0-9\u0600-\u06FF]+$")) {
            throw new CustomException("NICKNAME_005", "error.nickname.invalid_chars");
        }
        // LUT-705: 탑 방문객 이름(방문객 / Visitor / ビジター / زائر) 사칭 방지
        if (ReservedNicknamePolicy.isReserved(nickname)) {
            throw new CustomException("NICKNAME_006", "error.nickname.reserved");
        }
    }

    /** 칭호 변경 (좌측/우측 동시 변경) — TitleService에 위임 */
    public TitleChangeResponse changeTitles(String userId, TitleChangeRequest request) {
        TitleChangeResultDto result =
                gamificationQueryFacadeService.changeTitles(
                        userId, request.getLeftUserTitleId(), request.getRightUserTitleId());

        return TitleChangeResponse.builder()
                .message("칭호가 변경되었습니다.")
                .leftTitle(toEquippedTitleInfo(result.leftTitle()))
                .rightTitle(toEquippedTitleInfo(result.rightTitle()))
                .build();
    }

    /**
     * 회원 탈퇴
     *
     * @param userId 사용자 ID
     */
    @Transactional
    public void withdrawUser(String userId) {
        withdraw(userId, null, null);
    }

    /**
     * LUT-584: 어드민 즉시 탈퇴 — 일반 탈퇴와 같은 정리(프로필 이미지 삭제·소셜 연동 해제·토큰 무효화·캐시 evict·탈퇴 이벤트)를 수행하고, 재가입
     * cool-down(QA-115) 을 면제해 "가입유예 기간 없이" 바로 재가입할 수 있게 한다.
     *
     * @param userId 대상 사용자 ID
     * @param adminId 처리 어드민 ID (로그용)
     * @param reason 처리 사유 (선택, 로그용)
     */
    @Transactional
    public void withdrawUserByAdmin(String userId, Long adminId, String reason) {
        withdraw(userId, adminId, reason);
    }

    private void withdraw(String userId, Long adminId, String reason) {
        boolean byAdmin = adminId != null;
        Users user = findUserOrThrow(userId);

        // 이미 탈퇴한 사용자인지 확인
        if (user.getStatus()
                == io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.UserStatus
                        .WITHDRAWN) {
            throw new CustomException("USER_002", "error.user.withdrawn");
        }

        // 프로필 이미지 삭제
        if (user.getPicture() != null) {
            profileImageStorageService.delete(user.getPicture());
        }

        // LUT-476: 소셜 로그인 연동 해제 (kakao unlink 등) — best-effort, 실패해도 탈퇴 진행
        socialUnlinkService.unlinkOnWithdrawal(user);

        // 사용자 상태를 WITHDRAWN으로 변경 (어드민 즉시 탈퇴는 재가입 cool-down 면제 표시 동반)
        if (byAdmin) {
            user.withdrawByAdmin();
        } else {
            user.withdraw();
        }
        userRepository.save(user);

        // 모든 디바이스의 JWT 토큰 즉시 무효화
        multiDeviceTokenService.logoutAllDevices(userId);

        // 캐시 무효화 (JWT 인증 필터 + 프로필 조회)
        userExistsCacheService.evictUserExistsCache(userId);
        userProfileCacheService.evictUserProfileCache(userId);

        // LUT-287: 크로스 서비스 정리(길드 멤버십 정리, DM 대화방 비활성화)를 위한 탈퇴 이벤트 발행
        eventPublisher.publishEvent(new UserWithdrawnEvent(userId));
        // LUT-937: 탈퇴는 자기소개를 지운다 — 그 번역문도 커밋 뒤 지운다
        eventPublisher.publishEvent(
                TranslationInvalidatedEvent.of(
                        ContentType.USER_BIO, TranslationCacheIds.ofString(userId)));

        if (byAdmin) {
            log.info(
                    "회원 탈퇴 처리 완료(어드민 즉시 탈퇴, 재가입 cool-down 면제): userId={}, adminId={}, reason={}",
                    userId,
                    adminId,
                    reason);
        } else {
            log.info("회원 탈퇴 처리 완료: userId={}", userId);
        }
    }

    // ============== Private Helper Methods ==============

    /** LUT-937: 자기소개 번역 — 비었거나 번역이 꺼져 있거나 실패하면 null(필드 없음) */
    private TranslationInfo translateBio(String userId, String bio, String acceptLanguage) {
        if (bio == null || bio.isBlank()) {
            return null;
        }
        long cacheId = TranslationCacheIds.ofString(userId);
        return userMessageTranslator
                .translate(ContentType.USER_BIO, Map.of(cacheId, bio), acceptLanguage)
                .get(cacheId);
    }

    private Users findUserOrThrow(String userId) {
        return userRepository
                .findById(userId)
                .orElseThrow(() -> new CustomException("USER_001", "error.user.not_found"));
    }

    private ProfileInfo buildProfileInfo(Users user, String userId) {
        // 장착된 칭호 조회
        List<UserTitleDto> equippedTitles =
                gamificationQueryFacadeService.getEquippedTitlesByUserId(userId);

        EquippedTitleInfo leftTitle = null;
        EquippedTitleInfo rightTitle = null;

        for (UserTitleDto ut : equippedTitles) {
            if (ut.equippedPosition() == TitlePosition.LEFT) {
                leftTitle = toEquippedTitleInfo(ut);
            } else if (ut.equippedPosition() == TitlePosition.RIGHT) {
                rightTitle = toEquippedTitleInfo(ut);
            }
        }

        // 팔로워/팔로잉 수 (친구 수로 대체)
        int friendCount = friendshipRepository.countFriends(userId);

        return ProfileInfo.builder()
                .userId(userId)
                .nickname(user.getDisplayName())
                .profileImageUrl(user.getPicture())
                .bio(user.getBio())
                .leftTitle(leftTitle)
                .rightTitle(rightTitle)
                .followerCount(friendCount)
                .followingCount(friendCount)
                .email(user.getEmail())
                .provider(user.getProvider())
                .build();
    }

    private ExperienceInfo buildExperienceInfo(String userId) {
        UserExperienceDto userExp =
                gamificationQueryFacadeService.getOrCreateUserExperience(userId);

        Integer nextLevelRequiredExp = getNextLevelRequiredExp(userExp.currentLevel());

        // EXP 퍼센테이지 계산: 현재 레벨 내 경험치 / 다음 레벨 필요 경험치 * 100
        int expForPercentage = userExp.currentExp() != null ? userExp.currentExp() : 0;
        double expPercentage =
                nextLevelRequiredExp != null && nextLevelRequiredExp > 0
                        ? (double) expForPercentage / nextLevelRequiredExp * 100
                        : 0;

        int currentLevel = userExp.currentLevel() != null ? userExp.currentLevel() : 1;

        return ExperienceInfo.builder()
                .currentLevel(userExp.currentLevel())
                .currentExp(userExp.currentExp())
                .totalExp(userExp.totalExp())
                .nextLevelRequiredExp(nextLevelRequiredExp)
                .expPercentage(Math.min(100, expPercentage))
                .expForPercentage(expForPercentage)
                .rarity(LevelRarityPolicy.fromLevel(currentLevel).name())
                .build();
    }

    private UserInfo buildUserInfo(Users user, String userId) {
        UserStatsDto stats = gamificationQueryFacadeService.getOrCreateUserStats(userId);

        // 가입일 (createdAt)
        LocalDate startDate =
                user.getCreatedAt() != null ? user.getCreatedAt().toLocalDate() : LocalDate.now();

        // QA-221: 함께한 일수 = 가입일부터의 경과일이 아니라 실제 출석한 일수
        long daysSinceJoined = gamificationQueryFacadeService.countAttendanceDays(userId);

        // 랭킹 퍼센타일 계산 (상위 X%)
        Double rankingPercentile =
                gamificationQueryFacadeService.calculateRankingPercentile(stats.rankingPoints());

        // 보유 칭호 수
        long titlesCount = gamificationQueryFacadeService.countUserTitles(userId);

        // LUT-717: 연속 실천(미션 완료 기준) — 연속 출석과 별개
        PracticeStreakDto practice = safePracticeStreak(userId);

        return UserInfo.builder()
                .startDate(startDate)
                .daysSinceJoined(daysSinceJoined)
                // 총 출석(마이페이지 통계 행) — 함께한 일수와 같은 출석 기록 수를 뜻이 드러나는 이름으로 한 번 더 싣는다
                .totalAttendanceDays(daysSinceJoined)
                .clearedMissionsCount(stats.totalMissionCompletions())
                .hasCompletedMission(
                        stats.totalMissionCompletions() != null
                                && stats.totalMissionCompletions() > 0)
                // QA-158: 유니크 미션북(mission_template) 클리어 수. UserStats 누적값이 아닌 실시간 distinct count.
                .clearedMissionBooksCount(
                        missionQueryFacadeService.countClearedMissionBookTemplates(userId))
                .rankingPercentile(rankingPercentile)
                .acquiredTitlesCount((int) titlesCount)
                .rankingPoints(stats.rankingPoints())
                .practiceStreakDays(practice.currentDays())
                .maxPracticeStreakDays(practice.maxDays())
                .practiceShieldsRemaining(practice.shieldsRemaining())
                .lastPracticeShieldDate(practice.lastShieldDate())
                // LUT-904: 내 설정 값 그대로(표시를 꺼도 고른 국가는 내려간다 — 설정 화면용)
                .countryCode(user.getCountryCode())
                .showCountryFlag(user.isShowCountryFlag())
                .build();
    }

    /** LUT-717: 연속 실천 조회 실패(재계산 오류 등)는 마이페이지·프로필을 막지 않고 0 으로 보인다 */
    private PracticeStreakDto safePracticeStreak(String userId) {
        try {
            PracticeStreakDto dto = gamificationQueryFacadeService.getPracticeStreak(userId);
            return dto != null ? dto : PracticeStreakDto.empty();
        } catch (Exception e) {
            log.warn("연속 실천 조회 실패: userId={}, error={}", userId, e.getMessage());
            return PracticeStreakDto.empty();
        }
    }

    private EquippedTitleInfo toEquippedTitleInfo(UserTitleDto userTitle) {
        return EquippedTitleInfo.builder()
                .userTitleId(userTitle.id())
                .titleId(userTitle.titleId())
                .name(userTitle.titleName())
                .nameEn(userTitle.titleNameEn())
                .nameAr(userTitle.titleNameAr())
                // LUT-370: nameJa 매핑 누락으로 일본어 칭호가 항상 null → ja 만 한국어 폴백되던 원인
                .nameJa(userTitle.titleNameJa())
                .nameZh(userTitle.titleNameZh())
                .displayName(userTitle.titleName())
                .rarity(userTitle.titleRarity() != null ? userTitle.titleRarity().name() : null)
                .colorCode(userTitle.titleColorCode())
                .iconUrl(userTitle.titleIconUrl())
                .build();
    }

    private PublicProfileResponse.EquippedTitleInfo toPublicEquippedTitleInfo(
            UserTitleDto userTitle) {
        return PublicProfileResponse.EquippedTitleInfo.builder()
                .titleId(userTitle.titleId())
                .name(userTitle.titleName())
                .nameEn(userTitle.titleNameEn())
                .nameAr(userTitle.titleNameAr())
                // LUT-370: nameJa 매핑 누락 — toEquippedTitleInfo 와 동일 결함
                .nameJa(userTitle.titleNameJa())
                .nameZh(userTitle.titleNameZh())
                .displayName(userTitle.titleName())
                .rarity(userTitle.titleRarity() != null ? userTitle.titleRarity().name() : null)
                .colorCode(userTitle.titleColorCode())
                .iconUrl(userTitle.titleIconUrl())
                .build();
    }

    private PublicProfileResponse.GuildInfo toGuildInfo(
            GuildMembershipInfo membership, int memberCount, TranslationInfo translation) {
        return PublicProfileResponse.GuildInfo.builder()
                .guildId(membership.guildId())
                .name(membership.guildName())
                .imageUrl(membership.guildImageUrl())
                .level(membership.guildLevel())
                .memberCount(memberCount)
                .translation(translation)
                .build();
    }

    /**
     * LUT-945: 공개 프로필의 길드 이름 번역 — 길드 화면(LUT-894 {@code GuildTranslator.translateNames})과 같은
     * 캐시({@code GUILD} 의 {@code title} 행)를 쓴다. 내 프로필에서 내가 마스터인 길드는 원문(내가 지은 이름). 번역이 실패해도 프로필은
     * 원문으로.
     */
    private Map<Long, TranslationInfo> translateGuildNames(
            List<GuildMembershipInfo> memberships, boolean ownerView, String acceptLanguage) {
        List<TranslationService.BatchItem> items =
                memberships.stream()
                        .filter(m -> !(ownerView && m.isMaster()))
                        .filter(m -> m.guildName() != null && !m.guildName().isBlank())
                        .map(
                                m ->
                                        new TranslationService.BatchItem(
                                                m.guildId(),
                                                m.guildName(),
                                                "",
                                                ContentLanguageDetector.detect(m.guildName())))
                        .toList();
        if (items.isEmpty()) {
            return Map.of();
        }
        try {
            return translationService.translateContents(
                    ContentType.GUILD,
                    items,
                    ContentLocaleContextHolder.targetLocale(acceptLanguage));
        } catch (Exception e) {
            log.warn("프로필 길드 이름 번역 실패 — 원문으로: error={}", e.getMessage());
            return Map.of();
        }
    }

    private UserTitleItem toUserTitleItem(UserTitleDto userTitle) {
        return UserTitleItem.builder()
                .userTitleId(userTitle.id())
                .titleId(userTitle.titleId())
                .name(userTitle.titleName())
                .nameEn(userTitle.titleNameEn())
                .nameAr(userTitle.titleNameAr())
                .nameJa(userTitle.titleNameJa())
                .nameZh(userTitle.titleNameZh())
                .displayName(userTitle.titleName())
                .description(userTitle.titleDescription())
                .descriptionEn(userTitle.titleDescriptionEn())
                .descriptionAr(userTitle.titleDescriptionAr())
                .descriptionJa(userTitle.titleDescriptionJa())
                .descriptionZh(userTitle.titleDescriptionZh())
                .rarity(userTitle.titleRarity() != null ? userTitle.titleRarity().name() : null)
                .positionType(
                        userTitle.titlePositionType() != null
                                ? userTitle.titlePositionType().name()
                                : null)
                .colorCode(userTitle.titleColorCode())
                .iconUrl(userTitle.titleIconUrl())
                .isEquipped(userTitle.isEquipped())
                .equippedPosition(
                        userTitle.equippedPosition() != null
                                ? userTitle.equippedPosition().name()
                                : null)
                .acquiredAt(userTitle.acquiredAt())
                .build();
    }

    private Integer getNextLevelRequiredExp(int currentLevel) {
        // 다음 레벨의 required_exp를 조회 (레벨 1→2로 가려면 레벨 2의 required_exp가 필요)
        UserLevelConfig nextConfig =
                userLevelConfigCacheService.getLevelConfigByLevel(currentLevel + 1);
        if (nextConfig != null && nextConfig.getRequiredExp() > 0) {
            return nextConfig.getRequiredExp();
        }
        // 현재 레벨 config의 required_exp로 폴백 (0이 아닌 경우만)
        UserLevelConfig currentConfig =
                userLevelConfigCacheService.getLevelConfigByLevel(currentLevel);
        if (currentConfig != null && currentConfig.getRequiredExp() > 0) {
            return currentConfig.getRequiredExp();
        }
        return 100 + (currentLevel - 1) * 50; // 기본 공식
    }
}
