package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarOutfitRule.SlotChoice;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatar;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 유저의 아바타 — 내 아바타 조회·저장, 남의 아바타 조회. 읽어서 응답으로 조립하는 일은 {@link UserAvatarReader}, 규칙은 {@link
 * AvatarOutfitRule} 이 맡는다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserAvatarService {

    private final UserAvatarReader reader;
    private final UserAvatarCreator creator;
    private final UserAvatarRepository userAvatarRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final AvatarPartRepository partRepository;
    private final AvatarPaletteRepository paletteRepository;
    private final UserQueryFacade userQueryFacade;
    private final AvatarLevelRewardService levelRewardService;

    /**
     * 내 아바타. 읽기 전에 빠진 레벨 보상을 채운다({@link AvatarLevelRewardService#fillOnRead} — 알림 없음, 실패해도 조회는 응답).
     * 이 메서드에는 트랜잭션을 걸지 않는다 — 채우기는 읽기 전용 트랜잭션 밖에서 따로 커밋해야 한다.
     */
    public MyAvatarResponse getMine(String userId, String acceptLanguage) {
        levelRewardService.fillOnRead(userId);
        return reader.readMine(userId, acceptLanguage);
    }

    /**
     * 통째로 저장한다 — 보낸 것이 전부다(예전에 입은 부위는 지워진다). 하나라도 걸리면 아무것도 바꾸지 않는다. 성공하면 버전이 1 오르고, 응답은 조회와 같은
     * 모양(저장 뒤 상태)이다.
     *
     * <p>같은 유저의 저장이 겹쳐도 오류가 나지 않는다: 행은 {@link UserAvatarCreator} 가 "없으면" 만들고(겹치면 진 쪽은 아무것도 하지 않는다),
     * 그 행을 잠근 뒤에 고친다 — 겹친 요청은 차례로 반영되고 나중 것이 남는다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public MyAvatarResponse save(
            String userId, UserAvatarSaveRequest request, String acceptLanguage) {
        AvatarGender gender = AvatarOutfitRule.parseGender(request.gender());
        List<SlotChoice> choices =
                request.slots().stream()
                        .map(slot -> new SlotChoice(slot.slot(), slot.partId()))
                        .toList();
        Set<Long> requestedPartIds =
                choices.stream().map(SlotChoice::partId).collect(Collectors.toSet());

        // 요청에 나온 부위를 그림과 함께 한 번에 읽는다(기본 제공 부위도 함께 온다). "기본 구성이 준비됐는가"는
        // 보지 않는다 — 그 값은 새로 만드는 입구를 보여 줄지만 정한다. 여기서는 보낸 구성만 검사한다
        List<AvatarPart> catalog =
                partRepository.findWearableWithLayers(
                        requestedPartIds.isEmpty()
                                ? List.of(UserAvatarReader.NO_PART_ID)
                                : requestedPartIds);
        Map<Long, AvatarPart> partsById =
                catalog.stream().collect(Collectors.toMap(AvatarPart::getId, Function.identity()));
        Set<Long> ownedPartIds =
                new HashSet<>(userAvatarPartRepository.findPartIdsByUserId(userId));
        Map<AvatarSlot, Long> worn =
                AvatarOutfitRule.validateOutfit(gender, choices, partsById, ownedPartIds);
        Long skinPaletteId = validatedSkinColor(request.skinColorId());

        // 검사를 모두 통과한 뒤에 행을 만든다 — 거절된 요청은 빈 행도 남기지 않는다
        creator.createIfAbsent(userId, gender);
        UserAvatar avatar =
                userAvatarRepository
                        .findByUserIdForUpdate(userId)
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "user_avatar row missing after create: " + userId));
        avatar.save(gender, skinPaletteId, worn);
        userAvatarRepository.flush();
        log.info(
                "아바타 저장: userId={}, gender={}, slots={}, version={}",
                userId,
                gender,
                worn.keySet(),
                avatar.getVersion());
        return reader.readMine(userId, acceptLanguage);
    }

    /**
     * 남의 아바타. 요청한 사람이 로그인했고 그 유저를 <b>차단했으면</b> 아바타가 없는 것으로 답한다(내가 차단한 경우만 — 차단당한 쪽에는 그대로 보인다). 차단
     * 목록을 읽지 못하면 아바타를 주지 않는다.
     *
     * @param viewerId 요청한 사람(비로그인이면 null)
     */
    public PublicAvatarResponse getPublic(String viewerId, String targetUserId) {
        if (hasBlocked(viewerId, targetUserId)) {
            return reader.notConfigured();
        }
        return reader.readPublic(targetUserId);
    }

    private boolean hasBlocked(String viewerId, String targetUserId) {
        if (viewerId == null || viewerId.equals(targetUserId)) {
            return false;
        }
        try {
            return userQueryFacade.getBlockedUserIds(viewerId).contains(targetUserId);
        } catch (RuntimeException e) {
            log.warn("아바타 조회 — 차단 목록 조회 실패, 아바타를 주지 않는다: viewerId={}", viewerId, e);
            return true;
        }
    }

    /**
     * 고른 피부색은 피부색 목록의 색이어야 한다(null = 고르지 않음). 색 행을 함께 쓰는 잠금으로 읽어, 이 저장이 끝날 때까지 어드민이 그 색을 지우지 못하게
     * 한다.
     */
    private Long validatedSkinColor(Long skinColorId) {
        if (skinColorId == null) {
            return null;
        }
        boolean found =
                paletteRepository
                        .findByIdForShare(skinColorId)
                        .filter(palette -> palette.getPaletteType() == AvatarPaletteType.SKIN)
                        .isPresent();
        if (!found) {
            throw AvatarException.of(
                    AvatarError.ME_SKIN_COLOR_NOT_FOUND, null, "skin_color_id", skinColorId);
        }
        return skinColorId;
    }
}
