package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.event.GuildMasterAssignedEvent;
import io.pinkspider.global.event.GuildMasterChangeNoticeEvent;
import io.pinkspider.global.event.GuildMasterSucceededEvent;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessorSelector.Candidate;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMasterSuccession;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionCancelReason;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionReason;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionSelection;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMasterSuccessionRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-969: 길드 마스터 자동 승계.
 *
 * <ul>
 *   <li><b>오래 출석하지 않은 마스터</b>: 배치가 {@link #notice} 로 예고하고(마스터에게 알림), 기한이 지나면 {@link
 *       #processNoticed} 가 넘긴다. 그사이 마스터가 출석하면 거둔다.
 *   <li><b>마스터의 회원 탈퇴</b>: {@link #succeedOnWithdrawal} 가 예고 없이 바로 넘긴다.
 * </ul>
 *
 * <p>두 경우 모두 같은 대상자 고르기({@link GuildMasterSuccessorSelector})와 같은 마스터 변경 경로({@link #changeMaster})를
 * 쓴다 — 멤버 역할·길드의 마스터 ID·이력·알림이 함께 바뀐다.
 */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "guildTransactionManager")
public class GuildMasterSuccessionService {

    /** 예고해 둔 길드 한 건을 처리한 결과 */
    public enum Outcome {
        /** 처리할 것이 없다(이미 끝난 기록) */
        SKIPPED,
        /** 아직 기한 전 */
        WAITING,
        /** 예고를 거뒀다 */
        CANCELED,
        /** 기한이 지났지만 넘겨받을 길드원이 없다 — 다음 실행 때 다시 본다 */
        NO_CANDIDATE,
        /** 마스터를 넘겼다 */
        TRANSFERRED
    }

    private final GuildRepository guildRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final GuildMasterSuccessionRepository successionRepository;
    private final GuildMasterSuccessorSelector successorSelector;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final UserQueryFacade userQueryFacadeService;
    private final GuildMasterSuccessionProperties properties;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 오래 출석하지 않은 마스터에게 예고한다. 마스터가 오래 출석하지 않았다는 판단은 부르는 쪽(배치)이 한다.
     *
     * <p>넘겨받을 길드원이 없으면 예고하지 않는다 — 넘기지 못할 예고를 보내지 않으려는 것이다. 다음 실행 때 다시 본다.
     *
     * @return 예고했으면 true
     */
    public boolean notice(Long guildId, String masterId, LocalDateTime now) {
        Guild guild = guildRepository.findByIdAndIsActiveTrue(guildId).orElse(null);
        if (guild == null || isBanned(guild) || !guild.isMaster(masterId)) {
            return false;
        }
        if (findNoticed(guildId).isPresent()) {
            return false;
        }
        List<GuildMember> members = guildMemberRepository.findActiveMembers(guildId);
        if (successorSelector.select(guildId, masterId, members, now).isEmpty()) {
            log.debug("길드 마스터 승계 예고 건너뜀 — 넘겨받을 길드원 없음: guildId={}", guildId);
            return false;
        }

        int noticeDays = properties.getNoticeDays();
        successionRepository.save(
                GuildMasterSuccession.noticed(guildId, masterId, now, now.plusDays(noticeDays)));
        eventPublisher.publishEvent(
                new GuildMasterChangeNoticeEvent(masterId, guildId, guild.getName(), noticeDays));
        log.info("길드 마스터 승계 예고: guildId={}, masterId={}, {}일 뒤", guildId, masterId, noticeDays);
        return true;
    }

    /** 예고해 둔 길드 한 건을 처리한다 — 거둘 까닭이 있으면 거두고, 기한이 지났으면 넘긴다. */
    public Outcome processNoticed(Long successionId, LocalDateTime now) {
        GuildMasterSuccession succession = successionRepository.findById(successionId).orElse(null);
        if (succession == null || !succession.isNoticed()) {
            return Outcome.SKIPPED;
        }
        Long guildId = succession.getGuildId();
        String masterId = succession.getPreviousMasterId();

        Guild guild = guildRepository.findByIdAndIsActiveTrue(guildId).orElse(null);
        if (guild == null || isBanned(guild)) {
            return cancel(succession, GuildMasterSuccessionCancelReason.GUILD_CLOSED, now);
        }
        if (!guild.isMaster(masterId)) {
            return cancel(succession, GuildMasterSuccessionCancelReason.MASTER_CHANGED, now);
        }
        boolean attended =
                !gamificationQueryFacadeService
                        .findUserIdsAttendedSince(List.of(masterId), succession.getNoticedAt())
                        .isEmpty();
        if (attended) {
            return cancel(succession, GuildMasterSuccessionCancelReason.MASTER_ATTENDED, now);
        }
        if (now.isBefore(succession.getDueAt())) {
            return Outcome.WAITING;
        }

        List<GuildMember> members = guildMemberRepository.findActiveMembers(guildId);
        Optional<Candidate> successor = successorSelector.select(guildId, masterId, members, now);
        if (successor.isEmpty()) {
            log.info("길드 마스터 승계 미룸 — 넘겨받을 길드원 없음: guildId={}", guildId);
            return Outcome.NO_CANDIDATE;
        }
        Candidate picked = successor.get();
        GuildMember masterMember =
                members.stream()
                        .filter(m -> m.getUserId().equals(masterId))
                        .findFirst()
                        .orElse(null);
        changeMaster(
                guild,
                masterMember,
                picked.member(),
                members,
                GuildMasterSuccessionReason.INACTIVE);
        succession.markTransferred(
                picked.member().getUserId(),
                GuildMasterSuccessionSelection.ACTIVITY,
                picked.participationCount(),
                picked.participationExp(),
                now);
        return Outcome.TRANSFERRED;
    }

    /**
     * 회원 탈퇴하는 마스터의 자리를 예고 없이 바로 넘긴다. 탈퇴 처리의 트랜잭션 안에서 불린다.
     *
     * <p>활동으로 고를 길드원이 없으면(최근 출석한 길드원이 없음) 예전 탈퇴 승계 순서(부길드마스터 → 먼저 가입한 순)로 넘긴다 — 길드원이 남아 있는데 길드를
     * 해체하지 않으려는 것이다.
     *
     * @param withdrawingMaster 탈퇴하는 마스터의 멤버 행 (탈퇴 처리는 부르는 쪽이 한다)
     * @param others 남는 활성 길드원 (비어 있으면 안 된다 — 그때는 부르는 쪽이 길드를 해체한다)
     * @return 새 마스터의 멤버 행
     */
    public GuildMember succeedOnWithdrawal(
            Guild guild,
            GuildMember withdrawingMaster,
            List<GuildMember> others,
            LocalDateTime now) {
        if (others.isEmpty()) {
            throw new IllegalArgumentException("넘겨받을 길드원이 없습니다: guildId=" + guild.getId());
        }
        String masterId = withdrawingMaster.getUserId();
        Optional<Candidate> byActivity =
                successorSelector.select(guild.getId(), masterId, others, now);
        Candidate picked = byActivity.orElseGet(() -> new Candidate(seniorMost(others), 0, 0));
        GuildMasterSuccessionSelection selection =
                byActivity.isPresent()
                        ? GuildMasterSuccessionSelection.ACTIVITY
                        : GuildMasterSuccessionSelection.SENIORITY;

        // 예고해 둔 승계가 있으면 닫는다 — 탈퇴로 이미 넘어갔다
        findNoticed(guild.getId())
                .ifPresent(
                        noticed ->
                                noticed.cancel(
                                        GuildMasterSuccessionCancelReason.MASTER_CHANGED, now));

        changeMaster(
                guild,
                withdrawingMaster,
                picked.member(),
                others,
                GuildMasterSuccessionReason.WITHDRAWAL);
        successionRepository.save(
                GuildMasterSuccession.transferredOnWithdrawal(
                        guild.getId(),
                        masterId,
                        picked.member().getUserId(),
                        selection,
                        picked.participationCount(),
                        picked.participationExp(),
                        now));
        return picked.member();
    }

    /**
     * 마스터를 바꾼다 — 자동 승계의 단일 변경 경로. 앞선 마스터는 일반 길드원이 되고, 새 마스터의 역할과 길드의 마스터 ID 가 함께 바뀐다. 커밋 뒤 새 마스터와
     * 나머지 길드원에게 알림이 나간다.
     *
     * @param previousMaster 앞선 마스터의 멤버 행 (없을 수 있다 — 길드의 마스터 ID 만 남은 경우)
     * @param notifyCandidates 마스터가 바뀐 것을 알릴 길드원이 들어 있는 목록 (새 마스터는 뺀다)
     */
    private void changeMaster(
            Guild guild,
            GuildMember previousMaster,
            GuildMember successor,
            List<GuildMember> notifyCandidates,
            GuildMasterSuccessionReason reason) {
        String previousMasterId = guild.getMasterId();
        String newMasterId = successor.getUserId();

        if (previousMaster != null) {
            previousMaster.demoteToMember();
        }
        successor.promoteToMaster();
        guild.transferMaster(newMasterId);

        // 탈퇴한 앞선 마스터에게는 알리지 않는다. 오래 출석하지 않아 넘어간 경우에는 길드에 남으므로 알린다
        List<String> memberIds =
                notifyCandidates.stream()
                        .filter(GuildMember::isActive)
                        .map(GuildMember::getUserId)
                        .filter(id -> !id.equals(newMasterId))
                        .filter(
                                id ->
                                        reason != GuildMasterSuccessionReason.WITHDRAWAL
                                                || !id.equals(previousMasterId))
                        .distinct()
                        .toList();

        // 길드 마스터 업적 다시 보기
        eventPublisher.publishEvent(
                new GuildMasterAssignedEvent(newMasterId, guild.getId(), guild.getName()));
        eventPublisher.publishEvent(
                new GuildMasterSucceededEvent(
                        newMasterId,
                        nicknameOf(newMasterId),
                        previousMasterId,
                        guild.getId(),
                        guild.getName(),
                        memberIds,
                        reason.name()));
        log.info(
                "길드 마스터 자동 승계({}): guildId={}, {} -> {}",
                reason,
                guild.getId(),
                previousMasterId,
                newMasterId);
    }

    /** 예전 탈퇴 승계 순서 — 부길드마스터 먼저, 그다음 먼저 가입한 순 */
    private static GuildMember seniorMost(List<GuildMember> members) {
        return members.stream()
                .min(
                        Comparator.comparing(
                                        (GuildMember m) ->
                                                m.getRole() == GuildMemberRole.SUB_MASTER ? 0 : 1)
                                .thenComparing(
                                        GuildMember::getJoinedAt,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                .orElseThrow();
    }

    private Optional<GuildMasterSuccession> findNoticed(Long guildId) {
        return successionRepository.findFirstByGuildIdAndStatusOrderByIdDesc(
                guildId, GuildMasterSuccessionStatus.NOTICED);
    }

    private static Outcome cancel(
            GuildMasterSuccession succession,
            GuildMasterSuccessionCancelReason reason,
            LocalDateTime now) {
        succession.cancel(reason, now);
        log.info(
                "길드 마스터 승계 예고 거둠({}): guildId={}, masterId={}",
                reason,
                succession.getGuildId(),
                succession.getPreviousMasterId());
        return Outcome.CANCELED;
    }

    private static boolean isBanned(Guild guild) {
        return Boolean.TRUE.equals(guild.getIsBanned());
    }

    /** 닉네임을 못 읽어도 승계는 한다 — 길드원 알림만 빠진다(알림 쪽이 빈 이름이면 보내지 않는다) */
    private String nicknameOf(String userId) {
        try {
            return userQueryFacadeService.getUserNickname(userId);
        } catch (Exception e) {
            log.warn("길드 마스터 승계 — 새 마스터 닉네임 조회 실패: userId={}", userId);
            return null;
        }
    }
}
