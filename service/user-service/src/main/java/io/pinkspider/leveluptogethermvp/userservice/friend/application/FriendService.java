package io.pinkspider.leveluptogethermvp.userservice.friend.application;

import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.event.FriendRemovedEvent;
import io.pinkspider.global.event.FriendRequestAcceptedEvent;
import io.pinkspider.global.event.FriendRequestEvent;
import io.pinkspider.global.event.FriendRequestProcessedEvent;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.translation.TitleNameUtils;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.dto.FriendRequestResponse;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.dto.FriendResponse;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.entity.Friendship;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.enums.FriendshipStatus;
import io.pinkspider.leveluptogethermvp.userservice.friend.infrastructure.FriendshipRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
@Transactional(readOnly = true)
public class FriendService {

    private final FriendshipRepository friendshipRepository;
    private final FriendCacheService friendCacheService;
    private final ApplicationEventPublisher eventPublisher;
    private final UserRepository userRepository;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final UserMessageTranslator userMessageTranslator;

    // 친구 요청 보내기
    @Transactional
    public FriendRequestResponse sendFriendRequest(String userId, String friendId, String message) {
        if (userId.equals(friendId)) {
            throw new IllegalArgumentException("자기 자신에게 친구 요청을 보낼 수 없습니다.");
        }

        // LUT-383: 한 쌍에 행이 2개(상대 차단 + 내 shadow 요청 등)일 수 있어 방향별로 조회한다.
        Optional<Friendship> mine = friendshipRepository.findByUserIdAndFriendId(userId, friendId);
        Optional<Friendship> theirs =
                friendshipRepository.findByUserIdAndFriendId(friendId, userId);

        if (mine.filter(Friendship::isAccepted).isPresent()
                || theirs.filter(Friendship::isAccepted).isPresent()) {
            throw new IllegalStateException("이미 친구입니다.");
        }
        if (mine.filter(Friendship::isPending).isPresent()
                || theirs.filter(Friendship::isPending).isPresent()) {
            throw new IllegalStateException("이미 친구 요청이 진행 중입니다.");
        }
        // 내가 차단한 상대 — 차단자는 자신의 차단 사실을 아는 쪽이므로 에러를 그대로 노출한다
        if (mine.filter(Friendship::isBlocked).isPresent()) {
            throw new IllegalStateException("차단된 사용자에게 친구 요청을 보낼 수 없습니다.");
        }

        // LUT-383: 조용한 차단(shadow block) — 상대가 나를 차단한 경우에도 요청을 정상 저장한다.
        // 내 화면에는 '요청됨'이 자연스럽게 유지되고, 상대 받은 목록에서는 쿼리로 숨겨지며
        // (findPendingRequestsReceived), 알림 이벤트만 발행하지 않는다. 차단 해제 시 자연 노출.
        boolean shadowBlocked = theirs.filter(Friendship::isBlocked).isPresent();

        // REJECTED 상태인 경우: 기존 레코드를 재사용하여 다시 요청 (내 행 우선)
        Optional<Friendship> rejected =
                mine.filter(Friendship::isRejected).or(() -> theirs.filter(Friendship::isRejected));
        Friendship saved;
        if (rejected.isPresent()) {
            Friendship friendship = rejected.get();
            friendship.resendRequest(userId, friendId, message);
            saved = friendshipRepository.save(friendship);
            log.info("친구 요청 재전송 (거절 후): {} -> {}", userId, friendId);
        } else {
            saved = friendshipRepository.save(Friendship.createRequest(userId, friendId, message));
            log.info("친구 요청 전송: {} -> {} (shadowBlocked={})", userId, friendId, shadowBlocked);
        }

        if (!shadowBlocked) {
            // 친구 요청 이벤트 발행 (알림·푸시)
            Users requester = userRepository.findById(userId).orElse(null);
            String requesterNickname = requester != null ? requester.getNickname() : "사용자";
            eventPublisher.publishEvent(
                    new FriendRequestEvent(userId, friendId, requesterNickname, saved.getId()));
        }

        return FriendRequestResponse.simpleFrom(saved);
    }

