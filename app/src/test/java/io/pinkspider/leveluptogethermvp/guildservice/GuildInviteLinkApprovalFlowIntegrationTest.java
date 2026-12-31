package io.pinkspider.leveluptogethermvp.guildservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.pinkspider.global.event.GuildJoinRequestedEvent;
import io.pinkspider.global.event.GuildJoinedEvent;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildInviteLinkService;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMemberService;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInvitePreviewResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildJoinRequestResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildJoinRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildInviteJoinStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.JoinRequestStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildJoinRequestRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * 초대 링크 참여를 실제 DB(H2)와 실제 빈으로 확인한다 — 공개 + 승인 가입 길드는 링크로 와도 바로 가입되지 않고 승인 대기 신청 한 줄이 만들어지며, 그 신청이 기존
 * 가입 신청과 같은 길(가입 신청 관리 목록 → 승인·거절)로 처리된다.
 *
 * <p>Mockito 단위 테스트는 "저장소를 이렇게 불렀다"까지만 본다. 대기 신청을 찾는 조회({@code
 * findFirstByGuildIdAndRequesterIdAndStatusOrderByIdAsc})가 실제로 도는지, 다시 눌러도 신청이 한 줄인지, 초대 링크로 만든 신청을
 * 승인하면 길드원이 되는지(탈퇴·추방 이력은 재가입)는 여기서 본다. 테스트 트랜잭션은 끝에 되돌린다 — 커밋 뒤 리스너(알림·업적)는 돌지 않으므로, 알림은 "가입 신청
 * 이벤트가 몇 번 나갔는가"로 본다({@link RecordApplicationEvents} 는 기본 컨텍스트에 기록기만 붙인다 — 새 컨텍스트를 만들지 않는다).
 *
 * <p>예전에는 어떤 길드든 초대 링크로 바로 가입돼, 승인 가입 길드도 링크만 있으면 마스터 승인을 건너뛸 수 있었다(LUT-1027).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "guildTransactionManager")
@RecordApplicationEvents
@DisplayName("초대 링크 참여 — 승인 가입 길드는 승인 대기 통합 테스트")
class GuildInviteLinkApprovalFlowIntegrationTest {

