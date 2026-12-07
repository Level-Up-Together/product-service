package io.pinkspider.leveluptogethermvp.userservice.profile.application;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.userservice.core.application.UserExistsCacheService;
import io.pinkspider.leveluptogethermvp.userservice.friend.application.FriendCacheService;
import io.pinkspider.leveluptogethermvp.userservice.friend.application.FriendService;
import io.pinkspider.leveluptogethermvp.userservice.preference.infrastructure.UserUiPreferenceRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 외부 서비스용 사용자 Facade userservice 외부에서 user_db에 직접 접근하지 않고 이 서비스를 통해 조회한다. */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "userTransactionManager")
public class UserQueryFacadeService implements UserQueryFacade {

    private final UserProfileCacheService userProfileCacheService;
    private final UserExistsCacheService userExistsCacheService;
    private final FriendCacheService friendCacheService;
    private final FriendService friendService;
    private final UserRepository userRepository;
    private final UserUiPreferenceRepository userUiPreferenceRepository;

    // ========== 프로필 조회 (캐시) ==========

    public UserProfileInfo getUserProfile(String userId) {
        return userProfileCacheService.getUserProfile(userId);
    }

    public Map<String, UserProfileInfo> getUserProfiles(List<String> userIds) {
        return userProfileCacheService.getUserProfiles(userIds);
    }

    public String getUserNickname(String userId) {
        return userProfileCacheService.getUserNickname(userId);
    }

    public String getUserEmail(String userId) {
        return userProfileCacheService.getUserEmail(userId);
    }

    /** LUT-904: 공개 국가 코드 — 프로필 전체(레벨·칭호) 대신 users 한 행만 읽는다 */
    @Override
    public String getPublicCountryCode(String userId) {
        return userProfileCacheService.getPublicCountryCode(userId);
    }

    /** LUT-905: 공개 국가 묶음 조회 — IN 절을 이 크기로 나눠 묻는다(채팅·글 목록은 한 번에 끝난다) */
    static final int PUBLIC_COUNTRY_CHUNK_SIZE = 500;

    /** LUT-905: 여러 유저의 공개 국가 — users 를 한 번에 읽는다(캐시 없음, PK IN). 국기를 켠 유저만 담는다. null·중복 ID 는 건너뛴다. */
    @Override
    public Map<String, String> getPublicCountryCodes(java.util.Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<String> ids = userIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        Map<String, String> byId = new java.util.HashMap<>();
        for (int from = 0; from < ids.size(); from += PUBLIC_COUNTRY_CHUNK_SIZE) {
            List<String> chunk =
                    ids.subList(from, Math.min(from + PUBLIC_COUNTRY_CHUNK_SIZE, ids.size()));
            for (Object[] row : userRepository.findPublicCountryCodesByIdIn(chunk)) {
                byId.put((String) row[0], (String) row[1]);
            }
        }
        return byId;
    }

    // ========== 캐시 무효화 ==========

    public void evictUserProfileCache(String userId) {
        userProfileCacheService.evictUserProfileCache(userId);
    }

    // ========== 활성 사용자 필터링 ==========

    public List<String> getActiveUserIds(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return userRepository.findActiveUserIds(userIds);
    }

    @Override
    public List<String> findAllActiveUserIds() {
        return userRepository.findAllActiveUserIds();
    }

    // ========== 존재 확인 ==========

    public boolean userExistsById(String userId) {
        return userExistsCacheService.existsById(userId);
    }

    // ========== 신규 유저 확인 ==========

    /**
     * 오늘 가입한 신규 유저인지 확인.
     *
     * <p>LUT-597: 출석 "가입 첫날 제외" 규칙이 폐지되어 product 안에 호출처가 없다. kernel {@code UserQueryFacade} 인터페이스
     * 호환을 위해 유지한다. UTC 날짜 비교(JVM 기본 UTC)라 유저 타임존 기준 "오늘"과 다를 수 있다.
     */
    public boolean isNewUserToday(String userId) {
        return userRepository
                .findById(userId)
                .map(
                        user ->
                                user.getCreatedAt() != null
                                        && user.getCreatedAt()
                                                .toLocalDate()
                                                .equals(LocalDate.now()))
                .orElse(false);
    }

