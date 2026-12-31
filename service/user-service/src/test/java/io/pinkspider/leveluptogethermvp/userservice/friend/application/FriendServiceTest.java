package io.pinkspider.leveluptogethermvp.userservice.friend.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.event.FriendRemovedEvent;
import io.pinkspider.global.event.FriendRequestAcceptedEvent;
import io.pinkspider.global.event.FriendRequestEvent;
import io.pinkspider.global.event.FriendRequestProcessedEvent;
import io.pinkspider.global.event.FriendRequestRejectedEvent;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.UserTitleDto;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class FriendServiceTest {

    @Mock private FriendshipRepository friendshipRepository;

    @Mock private FriendCacheService friendCacheService;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private UserRepository userRepository;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @Mock private UserMessageTranslator userMessageTranslator;

    @InjectMocks private FriendService friendService;

    private static final String TEST_USER_ID = "test-user-123";
    private static final String FRIEND_USER_ID = "friend-user-456";

    private Friendship createTestFriendship(
            Long id, String userId, String friendId, FriendshipStatus status) {
        Friendship friendship =
                Friendship.builder().userId(userId).friendId(friendId).status(status).build();
        setId(friendship, id);
        return friendship;
    }

    private Users createTestUser(String userId, String nickname) {
        Users user = Users.builder().nickname(nickname).email(userId + "@test.com").build();
        setId(user, userId);
        return user;
    }

    @Nested
    @DisplayName("sendFriendRequest 테스트")
    class SendFriendRequestTest {

        @Test
        @DisplayName("친구 요청을 정상적으로 보낸다")
        void sendFriendRequest_success() {
            // given (LUT-383: 방향별 조회 — 미스텁 findByUserIdAndFriendId 는 Optional.empty)
            Friendship savedFriendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);
            Users requester = createTestUser(TEST_USER_ID, "테스터");

            when(friendshipRepository.save(any(Friendship.class))).thenReturn(savedFriendship);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(requester));

            // when
            FriendRequestResponse result =
                    friendService.sendFriendRequest(TEST_USER_ID, FRIEND_USER_ID, "친구하자!");

            // then
            assertThat(result).isNotNull();
            verify(friendshipRepository).save(any(Friendship.class));
            verify(eventPublisher).publishEvent(any(FriendRequestEvent.class));
        }

        @Test
        @DisplayName("자기 자신에게 친구 요청을 보내면 예외가 발생한다")
        void sendFriendRequest_toSelf_throwsException() {
            // when & then
            assertThatThrownBy(
                            () ->
                                    friendService.sendFriendRequest(
                                            TEST_USER_ID, TEST_USER_ID, "메시지"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("자기 자신에게 친구 요청을 보낼 수 없습니다.");
        }

        @Test
        @DisplayName("이미 친구인 경우 예외가 발생한다")
        void sendFriendRequest_alreadyFriends_throwsException() {
            // given
            Friendship existingFriendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(existingFriendship));

            // when & then
            assertThatThrownBy(
                            () ->
                                    friendService.sendFriendRequest(
                                            TEST_USER_ID, FRIEND_USER_ID, "메시지"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("이미 친구입니다.");
        }

        @Test
        @DisplayName("이미 요청 중인 경우 예외가 발생한다")
        void sendFriendRequest_alreadyPending_throwsException() {
            // given
            Friendship pendingFriendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(pendingFriendship));

            // when & then
            assertThatThrownBy(
                            () ->
                                    friendService.sendFriendRequest(
                                            TEST_USER_ID, FRIEND_USER_ID, "메시지"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("이미 친구 요청이 진행 중입니다.");
        }

        @Test
        @DisplayName("내가 차단한 사용자에게 친구 요청을 보내면 예외가 발생한다")
        void sendFriendRequest_blocked_throwsException() {
            // given: 내(발신자)가 상대를 차단한 행 — 차단자에게는 에러를 그대로 노출
            Friendship blockedFriendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.BLOCKED);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(blockedFriendship));

            // when & then
            assertThatThrownBy(
                            () ->
                                    friendService.sendFriendRequest(
                                            TEST_USER_ID, FRIEND_USER_ID, "메시지"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("차단된 사용자에게 친구 요청을 보낼 수 없습니다.");
        }

        @Test
        @DisplayName("LUT-383: 상대가 나를 차단했으면 요청은 저장되지만 알림 이벤트는 발행되지 않는다 (shadow block)")
        void sendFriendRequest_shadowBlocked_savedWithoutEvent() {
            // given: 상대(FRIEND_USER_ID)가 나(TEST_USER_ID)를 차단한 행만 존재
            Friendship reverseBlocked =
                    createTestFriendship(
                            9L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.BLOCKED);
            Friendship savedFriendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.empty());
            when(friendshipRepository.findByUserIdAndFriendId(FRIEND_USER_ID, TEST_USER_ID))
                    .thenReturn(Optional.of(reverseBlocked));
            when(friendshipRepository.save(any(Friendship.class))).thenReturn(savedFriendship);

            // when
            FriendRequestResponse result =
                    friendService.sendFriendRequest(TEST_USER_ID, FRIEND_USER_ID, "친구하자!");

            // then: 정상 성공 응답으로 위장(요청됨 상태 유지)하되, 상대에게 가는 알림은 없다
            assertThat(result).isNotNull();
            verify(friendshipRepository).save(any(Friendship.class));
            verify(eventPublisher, never()).publishEvent(any(FriendRequestEvent.class));
        }

        @Test
        @DisplayName("거절된 후 다시 친구 요청을 보낼 수 있다")
        void sendFriendRequest_afterRejected_success() {
            // given
            Friendship rejectedFriendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.REJECTED);
            Users requester = createTestUser(TEST_USER_ID, "테스터");

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(rejectedFriendship));
            when(friendshipRepository.save(any(Friendship.class))).thenReturn(rejectedFriendship);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(requester));

            // when
            FriendRequestResponse result =
                    friendService.sendFriendRequest(TEST_USER_ID, FRIEND_USER_ID, "다시 친구하자!");

            // then
            assertThat(result).isNotNull();
            assertThat(rejectedFriendship.getStatus()).isEqualTo(FriendshipStatus.PENDING);
            verify(friendshipRepository).save(rejectedFriendship);
            verify(eventPublisher).publishEvent(any(FriendRequestEvent.class));
        }
    }

    @Nested
    @DisplayName("acceptFriendRequest 테스트")
    class AcceptFriendRequestTest {

        @Test
        @DisplayName("친구 요청을 정상적으로 수락한다")
        void acceptFriendRequest_success() {
            // given
            Long requestId = 1L;
            Friendship friendship =
                    createTestFriendship(
                            requestId, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);
            Users accepter = createTestUser(TEST_USER_ID, "수락자");

            when(friendshipRepository.findById(requestId)).thenReturn(Optional.of(friendship));
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(accepter));

            // when
            FriendResponse result = friendService.acceptFriendRequest(TEST_USER_ID, requestId);

            // then
            assertThat(result).isNotNull();
            assertThat(friendship.getStatus()).isEqualTo(FriendshipStatus.ACCEPTED);
            verify(eventPublisher).publishEvent(any(FriendRequestProcessedEvent.class));
            verify(eventPublisher).publishEvent(any(FriendRequestAcceptedEvent.class));
        }

        @Test
        @DisplayName("존재하지 않는 요청을 수락하면 예외가 발생한다")
        void acceptFriendRequest_notFound_throwsException() {
            // given
            when(friendshipRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> friendService.acceptFriendRequest(TEST_USER_ID, 999L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("친구 요청을 찾을 수 없습니다.");
        }

        @Test
        @DisplayName("본인에게 온 요청이 아니면 예외가 발생한다")
        void acceptFriendRequest_notReceiver_throwsException() {
            // given
            Long requestId = 1L;
            String otherUserId = "other-user-789";
            Friendship friendship =
                    createTestFriendship(
                            requestId, FRIEND_USER_ID, otherUserId, FriendshipStatus.PENDING);

            when(friendshipRepository.findById(requestId)).thenReturn(Optional.of(friendship));

            // when & then
            assertThatThrownBy(() -> friendService.acceptFriendRequest(TEST_USER_ID, requestId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("본인에게 온 요청만 수락할 수 있습니다.");
        }
    }

    @Nested
    @DisplayName("rejectFriendRequest 테스트")
    class RejectFriendRequestTest {

        @Test
        @DisplayName("친구 요청을 정상적으로 거절한다")
        void rejectFriendRequest_success() {
            // given
            Long requestId = 1L;
            Friendship friendship =
                    createTestFriendship(
                            requestId, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findById(requestId)).thenReturn(Optional.of(friendship));

            // when
            friendService.rejectFriendRequest(TEST_USER_ID, requestId);

            // then
            assertThat(friendship.getStatus()).isEqualTo(FriendshipStatus.REJECTED);
            verify(eventPublisher).publishEvent(any(FriendRequestProcessedEvent.class));
        }

        @Test
        @DisplayName("LUT-396: 조용한 거절 — 요청자에게 거절 알림을 발행하지 않는다")
        void rejectFriendRequest_doesNotPublishRejectedEvent() {
            // given
            Long requestId = 1L;
            Friendship friendship =
                    createTestFriendship(
                            requestId, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findById(requestId)).thenReturn(Optional.of(friendship));

            // when
            friendService.rejectFriendRequest(TEST_USER_ID, requestId);

            // then
            verify(eventPublisher, never()).publishEvent(any(FriendRequestRejectedEvent.class));
        }
    }

    @Nested
    @DisplayName("removeFriend 테스트")
    class RemoveFriendTest {

        @Test
        @DisplayName("친구를 정상적으로 삭제한다")
        void removeFriend_success() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);

            when(friendshipRepository.findFriendship(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(friendship));

            // when
            friendService.removeFriend(TEST_USER_ID, FRIEND_USER_ID);

            // then
            verify(friendshipRepository).delete(friendship);
            verify(eventPublisher).publishEvent(any(FriendRemovedEvent.class));
        }

        @Test
        @DisplayName("친구 관계가 아닌 경우 예외가 발생한다")
        void removeFriend_notFriends_throwsException() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findFriendship(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(friendship));

            // when & then
            assertThatThrownBy(() -> friendService.removeFriend(TEST_USER_ID, FRIEND_USER_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("친구 관계가 아닙니다.");
        }
    }

    @Nested
    @DisplayName("blockUser 테스트")
    class BlockUserTest {

        @Test
        @DisplayName("기존 친구 관계가 있는 사용자를 차단하면 FriendRemovedEvent가 발행된다")
        void blockUser_existingAcceptedRelation() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(friendship));

            // when
            friendService.blockUser(TEST_USER_ID, FRIEND_USER_ID);

            // then
            assertThat(friendship.getStatus()).isEqualTo(FriendshipStatus.BLOCKED);
            verify(eventPublisher).publishEvent(any(FriendRemovedEvent.class));
        }

        @Test
        @DisplayName("PENDING 관계인 사용자를 차단하면 FriendRemovedEvent가 발행되지 않는다")
        void blockUser_existingPendingRelation_noEvent() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(friendship));

            // when
            friendService.blockUser(TEST_USER_ID, FRIEND_USER_ID);

            // then
            assertThat(friendship.getStatus()).isEqualTo(FriendshipStatus.BLOCKED);
            verify(eventPublisher, never()).publishEvent(any(FriendRemovedEvent.class));
        }

        @Test
        @DisplayName("관계가 없는 사용자를 차단한다")
        void blockUser_noExistingRelation() {
            // given
            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            friendService.blockUser(TEST_USER_ID, FRIEND_USER_ID);

            // then
            verify(friendshipRepository).save(any(Friendship.class));
        }

        @Test
        @DisplayName("LUT-367: 상대가 만든 ACCEPTED 행이 있으면 삭제해 친구 집계에서 제외한다")
        void blockUser_reverseAcceptedRow_deleted() {
            // given: 친구 관계 행이 상대(요청자) 방향으로 존재
            Friendship reverse =
                    createTestFriendship(
                            2L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.ACCEPTED);
            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.empty());
            when(friendshipRepository.findByUserIdAndFriendId(FRIEND_USER_ID, TEST_USER_ID))
                    .thenReturn(Optional.of(reverse));

            // when
            friendService.blockUser(TEST_USER_ID, FRIEND_USER_ID);

            // then: 내 방향 BLOCKED 생성 + 반대 방향 행 삭제 + 친구 해제 이벤트
            verify(friendshipRepository).save(any(Friendship.class));
            verify(friendshipRepository).delete(reverse);
            verify(eventPublisher).publishEvent(any(FriendRemovedEvent.class));
        }

        @Test
        @DisplayName("LUT-367: 상대도 나를 차단한 행(BLOCKED)은 유지한다")
        void blockUser_reverseBlockedRow_kept() {
            // given
            Friendship reverse =
                    createTestFriendship(
                            2L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.BLOCKED);
            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.empty());
            when(friendshipRepository.findByUserIdAndFriendId(FRIEND_USER_ID, TEST_USER_ID))
                    .thenReturn(Optional.of(reverse));

            // when
            friendService.blockUser(TEST_USER_ID, FRIEND_USER_ID);

            // then
            verify(friendshipRepository, never()).delete(reverse);
        }

        @Test
        @DisplayName("LUT-367: 자기 자신은 차단할 수 없다")
        void blockUser_self_throws() {
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> friendService.blockUser(TEST_USER_ID, TEST_USER_ID))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("unblockUser 테스트")
    class UnblockUserTest {

        @Test
        @DisplayName("차단을 정상적으로 해제한다")
        void unblockUser_success() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.BLOCKED);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(friendship));

            // when
            friendService.unblockUser(TEST_USER_ID, FRIEND_USER_ID);

            // then
            verify(friendshipRepository).delete(friendship);
        }

        @Test
        @DisplayName("차단된 사용자가 아니면 예외가 발생한다")
        void unblockUser_notBlocked_throwsException() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);

            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.of(friendship));

            // when & then
            assertThatThrownBy(() -> friendService.unblockUser(TEST_USER_ID, FRIEND_USER_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("차단된 사용자가 아닙니다.");
        }
    }

    @Nested
    @DisplayName("getFriends 테스트")
    class GetFriendsTest {

        @Test
        @DisplayName("친구 목록을 페이지로 조회한다")
        void getFriends_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Page<Friendship> page = new PageImpl<>(List.of(friendship), pageable, 1);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findFriends(TEST_USER_ID, pageable)).thenReturn(page);
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(
                                            titleDto(FRIEND_USER_ID, "테스트 칭호", TitlePosition.LEFT),
                                            titleDto(
                                                    FRIEND_USER_ID,
                                                    "우측 칭호",
                                                    TitlePosition.RIGHT))));

            // when
            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getFriendTitleLeft()).isEqualTo("테스트 칭호");
            assertThat(result.getContent().get(0).getFriendTitleRight()).isEqualTo("우측 칭호");
        }

        @Test
        @DisplayName("칭호가 없는 친구도 페이지로 정상적으로 조회한다")
        void getFriends_withNullTitle_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Page<Friendship> page = new PageImpl<>(List.of(friendship), pageable, 1);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findFriends(TEST_USER_ID, pageable)).thenReturn(page);
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of()); // 칭호 없음

            // when
            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getFriendTitle()).isNull();
            assertThat(result.getContent().get(0).getFriendTitleLeft()).isNull();
            assertThat(result.getContent().get(0).getFriendTitleRight()).isNull();
        }

        @Test
        @DisplayName("장착 아이템 타입·희귀도를 함께 내려준다 (LUT-424)")
        void getFriends_returnsEquippedItemRarities() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Page<Friendship> page = new PageImpl<>(List.of(friendship), pageable, 1);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findFriends(TEST_USER_ID, pageable)).thenReturn(page);
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(new EquippedItemRarityDto("HEAD", TitleRarity.EPIC))));

            // when
            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable);

            // then
            assertThat(result.getContent().get(0).getEquippedItemRarities()).hasSize(1);
            assertThat(result.getContent().get(0).getEquippedItemRarities().get(0).itemType())
                    .isEqualTo("HEAD");
            assertThat(result.getContent().get(0).getEquippedItemRarities().get(0).rarity())
                    .isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("아이템 희귀도 조회 실패 시에도 친구 목록은 빈 배열로 유지된다 (LUT-424)")
        void getFriends_itemRarityFetchFailure_keepsResponse() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Page<Friendship> page = new PageImpl<>(List.of(friendship), pageable, 1);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findFriends(TEST_USER_ID, pageable)).thenReturn(page);
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(FRIEND_USER_ID)))
                    .thenThrow(new RuntimeException("gamification_db down"));

            // when
            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getEquippedItemRarities()).isEmpty();
        }

        @Test
        @DisplayName("차단 목록에도 장착 아이템 타입·희귀도를 내려준다 (LUT-424)")
        void getBlockedUsers_returnsEquippedItemRarities() {
            // given
            Friendship blocked =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.BLOCKED);
            Users target = createTestUser(FRIEND_USER_ID, "차단유저");

            when(friendshipRepository.findBlockedUsers(TEST_USER_ID)).thenReturn(List.of(blocked));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(target));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(
                                            new EquippedItemRarityDto(
                                                    "EFFECT", TitleRarity.LEGENDARY))));

            // when
            List<FriendResponse> result = friendService.getBlockedUsers(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities()).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities().get(0).itemType())
                    .isEqualTo("EFFECT");
        }

        private UserTitleDto titleDto(String userId, String name, TitlePosition position) {
            return new UserTitleDto(
                    1L,
                    userId,
                    1L,
                    name,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    TitleRarity.COMMON,
                    position,
                    "#FFFFFF",
                    null,
                    true,
                    position,
                    java.time.LocalDateTime.now());
        }
    }

    @Nested
    @DisplayName("cancelFriendRequest 테스트")
    class CancelFriendRequestTest {

        @Test
        @DisplayName("친구 요청을 취소한다")
        void cancelFriendRequest_success() {
            // given
            Long requestId = 1L;
            Friendship friendship =
                    createTestFriendship(
                            requestId, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findById(requestId)).thenReturn(Optional.of(friendship));

            // when
            friendService.cancelFriendRequest(TEST_USER_ID, requestId);

            // then
            verify(friendshipRepository).delete(friendship);
        }

        @Test
        @DisplayName("본인이 보낸 요청이 아니면 예외가 발생한다")
        void cancelFriendRequest_notSender_throwsException() {
            // given
            Long requestId = 1L;
            Friendship friendship =
                    createTestFriendship(
                            requestId, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findById(requestId)).thenReturn(Optional.of(friendship));

            // when & then
            assertThatThrownBy(() -> friendService.cancelFriendRequest(TEST_USER_ID, requestId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("본인이 보낸 요청만 취소할 수 있습니다.");
        }

        @Test
        @DisplayName("대기 중인 요청이 아니면 예외가 발생한다")
        void cancelFriendRequest_notPending_throwsException() {
            // given
            Long requestId = 1L;
            Friendship friendship =
                    createTestFriendship(
                            requestId, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);

            when(friendshipRepository.findById(requestId)).thenReturn(Optional.of(friendship));

            // when & then
            assertThatThrownBy(() -> friendService.cancelFriendRequest(TEST_USER_ID, requestId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("대기 중인 요청만 취소할 수 있습니다.");
        }
    }

    @Nested
    @DisplayName("기타 조회 메서드 테스트")
    class OtherMethodsTest {

        @Test
        @DisplayName("친구 수를 조회한다")
        void getFriendCount_success() {
            // given
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(5);

            // when
            int result = friendService.getFriendCount(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(5);
        }

        @Test
        @DisplayName("친구 여부를 확인한다")
        void areFriends_true() {
            // given
            when(friendshipRepository.areFriends(TEST_USER_ID, FRIEND_USER_ID)).thenReturn(true);

            // when
            boolean result = friendService.areFriends(TEST_USER_ID, FRIEND_USER_ID);

            // then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("차단 여부를 확인한다")
        void isBlocked_true() {
            // given
            when(friendshipRepository.isBlocked(TEST_USER_ID, FRIEND_USER_ID)).thenReturn(true);

            // when
            boolean result = friendService.isBlocked(TEST_USER_ID, FRIEND_USER_ID);

            // then
            assertThat(result).isTrue();
        }
    }

    @Nested
    @DisplayName("getAllFriends 테스트")
    class GetAllFriendsTest {

        @Test
        @DisplayName("전체 친구 목록을 조회한다")
        void getAllFriends_success() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of(friendship));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(
                                            titleDto(FRIEND_USER_ID, "테스트 칭호", TitlePosition.LEFT),
                                            titleDto(
                                                    FRIEND_USER_ID,
                                                    "우측 칭호",
                                                    TitlePosition.RIGHT))));

            // when
            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getFriendTitleLeft()).isEqualTo("테스트 칭호");
            assertThat(result.get(0).getFriendTitleRight()).isEqualTo("우측 칭호");
        }

        @Test
        @DisplayName("칭호가 없는 친구도 정상적으로 조회한다")
        void getAllFriends_withNullTitle_success() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of(friendship));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of()); // 칭호 없음

            // when
            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getFriendTitle()).isNull();
            assertThat(result.get(0).getFriendTitleRight()).isNull();
        }

        @Test
        @DisplayName("좌측만 있는 친구는 우측이 null로 반환된다 (QA-93 회귀 방지)")
        void getAllFriends_onlyLeftTitle_rightIsNull() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of(friendship));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(titleDto(FRIEND_USER_ID, "좌측만", TitlePosition.LEFT))));

            // when
            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getFriendTitleLeft()).isEqualTo("좌측만");
            assertThat(result.get(0).getFriendTitleRight()).isNull();
        }

        @Test
        @DisplayName("우측만 있는 친구는 좌측이 null로 반환된다 (QA-93 회귀 방지)")
        void getAllFriends_onlyRightTitle_leftIsNull() {
            // given
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of(friendship));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(titleDto(FRIEND_USER_ID, "우측만", TitlePosition.RIGHT))));

            // when
            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getFriendTitleLeft()).isNull();
            assertThat(result.get(0).getFriendTitleRight()).isEqualTo("우측만");
        }

        @Test
        @DisplayName("칭호가 있는 친구와 없는 친구가 섞여있어도 정상적으로 조회한다")
        void getAllFriends_withMixedTitles_success() {
            // given
            String friendWithTitleId = "friend-with-title";
            String friendWithoutTitleId = "friend-without-title";

            Friendship friendship1 =
                    createTestFriendship(
                            1L, TEST_USER_ID, friendWithTitleId, FriendshipStatus.ACCEPTED);
            Friendship friendship2 =
                    createTestFriendship(
                            2L, TEST_USER_ID, friendWithoutTitleId, FriendshipStatus.ACCEPTED);

            Users friendWithTitle = createTestUser(friendWithTitleId, "칭호있는친구");
            Users friendWithoutTitle = createTestUser(friendWithoutTitleId, "칭호없는친구");

            when(friendshipRepository.findAllFriends(TEST_USER_ID))
                    .thenReturn(List.of(friendship1, friendship2));
            when(userRepository.findAllById(List.of(friendWithTitleId, friendWithoutTitleId)))
                    .thenReturn(List.of(friendWithTitle, friendWithoutTitle));
            when(gamificationQueryFacadeService.getUserLevelMap(
                            List.of(friendWithTitleId, friendWithoutTitleId)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(
                            List.of(friendWithTitleId, friendWithoutTitleId)))
                    .thenReturn(
                            Map.of(
                                    friendWithTitleId,
                                    List.of(
                                            titleDto(
                                                    friendWithTitleId,
                                                    "테스트 칭호",
                                                    TitlePosition.LEFT),
                                            titleDto(
                                                    friendWithTitleId,
                                                    "우측 칭호",
                                                    TitlePosition.RIGHT))));

            // when
            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            // then
            assertThat(result).hasSize(2);
        }

        private UserTitleDto titleDto(String userId, String name, TitlePosition position) {
            return new UserTitleDto(
                    1L,
                    userId,
                    1L,
                    name,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    TitleRarity.COMMON,
                    position,
                    "#FFFFFF",
                    null,
                    true,
                    position,
                    java.time.LocalDateTime.now());
        }
    }

    @Nested
    @DisplayName("getPendingRequestsReceived 테스트")
    class GetPendingRequestsReceivedTest {

        @Test
        @DisplayName("받은 친구 요청 목록을 조회한다")
        void getPendingRequestsReceived_success() {
            // given
            Friendship pendingRequest =
                    createTestFriendship(
                            1L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);
            Users requester = createTestUser(FRIEND_USER_ID, "요청자");

            when(friendshipRepository.findPendingRequestsReceived(TEST_USER_ID))
                    .thenReturn(List.of(pendingRequest));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID)))
                    .thenReturn(List.of(requester));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());

            // when
            List<FriendRequestResponse> result =
                    friendService.getPendingRequestsReceived(TEST_USER_ID, null);

            // then
            assertThat(result).hasSize(1);
        }

        @Test
        @DisplayName("LUT-938: 메시지가 있는 요청만 묶어 번역하고 결과를 싣는다")
        void getPendingRequestsReceived_translatesMessages() {
            Friendship withMessage =
                    Friendship.builder()
                            .userId(FRIEND_USER_ID)
                            .friendId(TEST_USER_ID)
                            .status(FriendshipStatus.PENDING)
                            .message("같이 해요")
                            .build();
            setId(withMessage, 1L);
            Friendship noMessage =
                    createTestFriendship(2L, "other-user", TEST_USER_ID, FriendshipStatus.PENDING);
            when(friendshipRepository.findPendingRequestsReceived(TEST_USER_ID))
                    .thenReturn(List.of(withMessage, noMessage));
            when(userRepository.findAllById(any())).thenReturn(List.of());
            when(gamificationQueryFacadeService.getUserLevelMap(any())).thenReturn(Map.of());
            TranslationInfo translated = TranslationInfo.translated("Let's do it", "ko", "en");
            when(userMessageTranslator.translate(
                            ContentType.FRIEND_REQUEST, Map.of(1L, "같이 해요"), "en"))
                    .thenReturn(Map.of(1L, translated));

            List<FriendRequestResponse> result =
                    friendService.getPendingRequestsReceived(TEST_USER_ID, "en");

            assertThat(result.get(0).getTranslation()).isEqualTo(translated);
            assertThat(result.get(1).getTranslation()).isNull();
        }
    }

    @Nested
    @DisplayName("getPendingRequestsSent 테스트")
    class GetPendingRequestsSentTest {

        @Test
        @DisplayName("보낸 친구 요청 목록을 조회한다")
        void getPendingRequestsSent_success() {
            // given
            Friendship sentRequest =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findPendingRequestsSent(TEST_USER_ID))
                    .thenReturn(List.of(sentRequest));

            // when
            List<FriendRequestResponse> result = friendService.getPendingRequestsSent(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getBlockedUsers 테스트")
    class GetBlockedUsersTest {

        @Test
        @DisplayName("차단한 사용자 목록을 조회한다")
        void getBlockedUsers_success() {
            // given
            Friendship blockedUser =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.BLOCKED);

            when(friendshipRepository.findBlockedUsers(TEST_USER_ID))
                    .thenReturn(List.of(blockedUser));

            // when
            List<FriendResponse> result = friendService.getBlockedUsers(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
        }
    }

    @Nested
    @DisplayName("LUT-1037 구독자 여부(friend_is_subscriber) 테스트")
    class SubscriberFlagTest {

        private static final String SECOND_FRIEND_ID = "friend-user-789";

        /** 나 → FRIEND_USER_ID, SECOND_FRIEND_ID → 나 (방향이 섞인 친구 두 명) */
        private List<Friendship> twoFriendships() {
            return List.of(
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED),
                    createTestFriendship(
                            2L, SECOND_FRIEND_ID, TEST_USER_ID, FriendshipStatus.ACCEPTED));
        }

        @Test
        @DisplayName("친구 목록(페이지): 구독자는 true, 아니면 false — 구독 조회는 친구 전체로 한 번")
        void getFriends_setsFriendIsSubscriber_withSingleBatchLookup() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            List<String> friendIds = List.of(FRIEND_USER_ID, SECOND_FRIEND_ID);
            when(friendshipRepository.findFriends(TEST_USER_ID, pageable))
                    .thenReturn(new PageImpl<>(twoFriendships(), pageable, 2));
            when(gamificationQueryFacadeService.getSubscribedUserIds(friendIds))
                    .thenReturn(Set.of(SECOND_FRIEND_ID));

            // when
            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable);

            // then
            assertThat(result.getContent())
                    .extracting(FriendResponse::getFriendId)
                    .containsExactly(FRIEND_USER_ID, SECOND_FRIEND_ID);
            assertThat(result.getContent())
                    .extracting(FriendResponse::getFriendIsSubscriber)
                    .containsExactly(false, true);
            // 친구마다 부르지 않는다
            verify(gamificationQueryFacadeService, times(1)).getSubscribedUserIds(friendIds);
            verify(gamificationQueryFacadeService, never()).isSubscriptionEntitled(any());
        }

        @Test
        @DisplayName("전체 친구 목록: 구독자는 true, 아니면 false — 구독 조회는 한 번")
        void getAllFriends_setsFriendIsSubscriber_withSingleBatchLookup() {
            // given
            List<String> friendIds = List.of(FRIEND_USER_ID, SECOND_FRIEND_ID);
            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(twoFriendships());
            when(gamificationQueryFacadeService.getSubscribedUserIds(friendIds))
                    .thenReturn(Set.of(FRIEND_USER_ID));

            // when
            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            // then
            assertThat(result)
                    .extracting(FriendResponse::getFriendIsSubscriber)
                    .containsExactly(true, false);
            verify(gamificationQueryFacadeService, times(1)).getSubscribedUserIds(friendIds);
        }

        @Test
        @DisplayName("차단 목록: 차단한 상대가 구독자면 true, 아니면 false — 구독 조회는 한 번")
        void getBlockedUsers_setsFriendIsSubscriber_withSingleBatchLookup() {
            // given
            List<String> targetIds = List.of(FRIEND_USER_ID, SECOND_FRIEND_ID);
            when(friendshipRepository.findBlockedUsers(TEST_USER_ID))
                    .thenReturn(
                            List.of(
                                    createTestFriendship(
                                            1L,
                                            TEST_USER_ID,
                                            FRIEND_USER_ID,
                                            FriendshipStatus.BLOCKED),
                                    createTestFriendship(
                                            2L,
                                            TEST_USER_ID,
                                            SECOND_FRIEND_ID,
                                            FriendshipStatus.BLOCKED)));
            when(gamificationQueryFacadeService.getSubscribedUserIds(targetIds))
                    .thenReturn(Set.of(FRIEND_USER_ID));

            // when
            List<FriendResponse> result = friendService.getBlockedUsers(TEST_USER_ID);

            // then
            assertThat(result)
                    .extracting(FriendResponse::getFriendIsSubscriber)
                    .containsExactly(true, false);
            verify(gamificationQueryFacadeService, times(1)).getSubscribedUserIds(targetIds);
        }

        @Test
        @DisplayName("구독 조회가 실패해도 친구·차단 목록은 정상 반환되고 false 다")
        void subscriberLookupFails_keepsFalse() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            when(friendshipRepository.findFriends(TEST_USER_ID, pageable))
                    .thenReturn(new PageImpl<>(twoFriendships(), pageable, 2));
            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(twoFriendships());
            when(friendshipRepository.findBlockedUsers(TEST_USER_ID))
                    .thenReturn(
                            List.of(
                                    createTestFriendship(
                                            3L,
                                            TEST_USER_ID,
                                            FRIEND_USER_ID,
                                            FriendshipStatus.BLOCKED)));
            when(gamificationQueryFacadeService.getSubscribedUserIds(any()))
                    .thenThrow(new RuntimeException("gamification_db down"));

            // when
            Page<FriendResponse> page = friendService.getFriends(TEST_USER_ID, pageable);
            List<FriendResponse> all = friendService.getAllFriends(TEST_USER_ID);
            List<FriendResponse> blocked = friendService.getBlockedUsers(TEST_USER_ID);

            // then
            assertThat(page.getContent()).hasSize(2);
            assertThat(page.getContent()).allMatch(f -> !f.getFriendIsSubscriber());
            assertThat(all).hasSize(2).allMatch(f -> !f.getFriendIsSubscriber());
            assertThat(blocked).hasSize(1).allMatch(f -> !f.getFriendIsSubscriber());
        }

        @Test
        @DisplayName("친구·차단한 상대가 없으면 구독 조회를 하지 않는다")
        void emptyLists_skipSubscriberLookup() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            when(friendshipRepository.findFriends(TEST_USER_ID, pageable))
                    .thenReturn(new PageImpl<>(List.of(), pageable, 0));
            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of());
            when(friendshipRepository.findBlockedUsers(TEST_USER_ID)).thenReturn(List.of());

            // when
            friendService.getFriends(TEST_USER_ID, pageable);
            friendService.getAllFriends(TEST_USER_ID);
            friendService.getBlockedUsers(TEST_USER_ID);

            // then
            verify(gamificationQueryFacadeService, never()).getSubscribedUserIds(any());
        }

        @Test
        @DisplayName("친구 요청 수락 응답처럼 구독 여부를 채우지 않는 경로는 false 다 (null 이 아니다)")
        void simpleFrom_friendIsSubscriberFalse() {
            FriendResponse response =
                    FriendResponse.simpleFrom(
                            createTestFriendship(
                                    1L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.ACCEPTED),
                            TEST_USER_ID);

            assertThat(response.getFriendIsSubscriber()).isFalse();
        }
    }

    @Nested
    @DisplayName("LUT-255 다국어")
    class LocaleTest {

        private UserTitleDto titleDtoWithEn(
                String userId, String name, String nameEn, TitlePosition position) {
            return new UserTitleDto(
                    1L,
                    userId,
                    1L,
                    name,
                    nameEn,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    TitleRarity.COMMON,
                    position,
                    "#FFFFFF",
                    null,
                    true,
                    position,
                    java.time.LocalDateTime.now());
        }

        @Test
        @DisplayName("locale=en이면 친구 목록의 좌/우 칭호명이 영어로 반환된다")
        void getFriends_localeEn_returnsEnglishTitles() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Page<Friendship> page = new PageImpl<>(List.of(friendship), pageable, 1);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findFriends(TEST_USER_ID, pageable)).thenReturn(page);
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(
                                            titleDtoWithEn(
                                                    FRIEND_USER_ID,
                                                    "용감한",
                                                    "Brave",
                                                    TitlePosition.LEFT),
                                            titleDtoWithEn(
                                                    FRIEND_USER_ID,
                                                    "전사",
                                                    "Warrior",
                                                    TitlePosition.RIGHT))));

            // when
            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable, "en");

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getFriendTitleLeft()).isEqualTo("Brave");
            assertThat(result.getContent().get(0).getFriendTitleRight()).isEqualTo("Warrior");
        }

        @Test
        @DisplayName("locale=null이면 친구 목록의 좌/우 칭호명이 한국어로 반환된다")
        void getFriends_localeNull_returnsKoreanTitles() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Page<Friendship> page = new PageImpl<>(List.of(friendship), pageable, 1);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findFriends(TEST_USER_ID, pageable)).thenReturn(page);
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(
                                            titleDtoWithEn(
                                                    FRIEND_USER_ID,
                                                    "용감한",
                                                    "Brave",
                                                    TitlePosition.LEFT),
                                            titleDtoWithEn(
                                                    FRIEND_USER_ID,
                                                    "전사",
                                                    "Warrior",
                                                    TitlePosition.RIGHT))));

            // when
            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getFriendTitleLeft()).isEqualTo("용감한");
            assertThat(result.getContent().get(0).getFriendTitleRight()).isEqualTo("전사");
        }
    }

    @Nested
    @DisplayName("sendFriendRequest 역방향 행 경계 테스트")
    class SendFriendRequestReverseRowTest {

        @Test
        @DisplayName("상대가 만든 ACCEPTED 행이 있으면 이미 친구 예외가 발생한다")
        void theirsAccepted_throws() {
            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.empty());
            when(friendshipRepository.findByUserIdAndFriendId(FRIEND_USER_ID, TEST_USER_ID))
                    .thenReturn(
                            Optional.of(
                                    createTestFriendship(
                                            1L,
                                            FRIEND_USER_ID,
                                            TEST_USER_ID,
                                            FriendshipStatus.ACCEPTED)));

            assertThatThrownBy(
                            () ->
                                    friendService.sendFriendRequest(
                                            TEST_USER_ID, FRIEND_USER_ID, null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 친구");
        }

        @Test
        @DisplayName("상대가 보낸 PENDING 요청이 있으면 진행 중 예외가 발생한다")
        void theirsPending_throws() {
            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.empty());
            when(friendshipRepository.findByUserIdAndFriendId(FRIEND_USER_ID, TEST_USER_ID))
                    .thenReturn(
                            Optional.of(
                                    createTestFriendship(
                                            1L,
                                            FRIEND_USER_ID,
                                            TEST_USER_ID,
                                            FriendshipStatus.PENDING)));

            assertThatThrownBy(
                            () ->
                                    friendService.sendFriendRequest(
                                            TEST_USER_ID, FRIEND_USER_ID, null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("진행 중");
        }

        @Test
        @DisplayName("요청자 정보를 찾지 못하면 기본 닉네임으로 이벤트를 발행한다")
        void requesterNotFound_defaultNickname() {
            Friendship saved =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.PENDING);
            when(friendshipRepository.save(any(Friendship.class))).thenReturn(saved);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());

            friendService.sendFriendRequest(TEST_USER_ID, FRIEND_USER_ID, null);

            org.mockito.ArgumentCaptor<Object> captor =
                    org.mockito.ArgumentCaptor.forClass(Object.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue()).isInstanceOf(FriendRequestEvent.class);
            assertThat(((FriendRequestEvent) captor.getValue()).requesterNickname())
                    .isEqualTo("사용자");
        }
    }

    @Nested
    @DisplayName("accept/reject 경계 테스트")
    class AcceptRejectEdgeTest {

        @Test
        @DisplayName("수락자 정보를 찾지 못하면 기본 닉네임으로 수락 이벤트를 발행한다")
        void accepterNotFound_defaultNickname() {
            Friendship request =
                    createTestFriendship(
                            1L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);
            when(friendshipRepository.findById(1L)).thenReturn(Optional.of(request));
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());

            friendService.acceptFriendRequest(TEST_USER_ID, 1L);

            org.mockito.ArgumentCaptor<Object> captor =
                    org.mockito.ArgumentCaptor.forClass(Object.class);
            verify(eventPublisher, org.mockito.Mockito.times(2)).publishEvent(captor.capture());
            FriendRequestAcceptedEvent accepted =
                    captor.getAllValues().stream()
                            .filter(FriendRequestAcceptedEvent.class::isInstance)
                            .map(FriendRequestAcceptedEvent.class::cast)
                            .findFirst()
                            .orElseThrow();
            assertThat(accepted.accepterNickname()).isEqualTo("사용자");
        }

        @Test
        @DisplayName("본인에게 온 요청이 아니면 거절할 수 없다")
        void rejectNotMine_throws() {
            Friendship request =
                    createTestFriendship(
                            1L, FRIEND_USER_ID, "someone-else", FriendshipStatus.PENDING);
            when(friendshipRepository.findById(1L)).thenReturn(Optional.of(request));

            assertThatThrownBy(() -> friendService.rejectFriendRequest(TEST_USER_ID, 1L))
                    .isInstanceOf(IllegalStateException.class);
            verify(eventPublisher, never()).publishEvent(any(FriendRequestProcessedEvent.class));
        }
    }

    @Nested
    @DisplayName("blockUser 역방향 행 정리 경계 테스트")
    class BlockUserReverseRowTest {

        @Test
        @DisplayName("LUT-367: 상대가 보낸 PENDING 행은 이벤트 없이 삭제한다")
        void reversePending_deletedWithoutEvent() {
            Friendship reversePending =
                    createTestFriendship(
                            2L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);
            when(friendshipRepository.findByUserIdAndFriendId(TEST_USER_ID, FRIEND_USER_ID))
                    .thenReturn(Optional.empty());
            when(friendshipRepository.findByUserIdAndFriendId(FRIEND_USER_ID, TEST_USER_ID))
                    .thenReturn(Optional.of(reversePending));

            friendService.blockUser(TEST_USER_ID, FRIEND_USER_ID);

            verify(friendshipRepository).delete(reversePending);
            verify(eventPublisher, never()).publishEvent(any(FriendRemovedEvent.class));
        }
    }

    @Nested
    @DisplayName("친구 목록 방향/유저 누락 경계 테스트")
    class FriendListDirectionEdgeTest {

        private UserTitleDto titleDto(String userId, TitleRarity rarity, TitlePosition position) {
            return new UserTitleDto(
                    1L,
                    userId,
                    1L,
                    "칭호",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    rarity,
                    position,
                    "#FFFFFF",
                    null,
                    true,
                    position,
                    java.time.LocalDateTime.now());
        }

        @Test
        @DisplayName("상대가 요청자인 친구 행은 userId 쪽을 친구로 판정하고, 유저 정보가 없으면 null 로 내린다")
        void getFriends_reverseDirection_andMissingUser() {
            Pageable pageable = PageRequest.of(0, 10);
            // 상대(FRIEND)가 요청자, 내가 수신자인 ACCEPTED 행
            Friendship friendship =
                    createTestFriendship(
                            1L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.ACCEPTED);
            Page<Friendship> page = new PageImpl<>(List.of(friendship), pageable, 1);

            when(friendshipRepository.findFriends(TEST_USER_ID, pageable)).thenReturn(page);
            when(userRepository.findAllById(List.of(FRIEND_USER_ID)))
                    .thenReturn(List.of()); // 탈퇴 등으로 누락
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());

            Page<FriendResponse> result = friendService.getFriends(TEST_USER_ID, pageable);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getFriendId()).isEqualTo(FRIEND_USER_ID);
            assertThat(result.getContent().get(0).getFriendNickname()).isNull();
            assertThat(result.getContent().get(0).getFriendProfileImageUrl()).isNull();
        }

        @Test
        @DisplayName("전체 친구 목록도 역방향 행과 유저 누락을 동일하게 처리한다")
        void getAllFriends_reverseDirection_andMissingUser() {
            Friendship friendship =
                    createTestFriendship(
                            1L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.ACCEPTED);

            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of(friendship));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of());
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());

            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getFriendId()).isEqualTo(FRIEND_USER_ID);
            assertThat(result.get(0).getFriendNickname()).isNull();
        }

        @Test
        @DisplayName("친구가 없으면 칭호/아이템 배치 조회를 호출하지 않는다")
        void noFriends_skipsBatchLookups() {
            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of());
            when(userRepository.findAllById(List.of())).thenReturn(List.of());
            when(gamificationQueryFacadeService.getUserLevelMap(List.of())).thenReturn(Map.of());

            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            assertThat(result).isEmpty();
            verify(gamificationQueryFacadeService, never()).getEquippedTitlesByUserIds(any());
            verify(gamificationQueryFacadeService, never()).getEquippedItemRaritiesByUserIds(any());
        }

        @Test
        @DisplayName("칭호 등급이 없거나 장착 위치가 없는 칭호는 등급/이름을 null 로 처리한다")
        void titlePair_nullRarity_andNullPosition() {
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");

            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of(friendship));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    FRIEND_USER_ID,
                                    List.of(
                                            titleDto(FRIEND_USER_ID, null, TitlePosition.LEFT),
                                            titleDto(FRIEND_USER_ID, null, TitlePosition.RIGHT),
                                            titleDto(FRIEND_USER_ID, TitleRarity.RARE, null))));

            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            assertThat(result.get(0).getFriendTitleLeft()).isEqualTo("칭호");
            assertThat(result.get(0).getFriendTitleLeftRarity()).isNull();
            assertThat(result.get(0).getFriendTitleRight()).isEqualTo("칭호");
            assertThat(result.get(0).getFriendTitleRightRarity()).isNull();
        }

        @Test
        @DisplayName("칭호 목록이 null 인 유저는 빈 칭호 페어로 처리한다")
        void titlePair_nullList_treatedAsEmpty() {
            Friendship friendship =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Users friend = createTestUser(FRIEND_USER_ID, "친구");
            java.util.Map<String, List<UserTitleDto>> titlesWithNull = new java.util.HashMap<>();
            titlesWithNull.put(FRIEND_USER_ID, null);

            when(friendshipRepository.findAllFriends(TEST_USER_ID)).thenReturn(List.of(friendship));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of(friend));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(FRIEND_USER_ID)))
                    .thenReturn(titlesWithNull);

            List<FriendResponse> result = friendService.getAllFriends(TEST_USER_ID);

            assertThat(result.get(0).getFriendTitleLeft()).isNull();
            assertThat(result.get(0).getFriendTitleRight()).isNull();
        }
    }

    @Nested
    @DisplayName("getPendingRequestsReceived 경계 테스트")
    class GetPendingRequestsReceivedEdgeTest {

        @Test
        @DisplayName("요청자 정보가 없으면 닉네임/사진을 null 로 내린다")
        void requesterMissing_nullFields() {
            Friendship pendingRequest =
                    createTestFriendship(
                            1L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);

            when(friendshipRepository.findPendingRequestsReceived(TEST_USER_ID))
                    .thenReturn(List.of(pendingRequest));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID))).thenReturn(List.of());
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(FRIEND_USER_ID)))
                    .thenReturn(Map.of());

            List<FriendRequestResponse> result =
                    friendService.getPendingRequestsReceived(TEST_USER_ID, null);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getRequesterNickname()).isNull();
            assertThat(result.get(0).getRequesterProfileImageUrl()).isNull();
        }
    }

    @Nested
    @DisplayName("LUT-905: 친구·요청자·차단 상대 국기")
    class CountryCodeTest {

        private Users userWithCountry(String userId, String countryCode, boolean show) {
            Users user = createTestUser(userId, "닉-" + userId);
            user.updateCountry(countryCode, show);
            return user;
        }

        @Test
        @DisplayName("친구 목록·전체 친구·차단 목록은 국기를 켠 유저만 국가를 싣는다")
        void friendLists_publicCountryOnly() {
            Pageable pageable = PageRequest.of(0, 10);
            Friendship shown =
                    createTestFriendship(
                            1L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.ACCEPTED);
            Friendship hidden =
                    createTestFriendship(
                            2L, "hidden-user", TEST_USER_ID, FriendshipStatus.ACCEPTED);
            Friendship blocked =
                    createTestFriendship(
                            3L, TEST_USER_ID, FRIEND_USER_ID, FriendshipStatus.BLOCKED);
            List<Users> users =
                    List.of(
                            userWithCountry(FRIEND_USER_ID, "KR", true),
                            userWithCountry("hidden-user", "JP", false));
            when(friendshipRepository.findFriends(TEST_USER_ID, pageable))
                    .thenReturn(new PageImpl<>(List.of(shown, hidden), pageable, 2));
            when(friendshipRepository.findAllFriends(TEST_USER_ID))
                    .thenReturn(List.of(shown, hidden));
            when(friendshipRepository.findBlockedUsers(TEST_USER_ID)).thenReturn(List.of(blocked));
            when(userRepository.findAllById(org.mockito.ArgumentMatchers.anyList()))
                    .thenReturn(users);

            assertThat(friendService.getFriends(TEST_USER_ID, pageable).getContent())
                    .extracting(FriendResponse::getFriendCountryCode)
                    .containsExactly("KR", null);
            assertThat(friendService.getAllFriends(TEST_USER_ID))
                    .extracting(FriendResponse::getFriendCountryCode)
                    .containsExactly("KR", null);
            assertThat(friendService.getBlockedUsers(TEST_USER_ID))
                    .extracting(FriendResponse::getFriendCountryCode)
                    .containsExactly("KR");
        }

        @Test
        @DisplayName("받은 친구 요청은 요청자의 공개 국가, 없는 유저는 null")
        void receivedRequests_requesterCountry() {
            Friendship fromShown =
                    createTestFriendship(
                            1L, FRIEND_USER_ID, TEST_USER_ID, FriendshipStatus.PENDING);
            Friendship fromGone =
                    createTestFriendship(2L, "gone-user", TEST_USER_ID, FriendshipStatus.PENDING);
            when(friendshipRepository.findPendingRequestsReceived(TEST_USER_ID))
                    .thenReturn(List.of(fromShown, fromGone));
            when(userRepository.findAllById(List.of(FRIEND_USER_ID, "gone-user")))
                    .thenReturn(List.of(userWithCountry(FRIEND_USER_ID, "SA", true)));
            when(gamificationQueryFacadeService.getUserLevelMap(
                            List.of(FRIEND_USER_ID, "gone-user")))
                    .thenReturn(Map.of());

            assertThat(friendService.getPendingRequestsReceived(TEST_USER_ID, null))
                    .extracting(FriendRequestResponse::getRequesterCountryCode)
                    .containsExactly("SA", null);
        }
    }
}
