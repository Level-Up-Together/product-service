package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.event.GuildCreatedEvent;
import io.pinkspider.global.event.GuildJoinedEvent;
import io.pinkspider.global.event.GuildMasterAssignedEvent;
import io.pinkspider.global.event.GuildMemberRemovedEvent;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.moderation.annotation.ModerateImage;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildCreateRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildUpdateRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "guildTransactionManager", readOnly = true)
public class GuildService {

    // LUT-478: 길드 창설 가능 레벨 5 → 2 완화 (콜드스타트 — 창설이 막히면 길드 공급 자체가 안 늘어남).
    // 이 값은 3곳이 동기여야 한다 —
    // 여기(창설 검증) / gamification UserExperienceService(창설 가능 알림 임계값) / 웹 GuildHome.
    // LUT-375 는 gamification·웹만 바꿔 실제 창설이 여전히 400 이었다 (LUT-386 에서 정정).
    private static final int GUILD_CREATION_MIN_LEVEL = 2;

    private final GuildRepository guildRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final MissionCategoryService missionCategoryService;
    private final ApplicationEventPublisher eventPublisher;
    private final GuildHeadquartersService guildHeadquartersService;
    private final GuildImageStorageService guildImageStorageService;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final GuildHelper guildHelper;

    @Transactional(transactionManager = "guildTransactionManager")
    public GuildResponse createGuild(String userId, GuildCreateRequest request) {
        // 레벨 체크: 길드 창설은 GUILD_CREATION_MIN_LEVEL 이상부터 가능
        int userLevel =
                gamificationQueryFacadeService.getOrCreateUserExperience(userId).currentLevel();
        if (userLevel < GUILD_CREATION_MIN_LEVEL) {
            throw new IllegalStateException(
                    String.format(
                            "길드 창설은 레벨 %d 이상부터 가능합니다. (현재 레벨: %d)",
                            GUILD_CREATION_MIN_LEVEL, userLevel));
        }

        // 길드 마스터 1인 1길드 정책: 이미 다른 길드의 마스터인지 확인
        if (guildMemberRepository.isGuildMaster(userId)) {
            throw new IllegalStateException(
                    "이미 다른 길드의 마스터입니다. 새 길드를 창설하려면 기존 길드를 폐쇄하거나 마스터를 위임해주세요.");
        }

        // 카테고리 유효성 검증
        MissionCategoryResponse category =
                missionCategoryService.getCategory(request.getCategoryId());
        if (category == null || !category.getIsActive()) {
            throw new IllegalArgumentException("유효하지 않은 카테고리입니다.");
        }

        if (guildRepository.existsByNameAndIsActiveTrue(request.getName())) {
            throw new IllegalArgumentException("이미 존재하는 길드명입니다: " + request.getName());
        }

        // 거점 위치 설정 시 다른 길드와의 거리 검증
        if (request.getBaseLatitude() != null && request.getBaseLongitude() != null) {
            guildHeadquartersService.validateAndThrowIfInvalid(
                    null, request.getBaseLatitude(), request.getBaseLongitude());
        }

        // LUT-526: 최대 정원 = 기본 인원(10) + (길드 레벨 - 1). 신생 길드는 레벨 1 → 10.
        // 요청/관리자 값으로 임의 지정하지 않고 공식으로 결정한다.
        Guild guild =
                Guild.builder()
                        .name(request.getName())
                        .description(request.getDescription())
                        .visibility(request.getVisibility())
                        .joinType(
                                request.getJoinType() != null
                                        ? request.getJoinType()
                                        : GuildJoinType.OPEN)
                        .masterId(userId)
                        .categoryId(request.getCategoryId())
                        .maxMembers(Guild.maxMembersForLevel(1))
                        .imageUrl(request.getImageUrl())
                        .baseAddress(request.getBaseAddress())
                        .baseLatitude(request.getBaseLatitude())
                        .baseLongitude(request.getBaseLongitude())
                        .build();

        Guild savedGuild = guildRepository.save(guild);

        GuildMember masterMember =
                GuildMember.builder()
                        .guild(savedGuild)
                        .userId(userId)
                        .role(GuildMemberRole.MASTER)
                        .status(GuildMemberStatus.ACTIVE)
                        .joinedAt(LocalDateTime.now())
                        .build();

        guildMemberRepository.save(masterMember);

        // 길드 마스터 업적 및 가입 업적 이벤트 발행
        publishGuildAchievementEvents(userId, savedGuild, true, true);

        // 길드 창설 피드 프로젝션 이벤트 발행
        // LUT-517: 비공개 길드는 홈 활동 피드(GUILD_CREATED) 생성 제외 — isPublic 전달
        eventPublisher.publishEvent(
                new GuildCreatedEvent(
                        userId, savedGuild.getId(), savedGuild.getName(), savedGuild.isPublic()));

        log.info(
                "길드 생성 완료: id={}, name={}, master={}",
                savedGuild.getId(),
                savedGuild.getName(),
                userId);

        return guildHelper.buildGuildResponseWithCategory(savedGuild, 1);
    }

