package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.event.GuildJoinApprovedEvent;
import io.pinkspider.global.event.GuildJoinRejectedEvent;
import io.pinkspider.global.event.GuildJoinRequestedEvent;
import io.pinkspider.global.event.GuildJoinedEvent;
import io.pinkspider.global.event.GuildMasterAssignedEvent;
import io.pinkspider.global.event.GuildMemberJoinedChatNotifyEvent;
import io.pinkspider.global.event.GuildMemberKickedChatNotifyEvent;
import io.pinkspider.global.event.GuildMemberLeftChatNotifyEvent;
import io.pinkspider.global.event.GuildMemberRemovedEvent;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.DetailedTitleInfoDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.translation.TitleNameUtils;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildJoinRequestDto;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildJoinRequestResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildMemberResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildJoinRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.JoinRequestStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildJoinRequestRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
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
@Transactional(transactionManager = "guildTransactionManager", readOnly = true)
public class GuildMemberService {

    private final GuildMemberRepository guildMemberRepository;
    private final GuildJoinRequestRepository joinRequestRepository;
    private final UserQueryFacade userQueryFacadeService;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final ApplicationEventPublisher eventPublisher;
    private final GuildHelper guildHelper;
    private final GuildMasterSuccessionService guildMasterSuccessionService;

    @Transactional(transactionManager = "guildTransactionManager")
    public void transferMaster(Long guildId, String currentMasterId, String newMasterId) {
        Guild guild = guildHelper.findActiveGuildById(guildId);
        guildHelper.validateMaster(guild, currentMasterId);

        GuildMember newMaster =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, newMasterId)
                        .orElseThrow(() -> new IllegalArgumentException("새 길드 마스터가 길드원이 아닙니다."));

        if (!newMaster.isActive()) {
            throw new IllegalStateException("활성 상태의 길드원만 마스터가 될 수 있습니다.");
        }