    // 친구 요청 수락
    @Transactional
    public FriendResponse acceptFriendRequest(String userId, Long requestId) {
        Friendship friendship =
                friendshipRepository
                        .findById(requestId)
                        .orElseThrow(() -> new IllegalArgumentException("친구 요청을 찾을 수 없습니다."));

        if (!friendship.getFriendId().equals(userId)) {
            throw new IllegalStateException("본인에게 온 요청만 수락할 수 있습니다.");
        }

        friendship.accept();

        // 양쪽 사용자의 친구 캐시 무효화
        friendCacheService.evictBothFriendCaches(userId, friendship.getUserId());

        // 친구 요청 처리 완료 이벤트 발행 (알림 삭제용)
        eventPublisher.publishEvent(new FriendRequestProcessedEvent(userId, requestId));

        // 친구 요청 수락 이벤트 발행
        Users accepter = userRepository.findById(userId).orElse(null);
        String accepterNickname = accepter != null ? accepter.getNickname() : "사용자";
        eventPublisher.publishEvent(
                new FriendRequestAcceptedEvent(
                        userId, friendship.getUserId(), accepterNickname, friendship.getId()));

        log.info("친구 요청 수락: {} accepted {}", userId, friendship.getUserId());
        return FriendResponse.simpleFrom(friendship, userId);
    }

    // 친구 요청 거절
    @Transactional
    public void rejectFriendRequest(String userId, Long requestId) {
        Friendship friendship =
                friendshipRepository
                        .findById(requestId)
                        .orElseThrow(() -> new IllegalArgumentException("친구 요청을 찾을 수 없습니다."));

        if (!friendship.getFriendId().equals(userId)) {
            throw new IllegalStateException("본인에게 온 요청만 거절할 수 있습니다.");
        }

        friendship.reject();

        // 친구 요청 처리 완료 이벤트 발행 (알림 삭제용)
        eventPublisher.publishEvent(new FriendRequestProcessedEvent(userId, requestId));

        // LUT-396: 조용한 거절 — 요청자에게 거절 사실이 알림으로 통지되지 않아야 한다.
        // (참고: 차단·친구삭제와 동일하게 상대방에게 알림을 보내지 않는 액션. 수락만 알림 발송)
        log.info("친구 요청 거절: {} rejected {}", userId, friendship.getUserId());
    }

    // 친구 삭제
    @Transactional
    public void removeFriend(String userId, String friendId) {
        Friendship friendship =
                friendshipRepository
                        .findFriendship(userId, friendId)
                        .orElseThrow(() -> new IllegalArgumentException("친구 관계를 찾을 수 없습니다."));

        if (!friendship.isAccepted()) {
            throw new IllegalStateException("친구 관계가 아닙니다.");
        }

        friendshipRepository.delete(friendship);

        // 양쪽 사용자의 친구 캐시 무효화
        friendCacheService.evictBothFriendCaches(userId, friendId);

        // 친구 삭제 이벤트 발행 (카운터 감소용)
        eventPublisher.publishEvent(new FriendRemovedEvent(userId, friendId));

        log.info("친구 삭제: {} removed {}", userId, friendId);
    }

