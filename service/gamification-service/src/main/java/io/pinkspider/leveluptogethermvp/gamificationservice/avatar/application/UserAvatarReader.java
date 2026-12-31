package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.translation.LocaleUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearableLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearablePartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatar;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 유저의 아바타를 읽어 응답으로 조립한다. 규칙(기본 구성·누가 무엇을 가졌는가·그릴 그림)은 {@link AvatarOutfitRule}·{@link
 * AvatarRenderer} 가 정하고, 여기는 필요한 것을 <b>적은 쿼리로</b> 읽어 넘긴다 — 부위와 그림은 한 번에 읽는다({@code
 * findWearableWithLayers}).
 *
 * <p>캐시에 담지 않는다. 남의 아바타는 프로필 화면마다 불리지만 쿼리는 아바타+입은 부위 1번, 부위+그림 1번, 피부색 1번이다(고른 색이 색 목록에서 빠진 드문 경우에만
 * 첫 색을 한 번 더 읽는다).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class UserAvatarReader {

    /** {@code IN ()} 을 피하려고 넘기는, 어느 부위의 ID 도 아닌 값 */
    static final Long NO_PART_ID = -1L;

    private static final Comparator<AvatarPart> PART_ORDER =
            Comparator.comparing(AvatarPart::getSlot)
                    .thenComparing(AvatarPart::getSortOrder)
                    .thenComparing(AvatarPart::getId);

    private static final Comparator<AvatarWearableLayerResponse> LAYER_ORDER =
            Comparator.comparingInt(AvatarWearableLayerResponse::zOrder)
                    .thenComparing(AvatarWearableLayerResponse::direction)
                    .thenComparing(AvatarWearableLayerResponse::gender);

    private final UserAvatarRepository userAvatarRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final AvatarPartRepository partRepository;
    private final AvatarPaletteRepository paletteRepository;
    private final AvatarPartProperties properties;

    /**
     * 내 아바타 — 저장한 구성과 그릴 그림, 그리고 꾸미기 화면이 쓰는 것(입을 수 있는 부위·성별별 기본 구성·고를 수 있는 색).
     *
     * @param acceptLanguage 부위 이름의 언어(없으면 한국어)
     */
    public MyAvatarResponse readMine(String userId, String acceptLanguage) {
        Optional<UserAvatar> avatar = findConfigured(userId);
        Set<Long> ownedPartIds =
                new HashSet<>(userAvatarPartRepository.findPartIdsByUserId(userId));
        Set<Long> lookupIds = new HashSet<>(ownedPartIds);
        avatar.ifPresent(a -> a.getSlots().forEach(slot -> lookupIds.add(slot.getPartId())));
        List<AvatarPart> catalog = partRepository.findWearableWithLayers(orNoPart(lookupIds));
        List<AvatarPalette> skinColors =
                paletteRepository.findByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType.SKIN);

        List<AvatarWearablePartResponse> parts =
                catalog.stream()
                        .filter(
                                part ->
                                        AvatarOutfitRule.ownedByEveryone(part)
                                                || ownedPartIds.contains(part.getId()))
                        .sorted(PART_ORDER)
                        .map(part -> toWearable(part, acceptLanguage))
                        .toList();
        Map<AvatarGender, List<AvatarSlotRef>> defaults = new EnumMap<>(AvatarGender.class);
        for (AvatarGender gender : AvatarOutfitRule.USER_GENDERS) {
            defaults.put(gender, toSlotRefs(AvatarOutfitRule.defaults(catalog, gender)));
        }
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(
                AvatarPaletteType.SKIN,
                skinColors.stream().map(AvatarSkinColorResponse::from).toList());

        return new MyAvatarResponse(
                AvatarOutfitRule.available(catalog),
                avatar.isPresent(),
                avatar.map(UserAvatar::getGender).orElse(null),
                avatar.map(a -> skinColorOf(a, skinColors)).orElse(null),
                avatar.map(UserAvatar::getVersion).orElse(0),
                avatar.map(UserAvatarReader::savedSlots).orElse(List.of()),
                avatar.map(a -> render(a, catalog)).orElse(null),
                canvas(),
                parts,
                defaults,
                palettes);
    }

    /**
     * 남의 아바타 — 그릴 것만. 아바타를 만들지 않은 유저(없는 유저 포함)는 {@code configured: false}. 저장된 아바타가 있으면 "기본 구성이
     * 준비됐는가"와 상관없이 그려 준다. 요청한 사람이 그 유저를 차단했는지는 부르는 쪽({@code UserAvatarService})이 먼저 본다.
     */
    public PublicAvatarResponse readPublic(String userId) {
        Optional<UserAvatar> found = findConfigured(userId);
        if (found.isEmpty()) {
            return notConfigured();
        }
        UserAvatar avatar = found.get();
        Set<Long> wornIds =
                avatar.getSlots().stream()
                        .map(UserAvatarSlot::getPartId)
                        .collect(Collectors.toSet());
        List<AvatarPart> catalog = partRepository.findWearableWithLayers(orNoPart(wornIds));
        return new PublicAvatarResponse(
                true,
                avatar.getGender(),
                publicSkinColorOf(avatar),
                avatar.getVersion(),
                render(avatar, catalog),
                canvas());
    }

    /** 아바타가 없는 유저의 응답 — 차단한 유저를 가릴 때도 같은 모양을 쓴다 */
    public PublicAvatarResponse notConfigured() {
        return PublicAvatarResponse.notConfigured(canvas());
    }

    /** 저장을 끝낸 아바타만 — 빈 행(version 0)은 만들지 않은 유저다 */
    private Optional<UserAvatar> findConfigured(String userId) {
        return userAvatarRepository.findWithSlots(userId).filter(UserAvatar::isConfigured);
    }

    private AvatarRenderResponse render(UserAvatar avatar, Collection<AvatarPart> catalog) {
        Map<Long, AvatarPart> partsById =
                catalog.stream().collect(Collectors.toMap(AvatarPart::getId, Function.identity()));
        Map<AvatarSlot, AvatarPart> saved = new EnumMap<>(AvatarSlot.class);
        for (UserAvatarSlot slot : avatar.getSlots()) {
            AvatarPart part = partsById.get(slot.getPartId());
            if (part != null) {
                saved.put(slot.getSlot(), part);
            }
        }
        AvatarGender gender = avatar.getGender();
        List<AvatarPart> drawn =
                AvatarOutfitRule.partsToDraw(saved, AvatarOutfitRule.fills(catalog, gender));
        return new AvatarRenderResponse(
                AvatarRenderer.render(gender, AvatarDirection.FRONT, drawn),
                AvatarRenderer.render(gender, AvatarDirection.SIDE, drawn));
    }

    private static List<AvatarSlotRef> savedSlots(UserAvatar avatar) {
        return avatar.slotsInOrder().stream()
                .map(slot -> new AvatarSlotRef(slot.getSlot(), slot.getPartId()))
                .toList();
    }

    private static List<AvatarSlotRef> toSlotRefs(Map<AvatarSlot, AvatarPart> bySlot) {
        return bySlot.entrySet().stream()
                .map(entry -> new AvatarSlotRef(entry.getKey(), entry.getValue().getId()))
                .toList();
    }

    /**
     * 만든 아바타에 입힐 피부색 — 고른 색. <b>색을 고르지 않았거나 고른 색이 색 목록에서 빠졌으면 색 목록의 첫 색</b>으로 채운다(응답에서만 — 저장된 값은
     * 그대로다. 몸 그림은 색을 입히는 전제의 회색조 그림이라 색이 없으면 회색 몸이 그대로 보인다). 색 목록이 비었으면 null.
     *
     * @param skinColors 피부색 목록(보이는 순서)
     */
    private static AvatarSkinColorResponse skinColorOf(
            UserAvatar avatar, List<AvatarPalette> skinColors) {
        return skinColors.stream()
                .filter(palette -> palette.getId().equals(avatar.getSkinPaletteId()))
                .findFirst()
                .or(() -> skinColors.stream().findFirst())
                .map(AvatarSkinColorResponse::from)
                .orElse(null);
    }

    /** 남의 아바타에 입힐 피부색 — 규칙은 {@link #skinColorOf} 와 같고, 색 목록 전체를 읽지 않는다(고른 색 한 행, 없으면 첫 색 한 행) */
    private AvatarSkinColorResponse publicSkinColorOf(UserAvatar avatar) {
        return Optional.ofNullable(avatar.getSkinPaletteId())
                .flatMap(paletteRepository::findById)
                .filter(palette -> palette.getPaletteType() == AvatarPaletteType.SKIN)
                .or(
                        () ->
                                paletteRepository.findFirstByPaletteTypeOrderBySortOrderAscIdAsc(
                                        AvatarPaletteType.SKIN))
                .map(AvatarSkinColorResponse::from)
                .orElse(null);
    }

    private static AvatarWearablePartResponse toWearable(AvatarPart part, String acceptLanguage) {
        return new AvatarWearablePartResponse(
                part.getId(),
                part.getSlot(),
                LocaleUtils.getLocalizedText(
                        part.getName(),
                        part.getNameEn(),
                        part.getNameAr(),
                        part.getNameJa(),
                        part.getNameZh(),
                        acceptLanguage),
                part.getAcquireType(),
                part.getSaleStatus(),
                part.getSortOrder(),
                part.getLayers().stream()
                        .map(AvatarWearableLayerResponse::from)
                        .sorted(LAYER_ORDER)
                        .toList());
    }

    private AvatarCanvasResponse canvas() {
        return new AvatarCanvasResponse(properties.getCanvasWidth(), properties.getCanvasHeight());
    }

    private static Collection<Long> orNoPart(Set<Long> partIds) {
        return partIds.isEmpty() ? List.of(NO_PART_ID) : partIds;
    }
}