    private static final String PREFIX = "lut1027-";
    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime());

    @Autowired private GuildInviteLinkService guildInviteLinkService;
    @Autowired private GuildMemberService guildMemberService;
    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildMemberRepository guildMemberRepository;
    @Autowired private GuildJoinRequestRepository joinRequestRepository;
    @Autowired private ApplicationEvents applicationEvents;

    @PersistenceContext(unitName = "guild")
    private EntityManager entityManager;

    // ==================== 승인 가입 길드 ====================

    @Test
    @DisplayName("승인 가입 길드: 초대 링크로 참여하면 길드원이 아니라 대기 신청 1행 → 다시 참여해도 1행·알림 1번 → 마스터가 승인하면 길드원")
    void approvalGuild_joinWaitsForApproval() {
        Guild guild = guild(GuildVisibility.PUBLIC, GuildJoinType.APPROVAL_REQUIRED);
        Long guildId = guild.getId();
        String code = guild.getInviteCode();
        String master = guild.getMasterId();
        String joiner = userId("joiner");

        // 초대하기를 누른 길드원에게: 이 링크로 온 사람은 승인을 거친다
        assertThat(guildInviteLinkService.getOrCreateInviteLink(guildId, master).requiresApproval())
                .isTrue();
        // 참여 전 미리보기
        GuildInvitePreviewResponse before = preview(code, joiner);
        assertThat(before.requiresApproval()).isTrue();
        assertThat(before.joinRequestPending()).isFalse();
        assertThat(before.alreadyMember()).isFalse();
        assertThat(before.joinable()).isTrue();

        // 1) 참여 → 가입되지 않고 승인 대기
        GuildInviteJoinResponse first = guildInviteLinkService.join(code, joiner);
        flushAndClear();

        assertThat(first.guildId()).isEqualTo(guildId);
        assertThat(first.status()).isEqualTo(GuildInviteJoinStatus.PENDING);
        assertThat(first.joinRequestId()).isNotNull();
        assertThat(guildMemberRepository.isActiveMember(guildId, joiner)).isFalse();
        assertThat(guildMemberRepository.findByGuildIdAndUserId(guildId, joiner)).isEmpty();
        assertThat(requestsOf(guildId, joiner))
                .singleElement()
                .satisfies(
                        request -> {
                            assertThat(request.getId()).isEqualTo(first.joinRequestId());
                            assertThat(request.getStatus()).isEqualTo(JoinRequestStatus.PENDING);
                            assertThat(request.getMessage()).isNull();
                        });

        // 2) 다시 참여 → 같은 신청, 새 행도 새 알림도 없다
        GuildInviteJoinResponse second = guildInviteLinkService.join(code, joiner);
        flushAndClear();

        assertThat(second).isEqualTo(first);
        assertThat(requestsOf(guildId, joiner)).hasSize(1);
        assertThat(joinRequestedEvents(guildId))
                .singleElement()
                .satisfies(
                        event -> {
                            assertThat(event.requesterId()).isEqualTo(joiner);
                            assertThat(event.joinRequestId()).isEqualTo(first.joinRequestId());
                            assertThat(event.officerIds()).containsExactly(master);
                        });
        assertThat(joinedEvents(guildId, joiner)).isEmpty();

        // 대기 중인 내가 미리보기를 다시 보면
        GuildInvitePreviewResponse waiting = preview(code, joiner);
        assertThat(waiting.joinRequestPending()).isTrue();
        assertThat(waiting.alreadyMember()).isFalse();
        // 비로그인에게는 대기 여부가 없다
        assertThat(preview(code, null).joinRequestPending()).isFalse();
        assertThat(preview(code, null).requiresApproval()).isTrue();

        // 3) 마스터의 '가입 신청 관리' 목록에 보이고, 기존 승인 길로 가입된다
        assertThat(
                        guildMemberService
                                .getPendingJoinRequests(guildId, master, PageRequest.of(0, 20))
                                .getContent())
                .extracting(GuildJoinRequestResponse::getId)
                .containsExactly(first.joinRequestId());

        guildMemberService.approveJoinRequest(first.joinRequestId(), master);
        flushAndClear();

        assertThat(guildMemberRepository.isActiveMember(guildId, joiner)).isTrue();
        assertThat(requestsOf(guildId, joiner))
                .singleElement()
                .satisfies(
                        request ->
                                assertThat(request.getStatus())
                                        .isEqualTo(JoinRequestStatus.APPROVED));
        assertThat(joinedEvents(guildId, joiner)).hasSize(1);

        // 4) 길드원이 된 뒤 다시 링크로 오면 JOINED — 새 신청을 만들지 않는다
        GuildInviteJoinResponse afterApproval = guildInviteLinkService.join(code, joiner);
        flushAndClear();

        assertThat(afterApproval.status()).isEqualTo(GuildInviteJoinStatus.JOINED);
        assertThat(afterApproval.joinRequestId()).isNull();
        assertThat(requestsOf(guildId, joiner)).hasSize(1);
        assertThat(joinRequestedEvents(guildId)).hasSize(1);
        GuildInvitePreviewResponse member = preview(code, joiner);
        assertThat(member.alreadyMember()).isTrue();
        assertThat(member.joinRequestPending()).isFalse();
        assertThat(member.requiresApproval()).isTrue();
    }

    @Test
    @DisplayName("승인 가입 길드: 거절된 뒤 다시 링크로 참여하면 새 대기 신청이 만들어지고 다시 알린다 (가입 신청과 같다)")
    void approvalGuild_rejectedThenJoinAgain() {
        Guild guild = guild(GuildVisibility.PUBLIC, GuildJoinType.APPROVAL_REQUIRED);
        Long guildId = guild.getId();
        String code = guild.getInviteCode();
        String joiner = userId("rejected");

        GuildInviteJoinResponse first = guildInviteLinkService.join(code, joiner);
        guildMemberService.rejectJoinRequest(first.joinRequestId(), guild.getMasterId(), "정원 조정");
        flushAndClear();

        assertThat(preview(code, joiner).joinRequestPending()).isFalse();
        assertThat(guildMemberRepository.isActiveMember(guildId, joiner)).isFalse();

        GuildInviteJoinResponse second = guildInviteLinkService.join(code, joiner);
        flushAndClear();

        assertThat(second.status()).isEqualTo(GuildInviteJoinStatus.PENDING);
        assertThat(second.joinRequestId()).isNotEqualTo(first.joinRequestId());
        assertThat(requestsOf(guildId, joiner))
                .extracting(GuildJoinRequest::getId, GuildJoinRequest::getStatus)
                .containsExactlyInAnyOrder(
                        tuple(first.joinRequestId(), JoinRequestStatus.REJECTED),
                        tuple(second.joinRequestId(), JoinRequestStatus.PENDING));
        assertThat(joinRequestedEvents(guildId)).hasSize(2);
        assertThat(guildMemberRepository.isActiveMember(guildId, joiner)).isFalse();
    }

    @ParameterizedTest(name = "예전 상태 {0}")
    @EnumSource(
            value = GuildMemberStatus.class,
            names = {"LEFT", "KICKED"})
    @DisplayName("승인 가입 길드: 예전에 탈퇴·추방된 사람도 링크로는 승인 대기이고, 승인하면 같은 멤버 행이 되살아난다")
    void approvalGuild_formerMemberWaitsThenRejoins(GuildMemberStatus formerStatus) {
        Guild guild = guild(GuildVisibility.PUBLIC, GuildJoinType.APPROVAL_REQUIRED);
        Long guildId = guild.getId();
        String former = userId("former");
        guildMemberRepository.save(
                GuildMember.builder()
                        .guild(guild)
                        .userId(former)
                        .role(GuildMemberRole.MEMBER)
                        .status(formerStatus)
                        .joinedAt(LocalDateTime.of(2026, 11, 1, 10, 0))
                        .build());
        flushAndClear();

        GuildInviteJoinResponse response =
                guildInviteLinkService.join(guild.getInviteCode(), former);
        flushAndClear();

        assertThat(response.status()).isEqualTo(GuildInviteJoinStatus.PENDING);
        assertThat(guildMemberRepository.findByGuildIdAndUserId(guildId, former))
                .get()
                .extracting(GuildMember::getStatus)
                .isEqualTo(formerStatus);

        guildMemberService.approveJoinRequest(response.joinRequestId(), guild.getMasterId());
        flushAndClear();

        assertThat(guildMemberRepository.findByGuildIdAndUserId(guildId, former))
                .get()
                .extracting(GuildMember::getStatus)
                .isEqualTo(GuildMemberStatus.ACTIVE);
        assertThat(guildMemberRepository.isActiveMember(guildId, former)).isTrue();
    }

    @Test
    @DisplayName("승인 가입 길드: 정원이 차 있으면 새 신청을 받지 않는다(400 040104) — 이미 낸 대기 신청은 정원이 찬 뒤에도 그대로 돌려준다")
    void approvalGuild_fullGuild() {
        Guild guild = guild(GuildVisibility.PUBLIC, GuildJoinType.APPROVAL_REQUIRED);
        Long guildId = guild.getId();
        String code = guild.getInviteCode();
        String early = userId("early");
        String late = userId("late");
        addMembers(guild, 8); // 마스터 포함 9명 — 정원 10

        GuildInviteJoinResponse earlyRequest = guildInviteLinkService.join(code, early);
        addMembers(guild, 1); // 10명 — 가득 참
        flushAndClear();

        assertThatThrownBy(() -> guildInviteLinkService.join(code, late))
                .isInstanceOfSatisfying(
                        GuildCapacityException.class,
                        e -> {
                            assertThat(e.getCode()).isEqualTo(GuildCapacityException.GUILD_FULL);
                            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                        });
        assertThat(requestsOf(guildId, late)).isEmpty();
        GuildInvitePreviewResponse latePreview = preview(code, late);
        assertThat(latePreview.joinable()).isFalse();
        assertThat(latePreview.reason()).isEqualTo("FULL");
        assertThat(latePreview.joinRequestPending()).isFalse();

        // 정원이 차기 전에 신청한 사람이 다시 누르면 오류가 아니라 그 신청이다
        assertThat(guildInviteLinkService.join(code, early)).isEqualTo(earlyRequest);
        assertThat(requestsOf(guildId, early)).hasSize(1);
        assertThat(joinRequestedEvents(guildId)).hasSize(1);
    }

    @Test
    @DisplayName("승인 가입 길드: 같은 사람의 대기 신청이 이미 두 줄이어도(유니크 제약이 없다) 먼저 만든 신청을 돌려주고 오류를 내지 않는다")
    void approvalGuild_duplicatePendingRows() {
        // (guild_id, requester_id) 유니크 제약이 없어, 동시에 온 두 요청은 대기 신청을 두 줄 만들 수 있다.
        // 제약을 더하면 이 테스트의 준비 단계가 실패한다 — 그때는 이 테스트를 지운다.
        Guild guild = guild(GuildVisibility.PUBLIC, GuildJoinType.APPROVAL_REQUIRED);
        Long guildId = guild.getId();
        String joiner = userId("double");
        GuildJoinRequest older =
                joinRequestRepository.save(
                        GuildJoinRequest.builder().guild(guild).requesterId(joiner).build());
        joinRequestRepository.save(
                GuildJoinRequest.builder().guild(guild).requesterId(joiner).build());
        flushAndClear();

        GuildInviteJoinResponse response =
                guildInviteLinkService.join(guild.getInviteCode(), joiner);
        flushAndClear();

        assertThat(response.status()).isEqualTo(GuildInviteJoinStatus.PENDING);
        assertThat(response.joinRequestId()).isEqualTo(older.getId());
        assertThat(requestsOf(guildId, joiner)).hasSize(2);
        assertThat(joinRequestedEvents(guildId)).isEmpty();
        assertThat(preview(guild.getInviteCode(), joiner).joinRequestPending()).isTrue();
    }

    // ==================== 바로 가입되는 길드 ====================

    @ParameterizedTest(name = "{0} + {1}")
    @CsvSource({"PUBLIC, OPEN", "PRIVATE, OPEN", "PRIVATE, APPROVAL_REQUIRED"})
    @DisplayName("공개 + 자유 가입 길드와 비공개 길드(가입 방식 값과 상관없이)는 초대 링크로 바로 가입된다 — 가입 신청은 만들지 않는다")
    void immediateGuild_joinsRightAway(GuildVisibility visibility, GuildJoinType joinType) {
        Guild guild = guild(visibility, joinType);
        Long guildId = guild.getId();
        String code = guild.getInviteCode();
        String joiner = userId("direct");

        assertThat(
                        guildInviteLinkService
                                .getOrCreateInviteLink(guildId, guild.getMasterId())
                                .requiresApproval())
                .isFalse();
        assertThat(preview(code, joiner).requiresApproval()).isFalse();

        GuildInviteJoinResponse response = guildInviteLinkService.join(code, joiner);
        flushAndClear();

        assertThat(response.guildId()).isEqualTo(guildId);
        assertThat(response.status()).isEqualTo(GuildInviteJoinStatus.JOINED);
        assertThat(response.joinRequestId()).isNull();
        assertThat(guildMemberRepository.isActiveMember(guildId, joiner)).isTrue();
        assertThat(requestsOf(guildId, joiner)).isEmpty();
        assertThat(joinRequestedEvents(guildId)).isEmpty();
        assertThat(joinedEvents(guildId, joiner)).hasSize(1);

        // 다시 눌러도 같다
        assertThat(guildInviteLinkService.join(code, joiner)).isEqualTo(response);
        assertThat(joinedEvents(guildId, joiner)).hasSize(1);
        GuildInvitePreviewResponse member = preview(code, joiner);
        assertThat(member.alreadyMember()).isTrue();
        assertThat(member.joinRequestPending()).isFalse();
    }

    // ==================== 준비·조회 도우미 ====================

    private static String userId(String name) {
        return PREFIX + name + "-" + SEQ.incrementAndGet();
    }

    /** 초대 코드가 있는 길드를 만들고 마스터를 길드원으로 넣는다. 이름은 한글이라 미리보기(ko)에서 번역을 거치지 않는다 */
    private Guild guild(GuildVisibility visibility, GuildJoinType joinType) {
        long seq = SEQ.incrementAndGet();
        Guild guild =
                guildRepository.save(
                        Guild.builder()
                                .name("초대 링크 길드 " + seq)
                                .visibility(visibility)
                                .joinType(joinType)
                                .masterId(PREFIX + "master-" + seq)
                                .categoryId(1L)
                                .inviteCode(("T" + Long.toString(seq, 36)).toUpperCase())
                                .build());
        guildMemberRepository.save(
                GuildMember.builder()
                        .guild(guild)
                        .userId(guild.getMasterId())
                        .role(GuildMemberRole.MASTER)
                        .joinedAt(LocalDateTime.of(2026, 12, 1, 10, 0))
                        .build());
        flushAndClear();
        return guild;
    }

    private void addMembers(Guild guild, int count) {
        for (int i = 0; i < count; i++) {
            guildMemberRepository.save(
                    GuildMember.builder()
                            .guild(guild)
                            .userId(userId("member"))
                            .joinedAt(LocalDateTime.of(2026, 12, 2, 10, 0))
                            .build());
        }
        flushAndClear();
    }

    private GuildInvitePreviewResponse preview(String code, String userId) {
        return guildInviteLinkService.getPreview(code, userId, "ko");
    }

    /** 그 사람이 그 길드에 낸 가입 신청 전부 (상태와 상관없이) */
    private List<GuildJoinRequest> requestsOf(Long guildId, String userId) {
        return joinRequestRepository.findByRequesterId(userId).stream()
                .filter(request -> request.getGuild().getId().equals(guildId))
                .toList();
    }

    private List<GuildJoinRequestedEvent> joinRequestedEvents(Long guildId) {
        return applicationEvents.stream(GuildJoinRequestedEvent.class)
                .filter(event -> event.guildId().equals(guildId))
                .toList();
    }

    private List<GuildJoinedEvent> joinedEvents(Long guildId, String userId) {
        return applicationEvents.stream(GuildJoinedEvent.class)
                .filter(event -> event.guildId().equals(guildId) && event.userId().equals(userId))
                .toList();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