    // 사용자 차단
    @Transactional
    public void blockUser(String userId, String targetId) {
        if (userId.equals(targetId)) {
            throw new IllegalArgumentException("자기 자신을 차단할 수 없습니다.");
        }
        Optional<Friendship> existing =
                friendshipRepository.findByUserIdAndFriendId(userId, targetId);

        if (existing.isPresent()) {
            Friendship friendship = existing.get();
            boolean wasAccepted = friendship.isAccepted();
            friendship.block();
            if (wasAccepted) {
                eventPublisher.publishEvent(new FriendRemovedEvent(userId, targetId));
            }
        } else {
            Friendship friendship =
                    Friendship.builder()
                            .userId(userId)
                            .friendId(targetId)
                            .status(FriendshipStatus.BLOCKED)
                            .build();
            friendship.block();
            friendshipRepository.save(friendship);
        }

        // LUT-367: 반대 방향 행 정리 — 친구 관계는 한 행(요청자→수신자)이라 상대가 만든
        // ACCEPTED/PENDING 행이 남으면 차단 후에도 친구로 집계되거나 미처리 요청이
        // 수락되는 엣지가 생긴다. 상대도 나를 차단한 행(BLOCKED)만 유지한다.
        friendshipRepository
                .findByUserIdAndFriendId(targetId, userId)
                .filter(reverse -> !reverse.isBlocked())
                .ifPresent(
                        reverse -> {
                            if (reverse.isAccepted()) {
                                eventPublisher.publishEvent(
                                        new FriendRemovedEvent(userId, targetId));
                            }
                            friendshipRepository.delete(reverse);
                        });

        // 양쪽 사용자의 친구 캐시 무효화 (기존 친구 관계가 차단으로 변경될 수 있음)
        friendCacheService.evictBothFriendCaches(userId, targetId);

        log.info("사용자 차단: {} blocked {}", userId, targetId);
    }

    // 차단 해제
    @Transactional
    public void unblockUser(String userId, String targetId) {
        Friendship friendship =
                friendshipRepository
                        .findByUserIdAndFriendId(userId, targetId)
                        .orElseThrow(() -> new IllegalArgumentException("차단 관계를 찾을 수 없습니다."));

        if (!friendship.isBlocked()) {
            throw new IllegalStateException("차단된 사용자가 아닙니다.");
        }

        friendshipRepository.delete(friendship);

        // 양쪽 사용자의 친구 캐시 무효화
        friendCacheService.evictBothFriendCaches(userId, targetId);

        log.info("차단 해제: {} unblocked {}", userId, targetId);
    }

    // 친구 목록 조회
    public Page<FriendResponse> getFriends(String userId, Pageable pageable) {
        return getFriends(userId, pageable, null);
    }

    /** LUT-255: locale에 맞는 칭호명으로 응답 */
    public Page<FriendResponse> getFriends(String userId, Pageable pageable, String locale) {
        Page<Friendship> friendships = friendshipRepository.findFriends(userId, pageable);

        // 친구 ID 목록 추출
        List<String> friendIds =
                friendships.getContent().stream()
                        .map(f -> f.getUserId().equals(userId) ? f.getFriendId() : f.getUserId())
                        .toList();

        // 사용자 정보, 레벨, 좌/우 칭호, 장착 아이템 희귀도 조회
        Map<String, Users> userMap = getUserMap(friendIds);
        Map<String, Integer> levelMap = getLevelMap(friendIds);
        Map<String, EquippedTitlePair> titlePairMap = getEquippedTitlePairMap(friendIds, locale);
        Map<String, List<EquippedItemRarityDto>> itemRarityMap =
                getEquippedItemRarityMap(friendIds);
        Set<String> subscriberIds = getSubscriberIds(friendIds);

        return friendships.map(
                friendship -> {
                    String friendId =
                            friendship.getUserId().equals(userId)
                                    ? friendship.getFriendId()
                                    : friendship.getUserId();
                    Users friend = userMap.get(friendId);
                    EquippedTitlePair titlePair =
                            titlePairMap.getOrDefault(friendId, EquippedTitlePair.EMPTY);
                    return FriendResponse.from(
                            friendship,
                            userId,
                            friend != null ? friend.getNickname() : null,
                            friend != null ? friend.getPublicCountryCode() : null,
                            friend != null ? friend.getPicture() : null,
                            levelMap.getOrDefault(friendId, 1),
                            titlePair.left(),
                            titlePair.leftRarity(),
                            titlePair.right(),
                            titlePair.rightRarity(),
                            itemRarityMap.getOrDefault(friendId, List.of()),
                            subscriberIds.contains(friendId));
                });
    }

