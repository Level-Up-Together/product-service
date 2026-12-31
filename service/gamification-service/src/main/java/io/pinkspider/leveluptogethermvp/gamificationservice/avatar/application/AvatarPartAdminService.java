package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartLayerRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 어드민 아바타 아이템 등록·수정·삭제·판매 상태. 규칙은 서버가 판정하고 어기면 {@link AvatarException}(4xx)이다 — 판정 자체는 {@link
 * AvatarPartRule}, 여기는 순서와 저장을 맡는다.
 *
 * <p>목록·상세는 캐시에 담지 않는다(어드민이 방금 고친 값을 바로 봐야 하고, 캐시된 엔티티는 칸을 더한 뒤 옛 값이 남는다).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(transactionManager = "gamificationTransactionManager")
public class AvatarPartAdminService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 100;

    private final AvatarPartRepository partRepository;
    private final AvatarImageStorageService imageStorage;
    private final AvatarStoredFileCleaner fileCleaner;
    private final AvatarLayerBoundsMeasurer boundsMeasurer;
    private final AvatarBundleRepository bundleRepository;

    /** 목록 — 부위·판매 상태로 거르고 이름(5개 언어, 대소문자 무시)으로 찾는다. 정렬은 부위 → 정렬 순서 → ID */
    @Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
    public AvatarPartPageResponse search(
            AvatarSlot slot, AvatarSaleStatus saleStatus, String keyword, int page, int size) {
        int safeSize = size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        Page<AvatarPart> found =
                partRepository.search(
                        slot,
                        saleStatus,
                        likePattern(keyword),
                        PageRequest.of(Math.max(page, 0), safeSize));
        return AvatarPartPageResponse.from(
                found, found.getContent().stream().map(AvatarPartResponse::from).toList());
    }

    @Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
    public AvatarPartResponse get(Long id) {
        return AvatarPartResponse.from(find(id));
    }

    /** 등록 — 판매 상태는 늘 준비 중(DRAFT)으로 시작한다 */
    public AvatarPartResponse create(AvatarPartRequest request) {
        AvatarPartRule.requireOpenSlot(request.slot());
        AvatarPartRule.validateNumbers(
                request.price(),
                request.requiredLevel(),
                request.acquireLevel(),
                request.sortOrder());
        List<AvatarPartLayerSpec> layers = validatedLayers(request.slot(), request.layers());

        AvatarPart part =
                AvatarPart.builder()
                        .slot(request.slot())
                        .saleStatus(AvatarSaleStatus.DRAFT)
                        .sortOrder(request.sortOrder() == null ? 0 : request.sortOrder())
                        .build();
        part.changeTexts(textsOf(request));
        part.changeAcquire(
                request.acquireType(),
                request.price(),
                request.requiredLevel(),
                request.acquireLevel());
        part.replaceLayers(layers);
        boundsMeasurer.fillMissing(part);

        // 바로 flush 해 그림 행의 ID·생성 시각이 응답에 실리게 한다
        partRepository.saveAndFlush(part);
        log.info(
                "아바타 아이템 등록: id={}, slot={}, name={}, layers={}",
                part.getId(),
                part.getSlot(),
                part.getName(),
                layers.size());
        return AvatarPartResponse.from(part);
    }

    /** 수정 — 그림 목록은 보낸 것으로 통째로 바꾼다. 판매 상태는 바꾸지 않는다. 안 쓰게 된 그림 파일은 커밋 뒤에 지운다. */
    public AvatarPartResponse update(Long id, AvatarPartRequest request) {
        AvatarPart part = findForUpdate(id);
        AvatarPartRule.requireSameSlot(part.getSlot(), request.slot());
        AvatarPartRule.validateNumbers(
                request.price(),
                request.requiredLevel(),
                request.acquireLevel(),
                request.sortOrder());
        AvatarPartRule.requireNotFreeToPaid(
                part.getSaleStatus(), part.getAcquireType(), request.acquireType());
        List<AvatarPartLayerSpec> layers = validatedLayers(part.getSlot(), request.layers());

        if (part.getSaleStatus() == AvatarSaleStatus.ON_SALE) {
            // 판매 중인 아이템은 고친 뒤에도 판매 조건을 지켜야 한다 — 값을 바꾸기 전에 요청 값으로 본다
            AvatarPartRule.requireReadyForSale(
                    AvatarPartRule.missingForSale(
                            request.name(),
                            request.nameEn(),
                            request.acquireType(),
                            request.price(),
                            request.acquireLevel(),
                            layers));
        }

        List<String> previousUrls = part.layerImageUrls();
        part.changeTexts(textsOf(request));
        part.changeAcquire(
                request.acquireType(),
                request.price(),
                request.requiredLevel(),
                request.acquireLevel());
        if (request.sortOrder() != null) {
            part.changeSortOrder(request.sortOrder());
        }
        part.replaceLayers(layers);
        // 새로 들어오거나 주소가 바뀐 그림(범위가 비어 있는 그림)의 보이는 범위를 잰다 — 못 재도 저장은 한다
        boundsMeasurer.fillMissing(part);
        // 바로 flush 해 새 그림 행의 ID·수정 시각이 응답에 실리게 한다
        partRepository.saveAndFlush(part);

        fileCleaner.scheduleCleanup(previousUrls, part.layerImageUrls());
        log.info("아바타 아이템 수정: id={}, name={}, layers={}", id, part.getName(), layers.size());
        return AvatarPartResponse.from(part);
    }

    /** 삭제 — 준비 중인 아이템만. 한 번이라도 판매한 아이템은 지우지 않고 판매 끝으로 둔다(409). 묶음에 든 아이템도 지울 수 없다(409) */
    public void delete(Long id) {
        AvatarPart part = findForUpdate(id);
        if (part.getSaleStatus().everOnSale()) {
            throw AvatarException.of(
                    AvatarError.DELETE_NOT_DRAFT, null, "sale_status", part.getSaleStatus().name());
        }
        // 묶음에 든 부위는 지울 수 없다 — 먼저 묶음에서 뺀다(지우면 그 묶음이 든 부위를 잃는다)
        List<Long> bundleIds = bundleRepository.findBundleIdsByPartId(id);
        if (!bundleIds.isEmpty()) {
            throw AvatarException.of(
                    AvatarError.PART_IN_BUNDLE,
                    new Object[] {String.valueOf(bundleIds.size())},
                    "bundle_ids",
                    bundleIds);
        }
        List<String> previousUrls = part.layerImageUrls();
        partRepository.delete(part);
        fileCleaner.scheduleCleanup(previousUrls, List.of());
        log.info("아바타 아이템 삭제: id={}, name={}", id, part.getName());
    }

    /**
     * 판매 상태 변경 — {@code DRAFT → ON_SALE}, {@code ON_SALE ↔ ENDED} 만. 같은 상태로의 요청은 그대로 성공한다(멱등). 판매
     * 중으로 바꿀 때는 판매 조건을 본다.
     */
    public AvatarPartResponse changeStatus(Long id, AvatarPartStatusRequest request) {
        AvatarPart part = findForUpdate(id);
        AvatarSaleStatus current = part.getSaleStatus();
        AvatarSaleStatus target = request.saleStatus();
        if (current == target) {
            return AvatarPartResponse.from(part);
        }
        AvatarPartRule.requireTransition(current, target);
        if (target == AvatarSaleStatus.ON_SALE) {
            AvatarPartRule.requireReadyForSale(
                    AvatarPartRule.missingForSale(
                            part.getName(),
                            part.getNameEn(),
                            part.getAcquireType(),
                            part.getPrice(),
                            part.getAcquireLevel(),
                            specsOf(part)));
        }
        part.changeSaleStatus(target);
        partRepository.saveAndFlush(part);
        log.info("아바타 아이템 판매 상태 변경: id={}, {} -> {}", id, current, target);
        return AvatarPartResponse.from(part);
    }

    private AvatarPart find(Long id) {
        return partRepository
                .findById(id)
                .orElseThrow(() -> AvatarException.of(AvatarError.PART_NOT_FOUND));
    }

    /** 고치는 요청은 행을 잠그고 읽는다 — 겹친 요청이 서로 옛 상태로 판정하지 않게 */
    private AvatarPart findForUpdate(Long id) {
        return partRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> AvatarException.of(AvatarError.PART_NOT_FOUND));
    }

    /** 그림 주소가 이 서버의 그림 올리기 API 가 발급한 것인지 먼저 보고, 나머지 규칙을 본다 */
    private List<AvatarPartLayerSpec> validatedLayers(
            AvatarSlot slot, List<AvatarPartLayerRequest> requested) {
        List<AvatarPartLayerSpec> layers =
                requested.stream()
                        .map(
                                layer ->
                                        new AvatarPartLayerSpec(
                                                layer.gender(),
                                                layer.direction(),
                                                layer.layerPosition(),
                                                layer.imageUrl().trim()))
                        .toList();
        for (AvatarPartLayerSpec layer : layers) {
            if (!imageStorage.isOwned(layer.imageUrl())) {
                throw AvatarException.of(
                        AvatarError.LAYER_IMAGE_NOT_OWNED, null, "image_url", layer.imageUrl());
            }
        }
        AvatarPartRule.validateLayers(slot, layers);
        return layers;
    }

    private static List<AvatarPartLayerSpec> specsOf(AvatarPart part) {
        return part.getLayers().stream()
                .map(
                        layer ->
                                new AvatarPartLayerSpec(
                                        layer.getGender(),
                                        layer.getDirection(),
                                        layer.getLayerPosition(),
                                        layer.getImageUrl()))
                .toList();
    }

    private static AvatarPartTexts textsOf(AvatarPartRequest request) {
        return new AvatarPartTexts(
                request.name().trim(),
                trimToNull(request.nameEn()),
                trimToNull(request.nameAr()),
                trimToNull(request.nameJa()),
                trimToNull(request.nameZh()),
                trimToNull(request.description()),
                trimToNull(request.descriptionEn()),
                trimToNull(request.descriptionAr()),
                trimToNull(request.descriptionJa()),
                trimToNull(request.descriptionZh()));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 이름 검색어 → LIKE 패턴. 소문자로 바꾸고(대소문자 무시) {@code %}·{@code _} 를 글자 그대로 찾게 이스케이프한 뒤 양쪽에 {@code %} 를
     * 붙인다. 비었으면 null(검색 안 함).
     */
    static String likePattern(String keyword) {
        String trimmed = trimToNull(keyword);
        if (trimmed == null) {
            return null;
        }
        String escape = String.valueOf(AvatarPartRepository.LIKE_ESCAPE);
        String escaped =
                trimmed.toLowerCase(Locale.ROOT)
                        .replace(escape, escape + escape)
                        .replace("%", escape + "%")
                        .replace("_", escape + "_");
        return "%" + escaped + "%";
    }
}
