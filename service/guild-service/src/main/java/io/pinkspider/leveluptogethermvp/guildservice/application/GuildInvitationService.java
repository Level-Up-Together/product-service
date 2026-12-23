package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.country.PublicCountryCodes;
import io.pinkspider.global.event.GuildInvitationEvent;
import io.pinkspider.global.event.GuildJoinedEvent;
import io.pinkspider.global.event.GuildMemberJoinedChatNotifyEvent;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInvitationResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildInvitation;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildInvitationStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildInvitationRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 길드 초대 서비스 비공개 길드에서 마스터가 다른 유저를 초대하는 기능 제공 */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "guildTransactionManager", readOnly = true)
public class GuildInvitationService {

    private final GuildInvitationRepository invitationRepository;
    private final GuildRepository guildRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final UserQueryFacade userQueryFacadeService;
    private final ApplicationEventPublisher eventPublisher;
    private final UserMessageTranslator userMessageTranslator;
    private final GuildTranslator guildTranslator;

    /**
     * 길드 초대 발송
     *
     * @param guildId 길드 ID
     * @param inviterId 초대자 ID (마스터/부마스터)
     * @param inviteeId 초대 받는 사람 ID
     * @param message 초대 메시지 (선택)
     * @return 생성된 초대 정보
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildInvitationResponse sendInvitation(
            Long guildId, String inviterId, String inviteeId, String message) {
        // 길드 조회
        Guild guild =
                guildRepository
                        .findById(guildId)
                        .filter(g -> Boolean.TRUE.equals(g.getIsActive()))
                        .orElseThrow(() -> new IllegalArgumentException("길드를 찾을 수 없습니다."));

        // LUT-519: 공개/비공개 길드 모두 초대 가능 (기존 비공개-only 제한 폐지)

        // 초대자가 마스터/부마스터인지 확인
        validateMasterOrSubMaster(guildId, inviterId);

        // 초대 대상자가 존재하는지 확인
        if (!userQueryFacadeService.userExistsById(inviteeId)) {
            throw new IllegalArgumentException("초대 대상자를 찾을 수 없습니다.");
        }

        // LUT-519: 차단 관계(양방향)면 초대 불가
        if (userQueryFacadeService.isBlockedBetween(inviterId, inviteeId)) {
            throw new IllegalStateException("차단 관계인 사용자는 초대할 수 없습니다.");
        }

        // 이미 해당 길드 멤버인지 확인
        if (isMember(guildId, inviteeId)) {
            throw new IllegalStateException("이미 길드 멤버입니다.");
        }

        // 이미 대기 중인 초대가 있는지 확인
        if (invitationRepository.existsByGuildIdAndInviteeIdAndStatus(
                guildId, inviteeId, GuildInvitationStatus.PENDING)) {
            throw new IllegalStateException("이미 대기 중인 초대가 있습니다.");
        }

        // 길드 정원 확인
        int currentMembers = (int) guildMemberRepository.countActiveMembers(guildId);
        if (currentMembers >= guild.getMaxMembers()) {
            throw GuildCapacityException.guildFull();
        }

        // 초대 생성
        GuildInvitation invitation = GuildInvitation.create(guild, inviterId, inviteeId, message);
        GuildInvitation saved = invitationRepository.save(invitation);

        // 초대자 닉네임 조회
        String inviterNickname = userQueryFacadeService.getUserNickname(inviterId);

        // 알림 이벤트 발행
        eventPublisher.publishEvent(
                new GuildInvitationEvent(
                        inviterId,
                        inviteeId,
                        inviterNickname,
                        guild.getId(),
                        guild.getName(),
                        saved.getId()));

        log.info(
                "길드 초대 발송: guildId={}, inviterId={}, inviteeId={}, invitationId={}",
                guildId,
                inviterId,
                inviteeId,
                saved.getId());

        String inviteeNickname = userQueryFacadeService.getUserNickname(inviteeId);
        return withCountryCodes(
                GuildInvitationResponse.from(saved, inviterNickname, inviteeNickname));
    }

    /**
     * 초대 수락
     *
     * @param invitationId 초대 ID
     * @param userId 수락하는 유저 ID
     * @return 업데이트된 초대 정보
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildInvitationResponse acceptInvitation(Long invitationId, String userId) {
        GuildInvitation invitation =
                invitationRepository
                        .findByIdWithGuild(invitationId)
                        .orElseThrow(() -> new IllegalArgumentException("초대를 찾을 수 없습니다."));

        // 본인에게 온 초대인지 확인
        if (!invitation.getInviteeId().equals(userId)) {
            throw new IllegalStateException("본인에게 온 초대만 수락할 수 있습니다.");
        }

        // 대기 중인 초대인지 확인
        if (!invitation.isPending()) {
            throw new IllegalStateException("이미 처리된 초대입니다.");
        }

        // 만료 확인
        if (invitation.isExpired()) {
            invitation.expire();
            throw new IllegalStateException("초대가 만료되었습니다.");
        }

        Guild guild = invitation.getGuild();

        // 길드가 활성 상태인지 확인
        if (!Boolean.TRUE.equals(guild.getIsActive())) {
            throw new IllegalStateException("길드가 비활성화되었습니다.");
        }

        // 이미 멤버인지 확인
        if (isMember(guild.getId(), userId)) {
            invitation.accept();
            throw new IllegalStateException("이미 길드 멤버입니다.");
        }

        // 정원 확인
        int currentMembers = (int) guildMemberRepository.countActiveMembers(guild.getId());
        if (currentMembers >= guild.getMaxMembers()) {
            throw GuildCapacityException.guildFull();
        }

        // 초대 상태 업데이트
        invitation.accept();

        // 멤버로 추가
        Optional<GuildMember> existingMember =
                guildMemberRepository.findByGuildIdAndUserId(guild.getId(), userId);
        if (existingMember.isPresent() && existingMember.get().hasLeft()) {
            // 재가입 처리
            existingMember.get().rejoin();
            log.info("길드 재가입 (초대 수락): guildId={}, userId={}", guild.getId(), userId);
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
            log.info("길드 가입 (초대 수락): guildId={}, userId={}", guild.getId(), userId);
        }

        // 길드 가입 이벤트 발행 (업적 체크, 길드 미션 자동 참여 등)
        eventPublisher.publishEvent(new GuildJoinedEvent(userId, guild.getId(), guild.getName()));

        // 채팅방에 가입 알림 메시지 전송
        String memberNickname = userQueryFacadeService.getUserNickname(userId);
        eventPublisher.publishEvent(
                new GuildMemberJoinedChatNotifyEvent(guild.getId(), memberNickname));

        log.info("초대 수락: invitationId={}, userId={}", invitationId, userId);

        String inviterNickname = userQueryFacadeService.getUserNickname(invitation.getInviterId());
        String inviteeNickname = userQueryFacadeService.getUserNickname(invitation.getInviteeId());

        return withCountryCodes(
                GuildInvitationResponse.from(invitation, inviterNickname, inviteeNickname));
    }

    /**
     * 초대 거절
     *
     * @param invitationId 초대 ID
     * @param userId 거절하는 유저 ID
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public void rejectInvitation(Long invitationId, String userId) {
        GuildInvitation invitation =
                invitationRepository
                        .findById(invitationId)
                        .orElseThrow(() -> new IllegalArgumentException("초대를 찾을 수 없습니다."));

        // 본인에게 온 초대인지 확인
        if (!invitation.getInviteeId().equals(userId)) {
            throw new IllegalStateException("본인에게 온 초대만 거절할 수 있습니다.");
        }

        // 대기 중인 초대인지 확인
        if (!invitation.isPending()) {
            throw new IllegalStateException("이미 처리된 초대입니다.");
        }

        invitation.reject();
        log.info("초대 거절: invitationId={}, userId={}", invitationId, userId);
    }

    /**
     * 초대 취소 (마스터가 취소)
     *
     * @param invitationId 초대 ID
     * @param operatorId 취소하는 유저 ID (마스터/부마스터)
     */
    @Transactional(transactionManager = "guildTransactionManager")
    public void cancelInvitation(Long invitationId, String operatorId) {
        GuildInvitation invitation =
                invitationRepository
                        .findByIdWithGuild(invitationId)
                        .orElseThrow(() -> new IllegalArgumentException("초대를 찾을 수 없습니다."));

        // 마스터/부마스터 권한 확인
        validateMasterOrSubMaster(invitation.getGuild().getId(), operatorId);

        // 대기 중인 초대인지 확인
        if (!invitation.isPending()) {
            throw new IllegalStateException("이미 처리된 초대입니다.");
        }

        invitation.cancel();
        log.info("초대 취소: invitationId={}, operatorId={}", invitationId, operatorId);
    }