    @Transactional(transactionManager = "guildTransactionManager")
    public GuildResponse updateGuild(Long guildId, String userId, GuildUpdateRequest request) {
        Guild guild = guildHelper.findActiveGuildById(guildId);
        guildHelper.validateMaster(guild, userId);

        boolean textChanged = false;
        if (request.getName() != null && !request.getName().equals(guild.getName())) {
            if (guildRepository.existsByNameAndIsActiveTrue(request.getName())) {
                throw new IllegalArgumentException("이미 존재하는 길드명입니다: " + request.getName());
            }
            guild.setName(request.getName());
            textChanged = true;
        }
        if (request.getDescription() != null
                && !request.getDescription().equals(guild.getDescription())) {
            guild.setDescription(request.getDescription());
            textChanged = true;
        }
        if (textChanged) {
            // LUT-947: 이름·소개가 바뀌면 옛 번역문은 커밋 뒤 지운다 (다음 조회 때 새로 번역)
            eventPublisher.publishEvent(TranslationInvalidatedEvent.of(ContentType.GUILD, guildId));
        }
        if (request.getVisibility() != null) {
            guild.setVisibility(request.getVisibility());
        }
        if (request.getJoinType() != null) {
            guild.setJoinType(request.getJoinType());
        }
        // LUT-526: 최대 정원은 길드 레벨로 결정(10 + 레벨)되므로 수동 지정하지 않는다.
        if (request.getImageUrl() != null) {
            guild.setImageUrl(request.getImageUrl());
        }
        if (request.getBaseAddress() != null) {
            guild.setBaseAddress(request.getBaseAddress());
        }
        // 거점 위치 변경 시 다른 길드와의 거리 검증
        if (request.getBaseLatitude() != null && request.getBaseLongitude() != null) {
            guildHeadquartersService.validateAndThrowIfInvalid(
                    guildId, request.getBaseLatitude(), request.getBaseLongitude());
            guild.setBaseLatitude(request.getBaseLatitude());
            guild.setBaseLongitude(request.getBaseLongitude());
        } else if (request.getBaseLatitude() != null) {
            guild.setBaseLatitude(request.getBaseLatitude());
        } else if (request.getBaseLongitude() != null) {
            guild.setBaseLongitude(request.getBaseLongitude());
        }

        log.info("길드 수정 완료: id={}", guildId);
        int memberCount = (int) guildMemberRepository.countActiveMembers(guildId);
        return guildHelper.buildGuildResponseWithCategory(guild, memberCount);
    }

    /** 길드 이미지 업로드 */
    @ModerateImage
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildResponse uploadGuildImage(Long guildId, String userId, MultipartFile imageFile) {
        Guild guild = guildHelper.findActiveGuildById(guildId);
        guildHelper.validateMaster(guild, userId);

        // 유효성 검증
        if (!guildImageStorageService.isValidImage(imageFile)) {
            throw new IllegalArgumentException(
                    "유효하지 않은 이미지 파일입니다. (허용 확장자: jpg, jpeg, png, gif, webp / 최대 10MB)");
        }

        // 기존 이미지 삭제
        String oldImageUrl = guild.getImageUrl();
        if (oldImageUrl != null) {
            guildImageStorageService.delete(oldImageUrl);
        }

        // 새 이미지 저장
        String newImageUrl = guildImageStorageService.store(imageFile, guildId);
        guild.setImageUrl(newImageUrl);

        log.info("길드 이미지 업로드: guildId={}, imageUrl={}", guildId, newImageUrl);

        int memberCount = (int) guildMemberRepository.countActiveMembers(guildId);
        return guildHelper.buildGuildResponseWithCategory(guild, memberCount);
    }

    /** 길드 해체 길드 마스터만 해체할 수 있으며, 자신을 제외한 다른 멤버가 없어야 함 */
    @Transactional(transactionManager = "guildTransactionManager")
    public void dissolveGuild(Long guildId, String userId) {
        Guild guild = guildHelper.findActiveGuildById(guildId);

        // 길드 마스터인지 확인
        if (!guild.getMasterId().equals(userId)) {
            throw new IllegalStateException("길드 마스터만 길드를 해체할 수 있습니다.");
        }

        // 활성 멤버 수 확인 (마스터 제외)
        java.util.List<GuildMember> activeMembers =
                guildMemberRepository.findByGuildIdAndStatus(guildId, GuildMemberStatus.ACTIVE);
        long otherMemberCount =
                activeMembers.stream().filter(m -> !m.getUserId().equals(userId)).count();

        if (otherMemberCount > 0) {
            throw new IllegalStateException(
                    "길드를 해체하려면 먼저 모든 길드원을 내보내야 합니다. 현재 " + otherMemberCount + "명의 길드원이 있습니다.");
        }

        // 마스터 멤버 상태 변경
        GuildMember masterMember =
                guildMemberRepository
                        .findByGuildIdAndUserId(guildId, userId)
                        .orElseThrow(() -> new IllegalStateException("길드 멤버 정보를 찾을 수 없습니다."));
        masterMember.leave();

        // QA-213: 추방/탈퇴와 동일하게 길드장 본인의 길드 미션 참여도 정리되도록 이벤트 발행한다.
        // 해체는 마스터가 마지막 1인이라 별도 정리 트리거가 없어, 길드장의 길드 미션이 '나의 미션'에 잔존했음.
        eventPublisher.publishEvent(new GuildMemberRemovedEvent(userId, guildId));

        // 길드 비활성화
        guild.deactivate();
        // LUT-947: 해체한 길드의 이름·소개 번역문은 커밋 뒤 지운다
        eventPublisher.publishEvent(TranslationInvalidatedEvent.of(ContentType.GUILD, guildId));

        log.info("길드 해체: guildId={}, masterId={}, guildName={}", guildId, userId, guild.getName());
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
