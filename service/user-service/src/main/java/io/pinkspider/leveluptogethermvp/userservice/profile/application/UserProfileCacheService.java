package io.pinkspider.leveluptogethermvp.userservice.profile.application;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.TitleInfoDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 사용자 프로필 캐싱 서비스 - 피드 생성, 길드 멤버 조회 등에서 사용되는 사용자 정보 캐싱 - 다수의 서비스 호출을 하나로 통합하여 성능 개선 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class UserProfileCacheService {

    private final UserRepository userRepository;
    private final GamificationQueryFacade gamificationQueryFacadeService;

    public UserProfileCacheService(
            UserRepository userRepository, GamificationQueryFacade gamificationQueryFacadeService) {
        this.userRepository = userRepository;
        this.gamificationQueryFacadeService = gamificationQueryFacadeService;
    }

    /**
     * 사용자 프로필 정보 조회 (캐싱) - nickname, picture, level, titleName, titleRarity, titleColorCode 포함 -
     * TTL: 5분 (RedisConfig에서 설정)
     */
    @Cacheable(value = "userProfile", key = "#userId")
    public UserProfileInfo getUserProfile(String userId) {
        log.debug("캐시 미스 - DB에서 사용자 프로필 조회: userId={}", userId);

        // 사용자 정보 조회
        Users user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.warn("사용자를 찾을 수 없음: userId={}", userId);
            return UserProfileInfo.defaultProfile(userId);
        }

        // 사용자 레벨 조회
        int level = gamificationQueryFacadeService.getUserLevel(userId);

        // 사용자 칭호 조회 (캐시 사용)
        TitleInfoDto titleInfo =
                gamificationQueryFacadeService.getCombinedEquippedTitleInfo(userId);

        // LUT-904: 공개 국가(표시를 켠 경우에만)만 담는다 — 이 DTO 는 랭킹·길드원·피드·탑에 그대로 쓰인다
        return new UserProfileInfo(
                userId,
                user.getNickname(),
                user.getPicture(),
                level,
                titleInfo.name(),
                titleInfo.rarity(),
                titleInfo.colorCode(),
                user.getPublicCountryCode());
    }

    /** LUT-904: 공개 국가 코드만 — 캐시 없이 users 한 행(피드 생성처럼 국가만 필요한 곳용, 레벨·칭호 조회를 하지 않는다) */
    public String getPublicCountryCode(String userId) {
        return userRepository.findById(userId).map(Users::getPublicCountryCode).orElse(null);
    }

    /** 사용자 프로필 캐시 무효화 - 닉네임, 프로필 사진, 레벨, 칭호 변경 시 호출 */
    /** 여러 사용자 프로필 배치 조회 - 개별 캐시 활용 (userId별 @Cacheable) - 랭킹, 멤버 목록 등 배치 조회에 사용 */
    public Map<String, UserProfileInfo> getUserProfiles(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userIds.stream()
                .distinct()
                .collect(Collectors.toMap(Function.identity(), this::getUserProfile));
    }

    /** 사용자 닉네임만 조회 (캐시 활용) - 채팅 알림, 이벤트 발행 등 닉네임만 필요한 경우 */
    public String getUserNickname(String userId) {
        return getUserProfile(userId).nickname();
    }

    /** 사용자 이메일 조회 (캐싱 없음 — 문의 등록 등 드문 호출용) */
    public String getUserEmail(String userId) {
        return userRepository.findById(userId).map(Users::getEmail).orElse(null);
    }

    @CacheEvict(value = "userProfile", key = "#userId")
    public void evictUserProfileCache(String userId) {
        log.debug("사용자 프로필 캐시 무효화: userId={}", userId);
    }
}