    /**
     * 내 대기 중인 초대 목록 조회
     *
     * @param userId 유저 ID
     * @param acceptLanguage 화면 언어 헤더 — LUT-944: 초대 메시지를 이 언어(기기·브라우저 언어 헤더가 있으면 그 언어)로 번역해 싣는다. 길드
     *     이름도 같은 언어로 번역해 {@code guild_translation} 에 싣는다(다른 화면의 길드 이름 번역과 같은 캐시)
     * @return 대기 중인 초대 목록
     */
    public List<GuildInvitationResponse> getMyPendingInvitations(
            String userId, String acceptLanguage) {
        List<GuildInvitation> invitations =
                invitationRepository.findByInviteeIdAndStatusWithGuild(
                        userId, GuildInvitationStatus.PENDING);

        // 만료된 초대 필터링 (조회 시점에 만료된 것 제외)
        List<GuildInvitation> validInvitations =
                invitations.stream().filter(inv -> !inv.isExpired()).toList();

        // 초대자 ID 수집
        List<String> inviterIds =
                validInvitations.stream().map(GuildInvitation::getInviterId).distinct().toList();

        // 초대자 프로필 조회 (캐시)
        Map<String, UserProfileInfo> inviterProfileMap =
                userQueryFacadeService.getUserProfiles(inviterIds);

        // 초대 받는 사람 닉네임 조회
        String inviteeNickname = userQueryFacadeService.getUserNickname(userId);
        // LUT-905: 초대한 사람(프로필)·받은 사람(나) 공개 국가
        String inviteeCountryCode = PublicCountryCodes.loadOne(userQueryFacadeService, userId);

        // LUT-944: 메시지가 있는 초대만 묶어 번역 (꺼져 있거나 실패하면 원문만)
        Map<Long, String> messages = new LinkedHashMap<>();
        for (GuildInvitation inv : validInvitations) {
            if (inv.getMessage() != null) {
                messages.put(inv.getId(), inv.getMessage());
            }
        }
        Map<Long, TranslationInfo> translations =
                userMessageTranslator.translate(
                        ContentType.GUILD_INVITATION, messages, acceptLanguage);
        Map<Long, TranslationInfo> guildNameTranslations =
                translateGuildNames(validInvitations, userId, acceptLanguage);

        return validInvitations.stream()
                .map(
                        inv -> {
                            UserProfileInfo inviterProfile =
                                    inviterProfileMap.get(inv.getInviterId());
                            String inviterNickname =
                                    inviterProfile != null
                                            ? inviterProfile.nickname()
                                            : "알 수 없는 사용자";
                            Guild guild = inv.getGuild();
                            int memberCount =
                                    (int) guildMemberRepository.countActiveMembers(guild.getId());
                            int currentLevel =
                                    guild.getCurrentLevel() != null ? guild.getCurrentLevel() : 1;
                            return GuildInvitationResponse.fromReceived(
                                            inv,
                                            inviterNickname,
                                            inviteeNickname,
                                            memberCount,
                                            currentLevel)
                                    .withCountryCodes(
                                            inviterProfile != null
                                                    ? inviterProfile.countryCode()
                                                    : null,
                                            inviteeCountryCode)
                                    .withTranslation(translations.get(inv.getId()))
                                    .withGuildTranslation(guildNameTranslations.get(guild.getId()));
                        })
                .toList();
    }