    // 전체 친구 목록 조회
    public List<FriendResponse> getAllFriends(String userId) {
        return getAllFriends(userId, null);
    }

    /** LUT-255: locale에 맞는 칭호명으로 응답 */
    public List<FriendResponse> getAllFriends(String userId, String locale) {
        List<Friendship> friendships = friendshipRepository.findAllFriends(userId);

        // 친구 ID 목록 추출
        List<String> friendIds =
                friendships.stream()
                        .map(f -> f.getUserId().equals(userId) ? f.getFriendId() : f.getUserId())
                        .toList();

        // 사용자 정보, 레벨, 좌/우 칭호, 장착 아이템 희귀도 조회
        Map<String, Users> userMap = getUserMap(friendIds);
        Map<String, Integer> levelMap = getLevelMap(friendIds);
        Map<String, EquippedTitlePair> titlePairMap = getEquippedTitlePairMap(friendIds, locale);
        Map<String, List<EquippedItemRarityDto>> itemRarityMap =
                getEquippedItemRarityMap(friendIds);
        Set<String> subscriberIds = getSubscriberIds(friendIds);

        return friendships.stream()
                .map(
                        friendship -> {
                            String friendId =
                                    friendship.getUserId().equals(userId)
                                            ? friendship.getFriendId()
                                            : friendship.getUserId();
                            Users friend = userMap.get(friendId);
                            EquippedTitlePair titlePair =
                                    titlePairMap.getOrDefault(friendId, EquippedTitlePair.EMPTY);
                            return FriendResponse.from(
                                    friendship,
                                    userId,
                                    friend != null ? friend.getNickname() : null,
                                    friend != null ? friend.getPublicCountryCode() : null,
                                    friend != null ? friend.getPicture() : null,
                                    levelMap.getOrDefault(friendId, 1),
                                    titlePair.left(),
                                    titlePair.leftRarity(),
                                    titlePair.right(),
                                    titlePair.rightRarity(),
                                    itemRarityMap.getOrDefault(friendId, List.of()),
                                    subscriberIds.contains(friendId));
                        })
                .toList();
    }