        GuildMember currentMaster =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, currentMasterId)
                        .orElseThrow(() -> new IllegalStateException("현재 마스터를 찾을 수 없습니다."));

        currentMaster.demoteToMember();
        newMaster.promoteToMaster();
        guild.transferMaster(newMasterId);

        log.info("길드 마스터 이전: guildId={}, {} -> {}", guildId, currentMasterId, newMasterId);
    }

    // 가입 신청 또는 바로 가입 (공개 길드)
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildJoinRequestResponse requestJoin(
            Long guildId, String userId, GuildJoinRequestDto request) {
        Guild guild = guildHelper.findActiveGuildById(guildId);

        if (guild.isPrivate()) {
            throw new IllegalStateException("비공개 길드는 초대를 통해서만 가입할 수 있습니다.");
        }

        if (isMember(guildId, userId)) {
            throw new IllegalStateException("이미 길드 멤버입니다.");
        }

        int currentMembers = (int) guildMemberRepository.countActiveMembers(guildId);
        if (currentMembers >= guild.getMaxMembers()) {
            throw GuildCapacityException.guildFull();
        }

        // OPEN 길드는 바로 가입 처리
        if (guild.isOpenJoin()) {
            // 이전에 탈퇴/추방된 멤버인지 확인하여 재가입 처리
            Optional<GuildMember> existingMember =
                    guildMemberRepository.findByGuildIdAndUserId(guildId, userId);

            if (existingMember.isPresent() && existingMember.get().hasLeft()) {
                // 재가입 처리
                GuildMember member = existingMember.get();
                member.rejoin();

                // 길드 가입 업적 이벤트 발행
                publishGuildAchievementEvents(userId, guild, true, false);

                log.info("길드 재가입 (OPEN): guildId={}, userId={}", guildId, userId);
            } else {
                // 신규 가입
                GuildMember newMember =
                        GuildMember.builder()
                                .guild(guild)
                                .userId(userId)
                                .role(GuildMemberRole.MEMBER)
                                .status(GuildMemberStatus.ACTIVE)
                                .joinedAt(LocalDateTime.now())
                                .build();

                guildMemberRepository.save(newMember);

                // 길드 가입 업적 이벤트 발행
                publishGuildAchievementEvents(userId, guild, true, false);

                log.info("길드 바로 가입 (OPEN): guildId={}, userId={}", guildId, userId);
            }

            // 바로 가입된 경우 APPROVED 상태의 응답 반환 (멤버 정보 포함)
            int updatedMemberCount = (int) guildMemberRepository.countActiveMembers(guildId);
            return GuildJoinRequestResponse.forImmediateJoin(
                    guildId, guild.getName(), userId, updatedMemberCount);
        }

        // APPROVAL_REQUIRED 길드는 가입 신청 처리
        if (joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                guildId, userId, JoinRequestStatus.PENDING)) {
            throw new IllegalStateException("이미 가입 신청이 진행 중입니다.");
        }

        GuildJoinRequest savedRequest =
                createPendingJoinRequest(
                        guild, userId, request != null ? request.getMessage() : null);

        return GuildJoinRequestResponse.from(savedRequest);
    }

    /**
     * 승인 대기(PENDING) 가입 신청을 저장하고 길드 마스터·부길드마스터에게 알린다.
     *
     * <p>가입 신청({@link #requestJoin} 의 승인 가입 가지)과 초대 링크 참여({@link #joinByInviteLink})가 함께 쓴다 — 두 길이
     * 만든 신청은 같은 표의 같은 모양이고, 마스터는 같은 '가입 신청 관리'에서 승인·거절한다. 길드원 여부·정원·이미 대기 중인 신청은 부르는 쪽이 먼저 본다.
     *
     * @param message 신청 메시지 (초대 링크 참여는 null)
     */
    private GuildJoinRequest createPendingJoinRequest(Guild guild, String userId, String message) {
        Long guildId = guild.getId();
        GuildJoinRequest joinRequest =
                GuildJoinRequest.builder()
                        .guild(guild)
                        .requesterId(userId)
                        .message(message)
                        .build();

        GuildJoinRequest savedRequest = joinRequestRepository.save(joinRequest);
        log.info("길드 가입 신청 (APPROVAL_REQUIRED): guildId={}, requesterId={}", guildId, userId);

        // 길드 마스터/부마스터에게 알림 이벤트 발행
        List<String> officerIds = guildMemberRepository.findOfficerUserIdsByGuildId(guildId);
        if (!officerIds.isEmpty()) {
            String requesterNickname = userQueryFacadeService.getUserNickname(userId);
            eventPublisher.publishEvent(
                    new GuildJoinRequestedEvent(
                            userId,
                            requesterNickname,
                            guildId,
                            guild.getName(),
                            savedRequest.getId(),
                            officerIds));
        }

        return savedRequest;
    }

    public Page<GuildJoinRequestResponse> getPendingJoinRequests(
            Long guildId, String userId, Pageable pageable) {
        guildHelper.findActiveGuildById(guildId);
        validateMasterOrSubMaster(guildId, userId);

        return joinRequestRepository
                .findPendingRequests(guildId, pageable)
                .map(
                        request -> {
                            GuildJoinRequestResponse response =
                                    GuildJoinRequestResponse.from(request);
                            UserProfileInfo profile =
                                    userQueryFacadeService.getUserProfile(request.getRequesterId());
                            if (profile != null) {
                                response.withRequesterProfile(profile.nickname(), profile.picture())
                                        // LUT-905: 공개 국가(국기 표시를 켠 신청자만)
                                        .withRequesterCountryCode(profile.countryCode());
                            }
                            return response;
                        });
    }

    @Transactional(transactionManager = "guildTransactionManager")
    public GuildMemberResponse approveJoinRequest(Long requestId, String operatorId) {
        GuildJoinRequest request =
                joinRequestRepository
                        .findById(requestId)
                        .orElseThrow(() -> new IllegalArgumentException("가입 신청을 찾을 수 없습니다."));

        if (!request.isPending()) {
            throw new IllegalStateException("이미 처리된 가입 신청입니다.");
        }

        Guild guild = request.getGuild();
        validateMasterOrSubMaster(guild.getId(), operatorId);

        int currentMembers = (int) guildMemberRepository.countActiveMembers(guild.getId());
        if (currentMembers >= guild.getMaxMembers()) {
            throw GuildCapacityException.guildFull();
        }

        request.approve(operatorId);

        // 이전에 탈퇴/추방된 멤버인지 확인하여 재가입 처리
        Optional<GuildMember> existingMember =
                guildMemberRepository.findByGuildIdAndUserId(
                        guild.getId(), request.getRequesterId());
        GuildMember savedMember;

        if (existingMember.isPresent() && existingMember.get().hasLeft()) {
            // 재가입 처리
            GuildMember member = existingMember.get();
            member.rejoin();
            savedMember = member;
            log.info("길드 재가입 승인: guildId={}, userId={}", guild.getId(), request.getRequesterId());
        } else {
            // 신규 가입
            GuildMember newMember =
                    GuildMember.builder()
                            .guild(guild)
                            .userId(request.getRequesterId())
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            savedMember = guildMemberRepository.save(newMember);
            log.info("길드 가입 승인: guildId={}, userId={}", guild.getId(), request.getRequesterId());
        }

        // 길드 가입 업적 이벤트 발행
        publishGuildAchievementEvents(request.getRequesterId(), guild, true, false);

        // 채팅방에 가입 알림 메시지 전송
        String memberNickname = userQueryFacadeService.getUserNickname(request.getRequesterId());
        eventPublisher.publishEvent(
                new GuildMemberJoinedChatNotifyEvent(guild.getId(), memberNickname));

        // 신청자에게 승인 알림 발송 (LUT-300)
        eventPublisher.publishEvent(
                new GuildJoinApprovedEvent(
                        request.getRequesterId(), guild.getId(), guild.getName()));

        return GuildMemberResponse.from(savedMember);
    }

    @Transactional(transactionManager = "guildTransactionManager")
    public GuildJoinRequestResponse rejectJoinRequest(
            Long requestId, String operatorId, String reason) {
        GuildJoinRequest request =
                joinRequestRepository
                        .findById(requestId)
                        .orElseThrow(() -> new IllegalArgumentException("가입 신청을 찾을 수 없습니다."));

        if (!request.isPending()) {
            throw new IllegalStateException("이미 처리된 가입 신청입니다.");
        }

        Guild guild = request.getGuild();
        validateMasterOrSubMaster(guild.getId(), operatorId);

        request.reject(operatorId, reason);
        log.info("길드 가입 거절: guildId={}, requesterId={}", guild.getId(), request.getRequesterId());

        // 신청자에게 거절 알림 발송 (LUT-300)
        eventPublisher.publishEvent(
                new GuildJoinRejectedEvent(
                        request.getRequesterId(), guild.getId(), guild.getName()));

        return GuildJoinRequestResponse.from(request);
    }

    // 초대를 통한 가입 (비공개 길드용, 마스터 또는 부길드마스터)
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildMemberResponse inviteMember(Long guildId, String operatorId, String inviteeId) {
        Guild guild = guildHelper.findActiveGuildById(guildId);
        validateMasterOrSubMaster(guildId, operatorId);

        if (isMember(guildId, inviteeId)) {
            throw new IllegalStateException("이미 길드 멤버입니다.");
        }

        int currentMembers = (int) guildMemberRepository.countActiveMembers(guildId);
        if (currentMembers >= guild.getMaxMembers()) {
            throw GuildCapacityException.guildFull();
        }

        // 이전에 탈퇴/추방된 멤버인지 확인하여 재가입 처리
        Optional<GuildMember> existingMember =
                guildMemberRepository.findByGuildIdAndUserId(guildId, inviteeId);
        GuildMember savedMember;

        if (existingMember.isPresent() && existingMember.get().hasLeft()) {
            // 재가입 처리
            GuildMember member = existingMember.get();
            member.rejoin();
            savedMember = member;
            log.info("길드 재초대 (비공개): guildId={}, inviteeId={}", guildId, inviteeId);
        } else {
            // 신규 초대
            GuildMember newMember =
                    GuildMember.builder()
                            .guild(guild)
                            .userId(inviteeId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            savedMember = guildMemberRepository.save(newMember);
            log.info("길드 초대 (비공개): guildId={}, inviteeId={}", guildId, inviteeId);
        }

        // 길드 가입 업적 이벤트 발행
        publishGuildAchievementEvents(inviteeId, guild, true, false);

        // 채팅방에 가입 알림 메시지 전송
        String memberNickname = userQueryFacadeService.getUserNickname(inviteeId);
        eventPublisher.publishEvent(new GuildMemberJoinedChatNotifyEvent(guildId, memberNickname));

        log.info("길드원 초대: guildId={}, inviteeId={}", guildId, inviteeId);

        return GuildMemberResponse.from(savedMember);
    }

    @Transactional(transactionManager = "guildTransactionManager")
    public void leaveGuild(Long guildId, String userId) {
        Guild guild = guildHelper.findActiveGuildById(guildId);

        if (guild.isMaster(userId)) {
            throw new IllegalStateException("길드 마스터는 탈퇴할 수 없습니다. 먼저 마스터를 이전하세요.");
        }

        GuildMember member =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, userId)
                        .orElseThrow(() -> new IllegalArgumentException("길드 멤버가 아닙니다."));

        if (!member.isActive()) {
            throw new IllegalStateException("이미 탈퇴한 멤버입니다.");
        }

        // 탈퇴 전에 닉네임 조회 (탈퇴 후 조회 시 멤버가 아니라 실패할 수 있음)
        String memberNickname = userQueryFacadeService.getUserNickname(userId);

        member.leave();

        // 채팅방에 탈퇴 알림 메시지 전송
        eventPublisher.publishEvent(new GuildMemberLeftChatNotifyEvent(guildId, memberNickname));

        // 길드 미션 참여 정리용 이벤트 발행
        eventPublisher.publishEvent(new GuildMemberRemovedEvent(userId, guildId));

        log.info("길드 탈퇴: guildId={}, userId={}", guildId, userId);
    }

    /**
     * 회원 탈퇴에 따른 길드 멤버십 일괄 정리 (LUT-287)
     *
     * <p>일반 멤버는 탈퇴 처리한다. 길드 마스터는 남은 멤버가 있으면 마스터를 승계한 뒤 탈퇴하고, 남은 멤버가 없으면 길드를 해체한다. 승계 대상자는 오래 출석하지
     * 않은 마스터의 자동 승계와 같은 기준으로 고른다(LUT-969, {@link
     * GuildMasterSuccessionService#succeedOnWithdrawal}).
     *
     * <p>일반 멤버든 승계 뒤 빠지는 마스터든 단체채팅에 '길드를 떠났습니다' 메시지({@link GuildMemberLeftChatNotifyEvent})를 남기지
     * 않는다 — 회원 탈퇴한 유저의 정보는 길드원에게 알리지 않는다. 예전에는 이 이벤트를 냈고, 이 시점의 닉네임은 이미 익명화돼 있어 "탈퇴한 사용자님이 길드를
     * 떠났습니다" 가 쌓였다(LUT-972). 직접 나가기({@link #leaveGuild})·추방({@link #kickMember})의 메시지는 그대로다.
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public void cleanupMembershipsForWithdrawnUser(String userId) {
        List<GuildMember> memberships = guildMemberRepository.findAllActiveGuildMemberships(userId);
        if (memberships.isEmpty()) {
            return;
        }

        for (GuildMember member : memberships) {
            Guild guild = member.getGuild();
            if (guild.isMaster(userId)) {
                handleMasterWithdrawal(guild, member, userId);
            } else {
                member.leave();
                log.info("회원 탈퇴로 길드 탈퇴 처리: guildId={}, userId={}", guild.getId(), userId);
            }
            // 길드 미션 참여 정리 + DM 대화방 비활성화(chatservice) 트리거
            eventPublisher.publishEvent(new GuildMemberRemovedEvent(userId, guild.getId()));
        }
    }

    private void handleMasterWithdrawal(Guild guild, GuildMember masterMember, String userId) {
        List<GuildMember> others =
                guildMemberRepository
                        .findByGuildIdAndStatus(guild.getId(), GuildMemberStatus.ACTIVE)
                        .stream()
                        .filter(m -> !m.getUserId().equals(userId))
                        .toList();

        if (others.isEmpty()) {
            // 마지막 1인(마스터)의 회원 탈퇴 → 길드 해체 (dissolveGuild와 동일한 정리)
            masterMember.leave();
            guild.deactivate();
            // LUT-947: 해체한 길드의 이름·소개 번역문은 커밋 뒤 지운다
            eventPublisher.publishEvent(
                    TranslationInvalidatedEvent.of(ContentType.GUILD, guild.getId()));
            log.info("회원 탈퇴로 길드 해체: guildId={}, masterId={}", guild.getId(), userId);
            return;
        }

        // LUT-969: 최근 길드 미션 참여가 가장 많은 길드원에게 넘긴다(활동한 길드원이 없으면 부길드마스터 → 먼저 가입한 순).
        // 새 마스터·나머지 길드원 알림과 승계 기록도 여기서 남는다
        GuildMember successor =
                guildMasterSuccessionService.succeedOnWithdrawal(
                        guild, masterMember, others, LocalDateTime.now());
        masterMember.leave();
        log.info(
                "회원 탈퇴로 길드 마스터 승계: guildId={}, {} -> {}",
                guild.getId(),
                userId,
                successor.getUserId());
    }

    /** 부길드마스터 승격 길드 마스터만 멤버를 부길드마스터로 승격시킬 수 있음 */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildMemberResponse promoteToSubMaster(
            Long guildId, String masterId, String targetUserId) {
        return promoteToSubMaster(guildId, masterId, targetUserId, null);
    }

    /** LUT-255: locale에 맞는 장착 칭호명으로 응답 구성 */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildMemberResponse promoteToSubMaster(
            Long guildId, String masterId, String targetUserId, String locale) {
        Guild guild = guildHelper.findActiveGuildById(guildId);
        guildHelper.validateMaster(guild, masterId);

        if (masterId.equals(targetUserId)) {
            throw new IllegalStateException("자기 자신을 부길드마스터로 승격할 수 없습니다.");
        }

        GuildMember targetMember =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, targetUserId)
                        .orElseThrow(() -> new IllegalArgumentException("해당 사용자는 길드 멤버가 아닙니다."));

        if (!targetMember.isActive()) {
            throw new IllegalStateException("활성 상태의 멤버만 승격할 수 있습니다.");
        }

        if (targetMember.isMaster()) {
            throw new IllegalStateException("길드 마스터는 승격 대상이 아닙니다.");
        }

        if (targetMember.isSubMaster()) {
            throw new IllegalStateException("이미 부길드마스터입니다.");
        }

        targetMember.promoteToSubMaster();
        log.info("부길드마스터 승격: guildId={}, userId={}", guildId, targetUserId);

        return buildGuildMemberResponse(targetMember, locale);
    }

    /** 부길드마스터 강등 길드 마스터만 부길드마스터를 일반 멤버로 강등시킬 수 있음 */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildMemberResponse demoteFromSubMaster(
            Long guildId, String masterId, String targetUserId) {
        return demoteFromSubMaster(guildId, masterId, targetUserId, null);
    }

    /** LUT-255: locale에 맞는 장착 칭호명으로 응답 구성 */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildMemberResponse demoteFromSubMaster(
            Long guildId, String masterId, String targetUserId, String locale) {
        Guild guild = guildHelper.findActiveGuildById(guildId);
        guildHelper.validateMaster(guild, masterId);

        GuildMember targetMember =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, targetUserId)
                        .orElseThrow(() -> new IllegalArgumentException("해당 사용자는 길드 멤버가 아닙니다."));

        if (!targetMember.isSubMaster()) {
            throw new IllegalStateException("부길드마스터만 강등할 수 있습니다.");
        }

        targetMember.demoteToMember();
        log.info("부길드마스터 강등: guildId={}, userId={}", guildId, targetUserId);

        return buildGuildMemberResponse(targetMember, locale);
    }

    /** 멤버 추방 길드 마스터 또는 부길드마스터가 멤버를 추방할 수 있음 단, 부길드마스터는 다른 부길드마스터나 마스터를 추방할 수 없음 */
    @Transactional(transactionManager = "guildTransactionManager")
    public void kickMember(Long guildId, String operatorId, String targetUserId) {
        Guild guild = guildHelper.findActiveGuildById(guildId);

        if (operatorId.equals(targetUserId)) {
            throw new IllegalStateException("자기 자신을 추방할 수 없습니다.");
        }

        GuildMember operatorMember =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, operatorId)
                        .orElseThrow(() -> new IllegalStateException("길드 멤버가 아닙니다."));

        if (!operatorMember.isMasterOrSubMaster()) {
            throw new IllegalStateException("길드 마스터 또는 부길드마스터만 멤버를 추방할 수 있습니다.");
        }

        GuildMember targetMember =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, targetUserId)
                        .orElseThrow(() -> new IllegalArgumentException("해당 사용자는 길드 멤버가 아닙니다."));

        if (!targetMember.isActive()) {
            throw new IllegalStateException("이미 탈퇴하거나 추방된 멤버입니다.");
        }

        // 부길드마스터는 다른 부길드마스터나 마스터를 추방할 수 없음
        if (operatorMember.isSubMaster() && targetMember.isMasterOrSubMaster()) {
            throw new IllegalStateException("부길드마스터는 다른 부길드마스터나 길드 마스터를 추방할 수 없습니다.");
        }

        // 마스터는 자신을 추방할 수 없음 (위에서 이미 체크하지만 명시적으로)
        if (targetMember.isMaster()) {
            throw new IllegalStateException("길드 마스터는 추방할 수 없습니다.");
        }

        // 추방 전에 닉네임 조회
        String memberNickname = userQueryFacadeService.getUserNickname(targetUserId);

        targetMember.kick();

        // 채팅방에 추방 알림 메시지 전송
        eventPublisher.publishEvent(new GuildMemberKickedChatNotifyEvent(guildId, memberNickname));

        // 길드 미션 참여 정리용 이벤트 발행
        eventPublisher.publishEvent(new GuildMemberRemovedEvent(targetUserId, guildId));

        log.info("멤버 추방: guildId={}, operator={}, target={}", guildId, operatorId, targetUserId);
    }

    private void validateMasterOrSubMaster(Long guildId, String userId) {
        GuildMember member =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, userId)
                        .orElseThrow(() -> new IllegalStateException("길드 멤버가 아닙니다."));
        if (!member.isMasterOrSubMaster()) {
            throw new IllegalStateException("길드 마스터 또는 부길드마스터만 이 작업을 수행할 수 있습니다.");
        }
    }

    private boolean isMember(Long guildId, String userId) {
        return guildMemberRepository.isActiveMember(guildId, userId);
    }

    private GuildMemberResponse buildGuildMemberResponse(GuildMember member, String locale) {
        GuildMemberResponse response = GuildMemberResponse.from(member);
        UserProfileInfo profile = userQueryFacadeService.getUserProfile(member.getUserId());
        if (profile != null) {
            response.setNickname(profile.nickname());
            response.setProfileImageUrl(profile.picture());
            // LUT-904: 공개 국가(국기 표시를 켠 멤버만)
            response.setCountryCode(profile.countryCode());
            response.setUserLevel(profile.level() != null ? profile.level() : 1);
            try {
                // LUT-255: 한국어 고정 캐시(getDetailedEquippedTitleInfo) 대신
                // 다국어 필드가 포함된 장착 칭호 목록으로 locale에 맞게 조합
                DetailedTitleInfoDto titleInfo =
                        TitleNameUtils.buildDetailedTitleInfo(
                                gamificationQueryFacadeService.getEquippedTitlesByUserId(
                                        member.getUserId()),
                                locale);
                response.setEquippedTitleName(titleInfo.combinedName());
                response.setEquippedTitleRarity(titleInfo.highestRarity());
                response.setLeftTitleName(titleInfo.leftTitle());
                response.setLeftTitleRarity(titleInfo.leftRarity());
                response.setRightTitleName(titleInfo.rightTitle());
                response.setRightTitleRarity(titleInfo.rightRarity());
            } catch (Exception e) {
                log.warn("칭호 정보 조회 실패: userId={}", member.getUserId());
            }
            try {
                // LUT-424: 장착 아이템 희귀도 (썸네일 등급 표식용, 실패 시 빈 배열 유지)
                response.setEquippedItemRarities(
                        gamificationQueryFacadeService
                                .getEquippedItemRaritiesByUserIds(List.of(member.getUserId()))
                                .getOrDefault(member.getUserId(), List.of()));
            } catch (Exception e) {
                log.warn("장착 아이템 희귀도 조회 실패: userId={}", member.getUserId());
            }
            try {
                // LUT-1037: 구독자 여부 (썸네일 테두리용 — 멤버 목록과 같은 판정, 실패 시 false 유지)
                response.setIsSubscriber(
                        gamificationQueryFacadeService
                                .getSubscribedUserIds(List.of(member.getUserId()))
                                .contains(member.getUserId()));
            } catch (Exception e) {
                log.warn("구독자 여부 조회 실패: userId={}", member.getUserId());
            }
        }
        return response;
    }

    /**
     * 초대 링크로 길드에 참여한다 — 길드 종류에 따라 바로 가입시키거나 승인 대기 신청을 만든다.
     *
     * <ul>
     *   <li>공개 + 자유 가입, 비공개(초대 전용 — 가입 방식 값과 상관없이): {@link #addActiveMember} 로 바로 가입 → {@code
     *       JOINED}
     *   <li>공개 + 승인 가입({@link Guild#inviteLinkRequiresApproval()}): 가입시키지 않고 승인 대기 신청을 만든다 → {@code
     *       PENDING}. 신청 저장과 마스터·부길드마스터 알림은 가입 신청({@link #requestJoin})과 같은 코드({@link
     *       #createPendingJoinRequest})이고, 승인·거절도 같은 길({@link #approveJoinRequest}·{@link
     *       #rejectJoinRequest})이다
     * </ul>
     *
     * <p>다시 불러도 같다(멱등): 이미 길드원이면 어떤 길드든 {@code JOINED} 이고 신청을 만들지 않는다. 이미 대기 중인 신청이 있으면 새 신청도 알림도
     * 만들지 않고 그 신청으로 {@code PENDING} 을 돌려준다({@link #requestJoin} 은 이때 오류를 낸다 — 그쪽 동작은 그대로다). 정원이 찼으면
     * 새 신청을 만들지 않고 가입 신청과 같은 거절(400 {@code 040104})을 낸다 — 이미 대기 중인 신청은 정원이 찼어도 그대로 돌려준다(정원은 승인할 때
     * 다시 본다).
     *
     * <p>예전에 탈퇴·추방된 사람은 길드원이 아니므로 승인 가입 길드에서는 다시 신청이 만들어지고(승인할 때 재가입 처리), 예전에 거절된 신청이 있어도 새 신청을 만든다
     * — {@link #requestJoin} 과 같다.
     *
     * <p>예전에는 승인 가입 길드도 초대 링크로 바로 가입돼, 링크만 있으면 마스터 승인을 건너뛸 수 있었다(LUT-1027).
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildInviteJoinResponse joinByInviteLink(Guild guild, String userId) {
        Long guildId = guild.getId();
        if (!guild.inviteLinkRequiresApproval()) {
            addActiveMember(guild, userId); // 이미 길드원이면 아무것도 하지 않는다
            return GuildInviteJoinResponse.joined(guildId);
        }
        if (isMember(guildId, userId)) {
            return GuildInviteJoinResponse.joined(guildId);
        }

        // (길드, 신청자) 유니크 제약이 없어 대기 신청이 둘 이상일 수 있다 — 가장 먼저 만든 것을 돌려준다
        Optional<GuildJoinRequest> pendingRequest =
                joinRequestRepository.findFirstByGuildIdAndRequesterIdAndStatusOrderByIdAsc(
                        guildId, userId, JoinRequestStatus.PENDING);
        if (pendingRequest.isPresent()) {
            return GuildInviteJoinResponse.pending(guildId, pendingRequest.get().getId());
        }

        int currentMembers = (int) guildMemberRepository.countActiveMembers(guildId);
        if (currentMembers >= guild.getMaxMembers()) {
            throw GuildCapacityException.guildFull();
        }

        GuildJoinRequest savedRequest = createPendingJoinRequest(guild, userId, null);
        return GuildInviteJoinResponse.pending(guildId, savedRequest.getId());
    }

    /**
     * LUT-519: 초대 링크 참여의 바로 가입 길({@link #joinByInviteLink})에서 쓰는 공통 멤버 추가.
     *
     * <p>승인/공개 여부를 따지지 않고 활성 멤버로 추가한다 — 승인을 거쳐야 하는 길드인지는 부르는 쪽이 먼저 가른다. 이미 활성 멤버면 멱등하게 무시하고, 탈퇴/강퇴
     * 이력이 있으면 재가입 처리한다. {@code GuildJoinedEvent} 를 발행해 업적·길드 고정 미션 자동 참여(LUT-518)가 이어지게 한다.
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public void addActiveMember(Guild guild, String userId) {
        if (isMember(guild.getId(), userId)) {
            return; // 이미 활성 멤버 — 멱등
        }

        int currentMembers = (int) guildMemberRepository.countActiveMembers(guild.getId());
        if (currentMembers >= guild.getMaxMembers()) {
            throw GuildCapacityException.guildFull();
        }

        Optional<GuildMember> existingMember =
                guildMemberRepository.findByGuildIdAndUserId(guild.getId(), userId);
        if (existingMember.isPresent() && existingMember.get().hasLeft()) {
            existingMember.get().rejoin();
        } else {
            GuildMember newMember =
                    GuildMember.builder()
                            .guild(guild)
                            .userId(userId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();
            guildMemberRepository.save(newMember);
        }

        // 업적/고정 미션(LUT-518) 이벤트 + 채팅방 가입 알림
        publishGuildAchievementEvents(userId, guild, true, false);
        String memberNickname = userQueryFacadeService.getUserNickname(userId);
        eventPublisher.publishEvent(
                new GuildMemberJoinedChatNotifyEvent(guild.getId(), memberNickname));
    }

    /** 길드 업적 관련 이벤트 발행 - 길드 가입 시: GuildJoinedEvent 발행 - 길드 마스터 할당 시: GuildMasterAssignedEvent 발행 */
    private void publishGuildAchievementEvents(
            String userId, Guild guild, boolean isJoin, boolean isMaster) {
        if (isJoin) {
            eventPublisher.publishEvent(
                    new GuildJoinedEvent(userId, guild.getId(), guild.getName()));
            log.debug("길드 가입 이벤트 발행: userId={}, guildId={}", userId, guild.getId());
        }
        if (isMaster) {
            eventPublisher.publishEvent(
                    new GuildMasterAssignedEvent(userId, guild.getId(), guild.getName()));
            log.debug("길드 마스터 할당 이벤트 발행: userId={}, guildId={}", userId, guild.getId());
        }
    }
}
