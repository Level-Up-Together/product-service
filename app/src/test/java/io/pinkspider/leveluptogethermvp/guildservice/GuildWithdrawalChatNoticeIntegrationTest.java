package io.pinkspider.leveluptogethermvp.guildservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildChatMessage;
import io.pinkspider.leveluptogethermvp.chatservice.domain.enums.ChatMessageType;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildChatMessageRepository;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMemberService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 회원 탈퇴로 길드에서 빠질 때 단체채팅에 '길드를 떠났습니다' 메시지가 쌓이지 않는지 실제 DB(H2)와 실제 빈으로 확인한다.
 *
 * <p>메시지는 길드 트랜잭션이 커밋된 뒤 채팅 쪽 리스너가 chat_db 에 쓴다(길드 서비스는 이벤트만 낸다). 그래서 단위 테스트는 "이벤트를 내지 않는다"까지만 보고,
 * 여기서 채팅 표에 행이 생기지 않는 것을 본다. 직접 나가기·추방은 같은 경로로 메시지가 남는 것을 함께 확인한다 — 이 두 테스트가 통과해야 "메시지가 없다"는 단언이
 * 의미가 있다(리스너가 돌지 않아서 없는 것이 아니다).
 *
 * <p>예전에는 탈퇴 처리가 닉네임을 익명화한 뒤에 정리가 돌아 "탈퇴한 사용자님이 길드를 떠났습니다" 가 쌓였다(LUT-972).
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("회원 탈퇴 시 길드 단체채팅 알림 통합 테스트")
class GuildWithdrawalChatNoticeIntegrationTest {

    private static final String PREFIX = "lut972-";
    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime());

    @Autowired private GuildMemberService guildMemberService;
    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildMemberRepository guildMemberRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private GuildChatMessageRepository chatMessageRepository;

    private final LocalDateTime base = LocalDateTime.now();

    @Test
    @DisplayName("일반 길드원이 회원 탈퇴로 빠지면 단체채팅에 메시지를 남기지 않는다")
    void memberWithdrawal_leavesNoChatMessage() {
        String master = user("master");
        String leaving = user("leaving");
        Guild guild = guild("member-withdraw", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusMonths(6));
        member(guild, leaving, GuildMemberRole.MEMBER, base.minusMonths(1));
        anonymize(leaving);

        guildMemberService.cleanupMembershipsForWithdrawnUser(leaving);

        assertThat(statusOf(guild, leaving)).isEqualTo(GuildMemberStatus.LEFT);
        assertThat(systemMessageContents(guild)).isEmpty();
    }

    @Test
    @DisplayName("마스터가 회원 탈퇴해 다른 길드원에게 승계돼도 단체채팅에 메시지를 남기지 않는다")
    void masterWithdrawal_leavesNoChatMessage() {
        String master = user("leaving-master");
        String successor = user("successor");
        Guild guild = guild("master-withdraw", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusMonths(6));
        member(guild, successor, GuildMemberRole.MEMBER, base.minusMonths(1));
        anonymize(master);

        guildMemberService.cleanupMembershipsForWithdrawnUser(master);

        assertThat(statusOf(guild, master)).isEqualTo(GuildMemberStatus.LEFT);
        assertThat(guildRepository.findById(guild.getId()).orElseThrow().getMasterId())
                .isEqualTo(successor);
        assertThat(systemMessageContents(guild)).isEmpty();
    }

    @Test
    @DisplayName("직접 길드를 나가면 단체채팅에 '길드를 떠났습니다' 메시지가 남는다")
    void leaveGuild_keepsChatMessage() {
        String master = user("master");
        String leaving = user("leaver");
        Guild guild = guild("leave", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusMonths(6));
        member(guild, leaving, GuildMemberRole.MEMBER, base.minusMonths(1));

        guildMemberService.leaveGuild(guild.getId(), leaving);

        assertThat(systemMessages(guild))
                .singleElement()
                .satisfies(
                        message -> {
                            assertThat(message.getMessageType())
                                    .isEqualTo(ChatMessageType.SYSTEM_LEAVE);
                            assertThat(message.getContent())
                                    .isEqualTo(nicknameOf(leaving) + "님이 길드를 떠났습니다.");
                        });
    }

    @Test
    @DisplayName("추방하면 단체채팅에 추방 메시지가 남는다")
    void kickMember_keepsChatMessage() {
        String master = user("master");
        String kicked = user("kicked");
        Guild guild = guild("kick", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusMonths(6));
        member(guild, kicked, GuildMemberRole.MEMBER, base.minusMonths(1));

        guildMemberService.kickMember(guild.getId(), master, kicked);

        assertThat(systemMessages(guild))
                .singleElement()
                .satisfies(
                        message -> {
                            assertThat(message.getMessageType())
                                    .isEqualTo(ChatMessageType.SYSTEM_KICK);
                            assertThat(message.getContent())
                                    .isEqualTo(nicknameOf(kicked) + "님이 추방되었습니다.");
                        });
    }

    // ==================== 준비·조회 도우미 ====================

    private String user(String name) {
        long seq = SEQ.incrementAndGet();
        return userRepository
                .saveAndFlush(
                        Users.builder()
                                .nickname(PREFIX + name + "-" + seq)
                                .email(PREFIX + name + "-" + seq + "@test.com")
                                .provider("google")
                                .build())
                .getId();
    }

    /** 탈퇴 처리가 끝난 계정으로 만든다 — 길드 정리는 탈퇴 트랜잭션이 커밋된 뒤에 돌아 이때 닉네임은 이미 "탈퇴한 사용자"다 */
    private void anonymize(String userId) {
        Users user = userRepository.findById(userId).orElseThrow();
        user.withdraw();
        userRepository.saveAndFlush(user);
    }

    private String nicknameOf(String userId) {
        return userRepository.findById(userId).orElseThrow().getNickname();
    }

    private Guild guild(String name, String masterId) {
        return guildRepository.saveAndFlush(
                Guild.builder()
                        .name(PREFIX + name + "-" + SEQ.incrementAndGet())
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId(masterId)
                        .categoryId(1L)
                        .build());
    }

    private void member(Guild guild, String userId, GuildMemberRole role, LocalDateTime joinedAt) {
        guildMemberRepository.saveAndFlush(
                GuildMember.builder()
                        .guild(guild)
                        .userId(userId)
                        .role(role)
                        .status(GuildMemberStatus.ACTIVE)
                        .joinedAt(joinedAt)
                        .build());
    }

    private GuildMemberStatus statusOf(Guild guild, String userId) {
        return guildMemberRepository
                .findByGuildIdAndUserId(guild.getId(), userId)
                .orElseThrow()
                .getStatus();
    }

    /** 실패하면 어떤 문장이 쌓였는지 보이게 내용으로 비교한다 */
    private List<String> systemMessageContents(Guild guild) {
        return systemMessages(guild).stream().map(GuildChatMessage::getContent).toList();
    }

    /** 그 길드 단체채팅에 쌓인 시스템 메시지 (이 테스트의 길드에는 사람이 쓴 메시지가 없다) */
    private List<GuildChatMessage> systemMessages(Guild guild) {
        return chatMessageRepository
                .findByGuildIdOrderByCreatedAtDesc(
                        guild.getId(), List.of("__none__"), PageRequest.of(0, 50))
                .getContent()
                .stream()
                .filter(GuildChatMessage::isSystemMessage)
                .toList();
    }
}