    // 사용자 정보 조회 헬퍼 메서드
    private Map<String, Users> getUserMap(List<String> userIds) {
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(Users::getId, u -> u));
    }

    // 레벨 정보 조회 헬퍼 메서드 (배치 조회)
    private Map<String, Integer> getLevelMap(List<String> userIds) {
        return gamificationQueryFacadeService.getUserLevelMap(userIds);
    }

    /** LUT-424: 장착 아이템 희귀도 배치 조회 — 썸네일 표식용 데코 데이터라 실패 시 빈 배열로 응답한다. */
    private Map<String, List<EquippedItemRarityDto>> getEquippedItemRarityMap(
            List<String> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        try {
            return gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(userIds);
        } catch (Exception e) {
            log.warn("장착 아이템 희귀도 조회 실패 - 아이템 표식 없이 응답: {}", e.getMessage());
            return Map.of();
        }
    }

    /**
     * LUT-1037: 구독 권한(활성·체험·유예 기간)이 있는 유저 ID 배치 조회 — 썸네일 테두리용 데코 데이터라 실패 시 빈 집합(false)으로 응답한다.
     * 피드·프로필과 같은 판정.
     */
    private Set<String> getSubscriberIds(List<String> userIds) {
        if (userIds.isEmpty()) {
            return Collections.emptySet();
        }
        try {
            return gamificationQueryFacadeService.getSubscribedUserIds(userIds);
        } catch (Exception e) {
            log.warn("구독자 여부 조회 실패 - 테두리 없이 응답: {}", e.getMessage());
            return Collections.emptySet();
        }
    }

    // 좌/우 칭호 모두 배치 조회 (QA-93, LUT-255: locale 반영)
    private Map<String, EquippedTitlePair> getEquippedTitlePairMap(
            List<String> userIds, String locale) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<String, List<UserTitleDto>> titlesByUser =
                gamificationQueryFacadeService.getEquippedTitlesByUserIds(userIds);

        return titlesByUser.entrySet().stream()
                .collect(
                        Collectors.toMap(
                                Map.Entry::getKey,
                                e -> EquippedTitlePair.from(e.getValue(), locale)));
    }

    /** 좌/우 장착 칭호 이름 + 등급 페어. QA-114: 칭호 등급(rarity)도 함께 내려줘서 프론트가 등급별 색상을 적용할 수 있게 함. */
    private record EquippedTitlePair(
            String left, String leftRarity, String right, String rightRarity) {
        static final EquippedTitlePair EMPTY = new EquippedTitlePair(null, null, null, null);

        static EquippedTitlePair from(List<UserTitleDto> titles, String locale) {
            String left = null;
            String leftRarity = null;
            String right = null;
            String rightRarity = null;
            if (titles != null) {
                for (UserTitleDto t : titles) {
                    if (t.equippedPosition() == TitlePosition.LEFT) {
                        left = TitleNameUtils.localizedTitleName(t, locale);
                        leftRarity = t.titleRarity() != null ? t.titleRarity().name() : null;
                    } else if (t.equippedPosition() == TitlePosition.RIGHT) {
                        right = TitleNameUtils.localizedTitleName(t, locale);
                        rightRarity = t.titleRarity() != null ? t.titleRarity().name() : null;
                    }
                }
            }
            return new EquippedTitlePair(left, leftRarity, right, rightRarity);
        }
    }

    /**
     * 받은 친구 요청 목록. LUT-938: 요청 메시지를 읽는 사람 언어로 번역해 {@code translation} 에 싣는다(번역이 꺼져 있거나 실패하면 원문만).
     *
     * @param acceptLanguage 화면 언어 헤더 (기기·브라우저 언어 헤더가 있으면 번역은 그 언어로)
     */
    public List<FriendRequestResponse> getPendingRequestsReceived(
            String userId, String acceptLanguage) {
        List<Friendship> friendships = friendshipRepository.findPendingRequestsReceived(userId);

        // 요청자 ID 목록 추출
        List<String> requesterIds = friendships.stream().map(Friendship::getUserId).toList();

        // 사용자 정보 조회
        Map<String, Users> userMap =
                userRepository.findAllById(requesterIds).stream()
                        .collect(Collectors.toMap(Users::getId, u -> u));

        // 레벨 정보 배치 조회
        Map<String, Integer> levelMap =
                gamificationQueryFacadeService.getUserLevelMap(requesterIds);

        List<FriendRequestResponse> responses =
                friendships.stream()
                        .map(
                                friendship -> {
                                    Users requester = userMap.get(friendship.getUserId());
                                    String nickname =
                                            requester != null ? requester.getNickname() : null;
                                    // LUT-905: 공개 국가(국기 표시를 켠 요청자만)
                                    String countryCode =
                                            requester != null
                                                    ? requester.getPublicCountryCode()
                                                    : null;
                                    String profileImageUrl =
                                            requester != null ? requester.getPicture() : null;
                                    Integer level =
                                            levelMap.getOrDefault(friendship.getUserId(), 1);
                                    return FriendRequestResponse.from(
                                            friendship,
                                            nickname,
                                            countryCode,
                                            profileImageUrl,
                                            level);
                                })
                        .toList();
        applyMessageTranslations(responses, acceptLanguage);
        return responses;
    }

    /** LUT-938: 메시지가 있는 요청만 묶어 번역한다 */
    private void applyMessageTranslations(
            List<FriendRequestResponse> responses, String acceptLanguage) {
        Map<Long, String> messages = new LinkedHashMap<>();
        for (FriendRequestResponse response : responses) {
            if (response.getMessage() != null) {
                messages.put(response.getId(), response.getMessage());
            }
        }
        Map<Long, TranslationInfo> translations =
                userMessageTranslator.translate(
                        ContentType.FRIEND_REQUEST, messages, acceptLanguage);
        for (FriendRequestResponse response : responses) {
            response.setTranslation(translations.get(response.getId()));
        }
    }

    // 보낸 친구 요청 목록
    public List<FriendRequestResponse> getPendingRequestsSent(String userId) {
        return friendshipRepository.findPendingRequestsSent(userId).stream()
                .map(FriendRequestResponse::simpleFrom)
                .toList();
    }

    // 차단 목록 조회
    public List<FriendResponse> getBlockedUsers(String userId) {
        return getBlockedUsers(userId, null);
    }

    /** LUT-367: 차단 목록 — 차단 해제 UI용으로 닉네임/사진/레벨/칭호를 포함해 내린다 */
    public List<FriendResponse> getBlockedUsers(String userId, String locale) {
        List<Friendship> blocked = friendshipRepository.findBlockedUsers(userId);

        List<String> targetIds = blocked.stream().map(Friendship::getFriendId).toList();

        Map<String, Users> userMap = getUserMap(targetIds);
        Map<String, Integer> levelMap = getLevelMap(targetIds);
        Map<String, EquippedTitlePair> titlePairMap = getEquippedTitlePairMap(targetIds, locale);
        Map<String, List<EquippedItemRarityDto>> itemRarityMap =
                getEquippedItemRarityMap(targetIds);
        Set<String> subscriberIds = getSubscriberIds(targetIds);

        return blocked.stream()
                .map(
                        friendship -> {
                            String targetId = friendship.getFriendId();
                            Users target = userMap.get(targetId);
                            EquippedTitlePair titlePair =
                                    titlePairMap.getOrDefault(targetId, EquippedTitlePair.EMPTY);
                            return FriendResponse.from(
                                    friendship,
                                    userId,
                                    target != null ? target.getNickname() : null,
                                    target != null ? target.getPublicCountryCode() : null,
                                    target != null ? target.getPicture() : null,
                                    levelMap.getOrDefault(targetId, 1),
                                    titlePair.left(),
                                    titlePair.leftRarity(),
                                    titlePair.right(),
                                    titlePair.rightRarity(),
                                    itemRarityMap.getOrDefault(targetId, List.of()),
                                    subscriberIds.contains(targetId));
                        })
                .toList();
    }

    /** LUT-367: 차단한 유저 ID 목록 (파사드 — 피드/댓글 필터링용) */
    public List<String> getBlockedUserIds(String userId) {
        return friendshipRepository.findBlockedUserIds(userId);
    }

    /** LUT-367: 양방향 차단 여부 (파사드 — DM/알림 차단용) */
    public boolean isBlockedBetween(String userId1, String userId2) {
        return friendshipRepository.isBlockedBetween(userId1, userId2);
    }

    // 친구 수 조회
    public int getFriendCount(String userId) {
        return friendshipRepository.countFriends(userId);
    }

    // 친구 여부 확인
    public boolean areFriends(String userId, String friendId) {
        return friendshipRepository.areFriends(userId, friendId);
    }

    // 차단 여부 확인
    public boolean isBlocked(String userId, String targetId) {
        return friendshipRepository.isBlocked(userId, targetId);
    }

    // 친구 요청 취소
    @Transactional
    public void cancelFriendRequest(String userId, Long requestId) {
        Friendship friendship =
                friendshipRepository
                        .findById(requestId)
                        .orElseThrow(() -> new IllegalArgumentException("친구 요청을 찾을 수 없습니다."));

        if (!friendship.getUserId().equals(userId)) {
            throw new IllegalStateException("본인이 보낸 요청만 취소할 수 있습니다.");
        }

        if (!friendship.isPending()) {
            throw new IllegalStateException("대기 중인 요청만 취소할 수 있습니다.");
        }

        friendshipRepository.delete(friendship);
        log.info("친구 요청 취소: {} cancelled request to {}", userId, friendship.getFriendId());
    }
}