    // ========== 닉네임 직접 조회 ==========

    public String findUserNickname(String userId) {
        return userRepository.findById(userId).map(Users::getNickname).orElse(null);
    }

    /** LUT-328: 닉네임 검색 결과 상한 — 어드민 검색 IN 절 폭주 방지 */
    private static final int NICKNAME_SEARCH_LIMIT = 200;

    @Override
    public List<String> findUserIdsByNicknameContaining(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        return userRepository.findIdsByNicknameContaining(
                keyword.trim(), PageRequest.of(0, NICKNAME_SEARCH_LIMIT));
    }

    // ========== 피드 공개범위 선호 ==========

    @Override
    public String getPreferredFeedVisibility(String userId) {
        return userRepository
                .findById(userId)
                .map(Users::getPreferredFeedVisibility)
                .orElse("PUBLIC");
    }

    @Override
    @Transactional(transactionManager = "userTransactionManager")
    public void updatePreferredFeedVisibility(String userId, String feedVisibility) {
        userRepository
                .findById(userId)
                .ifPresent(
                        user -> {
                            user.updatePreferredFeedVisibility(feedVisibility);
                            userRepository.save(user);
                        });
    }

    // ========== 탑 자동 착석 (LUT-632) ==========

    /** 저장된 설정이 없으면 기본 켬 */
    @Override
    public boolean isTowerAutoSeatEnabled(String userId) {
        return userUiPreferenceRepository
                .findByUserId(userId)
                .map(p -> !Boolean.FALSE.equals(p.getTowerAutoSeat()))
                .orElse(true);
    }

    // ========== 선호 타임존 ==========

    @Override
    public String getPreferredTimezone(String userId) {
        return userRepository
                .findById(userId)
                .map(Users::getPreferredTimezone)
                .orElse("Asia/Seoul");
    }

    @Override
    public Map<String, String> getPreferredTimezones(java.util.Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return java.util.Map.of();
        }
        Map<String, String> byId = new java.util.HashMap<>();
        for (Object[] row : userRepository.findPreferredTimezonesByIdIn(userIds)) {
            String tz = (String) row[1];
            byId.put((String) row[0], tz != null ? tz : "Asia/Seoul");
        }
        // 조회되지 않은(탈퇴/삭제 등) 유저도 기본값으로 채워 항상 요청 ID 전체를 담아 돌려준다.
        for (String userId : userIds) {
            byId.putIfAbsent(userId, "Asia/Seoul");
        }
        return byId;
    }

    /** LUT-543: 가입 시각(UTC) 배치 조회 — 조회되지 않은 유저·값이 없는 행은 결과에서 빠진다. */
    @Override
    public Map<String, LocalDateTime> getCreatedAts(java.util.Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return java.util.Map.of();
        }
        Map<String, LocalDateTime> byId = new java.util.HashMap<>();
        for (Object[] row : userRepository.findCreatedAtsByIdIn(userIds)) {
            if (row[1] != null) {
                byId.put((String) row[0], (LocalDateTime) row[1]);
            }
        }
        return byId;
    }

    // ========== 친구 관계 ==========

    public List<String> getFriendIds(String userId) {
        return friendCacheService.getFriendIds(userId);
    }

    public boolean areFriends(String userId1, String userId2) {
        return friendService.areFriends(userId1, userId2);
    }

    // ========== 차단 관계 (LUT-367) ==========

    public List<String> getBlockedUserIds(String userId) {
        return friendService.getBlockedUserIds(userId);
    }

    public boolean isBlockedBetween(String userId1, String userId2) {
        return friendService.isBlockedBetween(userId1, userId2);
    }
}
