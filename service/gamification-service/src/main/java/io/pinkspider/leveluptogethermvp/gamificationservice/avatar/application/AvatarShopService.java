package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.translation.LocaleUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearableLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아바타 상점 목록. 규칙은 {@link AvatarShopRule}(가졌는가·잠겼는가·살 수 있는가)과 {@link AvatarOutfitRule}(성별별 기본 구성)이
 * 정하고, 여기는 적은 쿼리로 읽어 넘긴다 — 부위와 그림 1번, 피부색 목록 1번, (로그인했으면) 가진 부위 1번·레벨 1번. 캐시에 담지 않는다(어드민에서 바꾼 값이 다음
 * 조회부터 나온다).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class AvatarShopService {

    private static final Comparator<AvatarWearableLayerResponse> LAYER_ORDER =
            Comparator.comparingInt(AvatarWearableLayerResponse::zOrder)
                    .thenComparing(AvatarWearableLayerResponse::direction)
                    .thenComparing(AvatarWearableLayerResponse::gender);

    private final AvatarPartRepository partRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final UserExperienceService userExperienceService;
    private final AvatarPaletteRepository paletteRepository;
    private final AvatarPartProperties properties;

    /**
     * @param viewerId 요청한 사람(비로그인이면 null — 기본 제공 부위만 가진 것으로, 레벨 1 로 본다)
     * @param slot 그 슬롯의 부위만(null = 전체). 성별별 기본 구성은 슬롯과 상관없이 전체다
     * @param acceptLanguage 이름·설명의 언어(없으면 한국어)
     */
    public AvatarCatalogResponse getCatalog(
            String viewerId, AvatarSlot slot, String acceptLanguage) {
        boolean loggedIn = viewerId != null;
        Set<Long> ownedPartIds =
                loggedIn
                        ? new HashSet<>(userAvatarPartRepository.findPartIdsByUserId(viewerId))
                        : Set.of();
        int level =
                loggedIn
                        ? userExperienceService.getUserLevel(viewerId)
                        : AvatarShopRule.ANONYMOUS_LEVEL;
        List<AvatarPart> catalog = partRepository.findCatalogWithLayers(orNoPart(ownedPartIds));

        List<AvatarCatalogPartResponse> parts =
                catalog.stream()
                        .filter(part -> slot == null || part.getSlot() == slot)
                        .filter(
                                part ->
                                        AvatarShopRule.listed(
                                                part, AvatarShopRule.owned(part, ownedPartIds)))
                        .sorted(AvatarShopRule.PART_ORDER)
                        .map(part -> toPart(part, loggedIn, ownedPartIds, level, acceptLanguage))
                        .toList();
        Map<AvatarGender, List<AvatarSlotRef>> defaults = new EnumMap<>(AvatarGender.class);
        for (AvatarGender gender : AvatarOutfitRule.USER_GENDERS) {
            defaults.put(
                    gender,
                    AvatarOutfitRule.defaults(catalog, gender).entrySet().stream()
                            .map(
                                    entry ->
                                            new AvatarSlotRef(
                                                    entry.getKey(), entry.getValue().getId()))
                            .toList());
        }
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(
                AvatarPaletteType.SKIN,
                paletteRepository
                        .findByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType.SKIN)
                        .stream()
                        .map(AvatarSkinColorResponse::from)
                        .toList());
        return new AvatarCatalogResponse(
                new AvatarCanvasResponse(properties.getCanvasWidth(), properties.getCanvasHeight()),
                defaults,
                parts,
                // 묶음 판매가 생기기 전에는 늘 빈 배열이다
                List.of(),
                palettes);
    }

    private static AvatarCatalogPartResponse toPart(
            AvatarPart part,
            boolean loggedIn,
            Set<Long> ownedPartIds,
            int level,
            String acceptLanguage) {
        boolean owned = AvatarShopRule.owned(part, ownedPartIds);
        boolean locked = AvatarShopRule.locked(part, level);
        boolean purchase = part.getAcquireType() == AvatarAcquireType.PURCHASE;
        return new AvatarCatalogPartResponse(
                part.getId(),
                part.getSlot(),
                LocaleUtils.getLocalizedText(
                        part.getName(),
                        part.getNameEn(),
                        part.getNameAr(),
                        part.getNameJa(),
                        part.getNameZh(),
                        acceptLanguage),
                LocaleUtils.getLocalizedText(
                        part.getDescription(),
                        part.getDescriptionEn(),
                        part.getDescriptionAr(),
                        part.getDescriptionJa(),
                        part.getDescriptionZh(),
                        acceptLanguage),
                part.getAcquireType(),
                part.getSaleStatus(),
                part.getSortOrder(),
                purchase ? part.getPrice() : null,
                purchase ? part.getRequiredLevel() : null,
                part.getAcquireType() == AvatarAcquireType.LEVEL ? part.getAcquireLevel() : null,
                owned,
                locked,
                AvatarShopRule.purchasable(loggedIn, part, owned, locked),
                part.getLayers().stream()
                        .map(AvatarWearableLayerResponse::from)
                        .sorted(LAYER_ORDER)
                        .toList());
    }

    private static Collection<Long> orNoPart(Set<Long> partIds) {
        return partIds.isEmpty() ? List.of(UserAvatarReader.NO_PART_ID) : partIds;
    }
}