    /**
     * 받은 초대의 길드 이름을 받는 사람 언어로 번역한다 — 길드 ID → 번역({@code title} 만). 길드 상세·추천 길드·나의 미션이 쓰는 길드 이름 번역과
     * 같은 캐시 행을 쓴다. 번역에 실패해도 초대 목록은 원문으로 응답한다(빈 맵).
     */
    private Map<Long, TranslationInfo> translateGuildNames(
            List<GuildInvitation> invitations, String userId, String acceptLanguage) {
        if (invitations.isEmpty()) {
            return Map.of();
        }
        Map<Long, Guild> guilds = new LinkedHashMap<>();
        for (GuildInvitation invitation : invitations) {
            guilds.putIfAbsent(invitation.getGuild().getId(), invitation.getGuild());
        }
        try {
            return guildTranslator.translateNames(guilds.values(), userId, acceptLanguage);
        } catch (RuntimeException e) {
            log.warn("받은 길드 초대 — 길드 이름 번역 실패(원문으로 응답): {}", e.getMessage());
            return Map.of();
        }
    }

    /**
     * 특정 길드의 대기 중인 초대 목록 조회 (마스터용)
     *
     * @param guildId 길드 ID
     * @param operatorId 조회하는 유저 ID (마스터/부마스터)
     * @return 대기 중인 초대 목록
     */
    public List<GuildInvitationResponse> getGuildPendingInvitations(
            Long guildId, String operatorId) {
        validateMasterOrSubMaster(guildId, operatorId);

        List<GuildInvitation> invitations =
                invitationRepository.findByGuildIdAndStatus(guildId, GuildInvitationStatus.PENDING);

        // 초대자/초대받는 사람 ID 수집
        List<String> userIds =
                invitations.stream()
                        .flatMap(
                                inv ->
                                        java.util.stream.Stream.of(
                                                inv.getInviterId(), inv.getInviteeId()))
                        .distinct()
                        .toList();

        // 사용자 프로필 조회 (캐시)
        Map<String, UserProfileInfo> profileMap = userQueryFacadeService.getUserProfiles(userIds);

        return invitations.stream()
                .map(
                        inv -> {
                            UserProfileInfo inviterProfile = profileMap.get(inv.getInviterId());
                            UserProfileInfo inviteeProfile = profileMap.get(inv.getInviteeId());
                            String inviterNickname =
                                    inviterProfile != null
                                            ? inviterProfile.nickname()
                                            : "알 수 없는 사용자";
                            String inviteeNickname =
                                    inviteeProfile != null
                                            ? inviteeProfile.nickname()
                                            : "알 수 없는 사용자";
                            return GuildInvitationResponse.from(
                                            inv, inviterNickname, inviteeNickname)
                                    // LUT-905: 공개 국가 — 프로필 값
                                    .withCountryCodes(
                                            inviterProfile != null
                                                    ? inviterProfile.countryCode()
                                                    : null,
                                            inviteeProfile != null
                                                    ? inviteeProfile.countryCode()
                                                    : null);
                        })
                .toList();
    }

