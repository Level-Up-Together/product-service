package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.translation.LocaleUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearableLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아바타 상점 목록을 읽어 응답으로 조립한다. 규칙은 {@link AvatarShopRule}(가졌는가·잠겼는가·살 수 있는가)과 {@link
 * AvatarOutfitRule}(성별별 기본 구성)이 정하고, 여기는 적은 쿼리로 읽어 넘긴다 — 부위와 그림 1번, 피부색 목록 1번, 묶음 1번, (로그인했으면) 가진
 * 부위 1번·레벨 1번. 캐시에 담지 않는다(어드민에서 바꾼 값이 다음 조회부터 나온다).
 *
 * <p>읽기 전용 트랜잭션이다 — 쓰는 일(빠진 레벨 보상 채우기)은 이 트랜잭션이 시작되기 전에 {@link AvatarShopService} 가 따로 한다.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class AvatarCatalogReader {

    private static final Comparator<AvatarWearableLayerResponse> LAYER_ORDER =
            Comparator.comparingInt(AvatarWearableLayerResponse::zOrder)
                    .thenComparing(AvatarWearableLayerResponse::direction)
                    .thenComparing(AvatarWearableLayerResponse::gender);

    private final AvatarPartRepository partRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final UserExperienceService userExperienceService;
    private final AvatarPaletteRepository paletteRepository;
    private final AvatarBundleRepository bundleRepository;
    private final AvatarPartProperties properties;

    /**
     * @param viewerId 요청한 사람(비로그인이면 null — 기본 제공 부위만 가진 것으로, 레벨 1 로 본다)
     * @param slot 그 슬롯의 부위만(null = 전체). 성별별 기본 구성은 슬롯과 상관없이 전체다
     * @param acceptLanguage 이름·설명의 언어(없으면 한국어)
     */
    public AvatarCatalogResponse read(String viewerId, AvatarSlot slot, String acceptLanguage) {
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

        // 판매 중인 묶음 중 든 부위가 모두 판매 중인 것만 싣는다 — 하나라도 판매가 끝났으면 그 묶음은 목록에서 빠진다
        Map<Long, AvatarPart> catalogById =
                catalog.stream().collect(Collectors.toMap(AvatarPart::getId, Function.identity()));
        List<AvatarCatalogBundleResponse> bundles = new ArrayList<>();
        Set<Long> bundledPartIds = new HashSet<>();
        for (AvatarBundle bundle :
                bundleRepository.findWithPartsBySaleStatus(AvatarSaleStatus.ON_SALE)) {
            List<AvatarPart> bundleParts =
                    bundle.partIds().stream()
                            .map(catalogById::get)
                            .filter(Objects::nonNull)
                            .sorted(AvatarShopRule.PART_ORDER)
                            .toList();
            if (bundleParts.size() != bundle.getParts().size()
                    || !AvatarBundleRule.unsellablePartIds(bundleParts).isEmpty()) {
                continue;
            }
            bundleParts.forEach(part -> bundledPartIds.add(part.getId()));
            bundles.add(
                    toBundle(bundle, bundleParts, loggedIn, ownedPartIds, level, acceptLanguage));
        }

        // 묶음에 든 부위는 slot 과 상관없이 싣는다 — 화면이 part_id 로 그림을 찾는다
        List<AvatarCatalogPartResponse> parts =
                catalog.stream()
                        .filter(
                                part ->
                                        slot == null
                                                || part.getSlot() == slot
                                                || bundledPartIds.contains(part.getId()))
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
                bundles,
                palettes);
    }

    private static AvatarCatalogBundleResponse toBundle(
            AvatarBundle bundle,
            List<AvatarPart> parts,
            boolean loggedIn,
            Set<Long> ownedPartIds,
            int level,
            String acceptLanguage) {
        boolean ownedAll = AvatarBundleRule.ownedAll(parts, ownedPartIds);
        boolean locked = AvatarBundleRule.locked(parts, level);
        return new AvatarCatalogBundleResponse(
                bundle.getId(),
                LocaleUtils.getLocalizedText(
                        bundle.getName(),
                        bundle.getNameEn(),
                        bundle.getNameAr(),
                        bundle.getNameJa(),
                        bundle.getNameZh(),
                        acceptLanguage),
                LocaleUtils.getLocalizedText(
                        bundle.getDescription(),
                        bundle.getDescriptionEn(),
                        bundle.getDescriptionAr(),
                        bundle.getDescriptionJa(),
                        bundle.getDescriptionZh(),
                        acceptLanguage),
                bundle.getPrice(),
                AvatarBundleRule.myPrice(bundle.getPrice(), parts, ownedPartIds),
                parts.stream()
                        .map(
                                part ->
                                        new AvatarCatalogBundleResponse.BundlePart(
                                                part.getId(),
                                                part.getPrice(),
                                                AvatarShopRule.owned(part, ownedPartIds)))
                        .toList(),
                ownedAll,
                locked,
                // 로그인했고·든 부위가 모두 판매 중(위에서 걸렀다)·다 가지지 않음·잠기지 않음
                loggedIn && !ownedAll && !locked);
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
