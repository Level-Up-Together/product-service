package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteLinkResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInvitePreviewResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.JoinRequestStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildJoinRequestRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 길드 초대 링크 서비스 (LUT-519).
 *
 * <p>길드당 1개·불변인 초대 코드로 (1) 길드원의 링크 조회/지연 발급, (2) 비로그인 미리보기, (3) 인증 참여를 처리한다.
 *
 * <p>참여는 길드 종류에 따라 갈린다({@link GuildMemberService#joinByInviteLink}): 공개 + 자유 가입 길드와 비공개 길드(초대 전용)는
 * 바로 가입되고(업적·길드 고정 미션 자동 참여 LUT-518 로 이어진다), <b>공개 + 승인 가입 길드는 가입시키지 않고 승인 대기 신청을 만든다</b> — 마스터가 기존
 * '가입 신청 관리'에서 승인해야 가입된다. "승인을 거치는가"는 {@link Guild#inviteLinkRequiresApproval()} 한 곳에서 판정하고 발급·미리보기
 * 응답의 {@code requires_approval} 도 같은 값이다. 예전에는 어떤 길드든 링크로 바로 가입됐다(LUT-1027).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(transactionManager = "guildTransactionManager", readOnly = true)
public class GuildInviteLinkService {

    private final GuildRepository guildRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final GuildJoinRequestRepository joinRequestRepository;
    private final GuildHelper guildHelper;
    private final GuildMemberService guildMemberService;
    private final GuildInviteCodeGenerator inviteCodeGenerator;
    private final GuildTranslator guildTranslator;

    /** 길드원 전용 — 초대 링크 코드 조회(없으면 지연 발급). 코드는 길드가 삭제될 때까지 불변. */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildInviteLinkResponse getOrCreateInviteLink(Long guildId, String userId) {
        Guild guild = guildHelper.findActiveGuildById(guildId);
        if (!guildMemberRepository.isActiveMember(guildId, userId)) {
            throw new IllegalStateException("길드원만 초대 링크를 사용할 수 있습니다.");
        }

        String code = guild.getInviteCode();
        if (code == null || code.isBlank()) {
            code = inviteCodeGenerator.generateUnique();
            guild.setInviteCode(code);
            guildRepository.save(guild);
            log.info("길드 초대 코드 지연 발급: guildId={}", guildId);
        }
        return GuildInviteLinkResponse.builder()
                .code(code)
                .invitePath("/guild/invite/" + code)
                .requiresApproval(guild.inviteLinkRequiresApproval())
                .build();
    }

    /**
     * 비로그인 허용 — 초대 링크 미리보기. 잘못된/삭제된 코드는 예외가 아니라 valid=false 로 응답.
     *
     * <p>길드 이름·소개는 읽는 사람 언어로 번역해 {@code guild.translation} 에 싣는다(길드 상세와 같은 번역 캐시 행). 비로그인도 번역하고, 내가
     * 마스터인 길드는 원문이다.
     *
     * <p>{@code requires_approval} = 이 링크로 참여하면 승인 대기가 되는가(길드 기준 — 읽는 사람과 상관없다), {@code
     * join_request_pending} = 승인을 거치는 길드에서, 로그인한 읽는 사람이 길드원이 아니고 대기 중인 가입 신청이 있는가(바로 가입되는 길드는 옛 대기
     * 신청이 남아 있어도 false). 정원({@code joinable}·{@code reason})은 승인 가입 길드도 그대로 판정한다 — 정원이 차 있으면 신청도 받지
     * 않는다.
     *
     * @param userId 읽는 사람 (비로그인 null)
     * @param acceptLanguage Accept-Language 헤더 (없으면 기본 언어)
     */
    public GuildInvitePreviewResponse getPreview(
            String code, String userId, String acceptLanguage) {
        Guild guild =
                guildRepository
                        .findByInviteCode(code)
                        .filter(g -> Boolean.TRUE.equals(g.getIsActive()))
                        .orElse(null);
        if (guild == null) {
            return GuildInvitePreviewResponse.invalid();
        }

        int memberCount = (int) guildMemberRepository.countActiveMembers(guild.getId());
        boolean alreadyMember =
                userId != null && guildMemberRepository.isActiveMember(guild.getId(), userId);
        boolean full = memberCount >= guild.getMaxMembers();
        boolean joinable = alreadyMember || !full;
        String reason = (!alreadyMember && full) ? "FULL" : null;
        // 승인을 거치는 길드일 때만 본다 — 가입 방식을 자유 가입·비공개로 바꾼 길드에 옛 대기 신청이 남아 있어도,
        // 지금은 이 링크로 바로 가입되므로 "대기 중"이라고 답하지 않는다(화면이 참여 버튼을 막지 않게).
        boolean joinRequestPending =
                guild.inviteLinkRequiresApproval()
                        && userId != null
                        && !alreadyMember
                        && joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                                guild.getId(), userId, JoinRequestStatus.PENDING);

        GuildResponse guildResponse =
                guildHelper.buildGuildResponseWithCategory(guild, memberCount);
        applyTranslation(guild, guildResponse, userId, acceptLanguage);
        return GuildInvitePreviewResponse.builder()
                .valid(true)
                .joinable(joinable)
                .alreadyMember(alreadyMember)
                .requiresApproval(guild.inviteLinkRequiresApproval())
                .joinRequestPending(joinRequestPending)
                .reason(reason)
                .guild(guildResponse)
                .build();
    }

    /** 미리보기의 길드 응답에 번역을 싣는다. 초대 링크는 가입 입구라 번역에 실패해도 미리보기는 원문으로 응답한다({@code translation} 없음). */
    private void applyTranslation(
            Guild guild, GuildResponse guildResponse, String userId, String acceptLanguage) {
        try {
            guildTranslator.apply(List.of(guild), List.of(guildResponse), userId, acceptLanguage);
        } catch (RuntimeException e) {
            log.warn(
                    "길드 초대 링크 미리보기 — 길드 번역 실패(원문으로 응답): guildId={}, {}",
                    guild.getId(),
                    e.getMessage());
        }
    }

    /**
     * 인증 — 초대 링크로 참여 (멱등: 이미 멤버면 그대로 {@code JOINED}, 이미 대기 중인 신청이 있으면 그 신청으로 {@code PENDING}).
     *
     * <p>공개 + 자유 가입 길드와 비공개 길드는 바로 가입되고, 공개 + 승인 가입 길드는 승인 대기 신청이 만들어진다 — 가르는 곳은 {@link
     * GuildMemberService#joinByInviteLink}.
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildInviteJoinResponse join(String code, String userId) {
        Guild guild =
                guildRepository
                        .findByInviteCode(code)
                        .filter(g -> Boolean.TRUE.equals(g.getIsActive()))
                        .orElseThrow(() -> new IllegalArgumentException("유효하지 않은 초대 링크입니다."));

        return guildMemberService.joinByInviteLink(guild, userId);
    }
}