    /** LUT-905: 단건 응답 — 초대한 사람·받은 사람 공개 국가를 한 번에 읽어 붙인다 */
    private GuildInvitationResponse withCountryCodes(GuildInvitationResponse response) {
        PublicCountryCodes codes =
                PublicCountryCodes.load(
                        userQueryFacadeService,
                        java.util.Arrays.asList(response.inviterId(), response.inviteeId()));
        return response.withCountryCodes(
                codes.of(response.inviterId()), codes.of(response.inviteeId()));
    }

    /** 마스터 또는 부마스터 권한 검증 */
    private void validateMasterOrSubMaster(Long guildId, String userId) {
        GuildMember member =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, userId)
                        .filter(m -> m.getStatus() == GuildMemberStatus.ACTIVE)
                        .orElseThrow(() -> new IllegalStateException("길드 멤버가 아닙니다."));

        if (member.getRole() != GuildMemberRole.MASTER
                && member.getRole() != GuildMemberRole.SUB_MASTER) {
            throw new IllegalStateException("길드 마스터 또는 부마스터만 이 작업을 수행할 수 있습니다.");
        }
    }

    /** 멤버 여부 확인 */
    private boolean isMember(Long guildId, String userId) {
        return guildMemberRepository
                .findByGuildIdAndUserId(guildId, userId)
                .map(member -> member.getStatus() == GuildMemberStatus.ACTIVE)
                .orElse(false);
    }
}
