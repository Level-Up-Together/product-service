package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아바타 묶음(한 벌) 어드민 — 등록·수정·삭제·판매 상태. 규칙은 {@link AvatarBundleRule}(순수 함수)이 판정하고, 여기는 읽고 저장한다. 목록·상세는
 * 캐시에 담지 않는다.
 *
 * <p>수정·삭제·판매 상태 변경은 "지금 상태"를 보고 판정하므로 그 행을 잠그고 읽는다. 든 부위의 판매 상태는 잠그지 않는다 — 묶음을 판매 중으로 바꾼 뒤에 부위의
 * 판매가 끝날 수 있고, 그때는 상점 목록과 구매가 그 묶음을 판매하지 않는다(묶음의 판매 상태 값은 그대로다).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(transactionManager = "gamificationTransactionManager")
public class AvatarBundleAdminService {

    private final AvatarBundleRepository bundleRepository;
    private final AvatarPartRepository partRepository;

    /** 목록 — 판매 상태로 거르고 이름(5개 언어, 대소문자 무시)으로 찾는다. 정렬은 정렬 순서 → ID */
    @Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
    public AvatarBundlePageResponse search(
            AvatarSaleStatus saleStatus, String keyword, int page, int size) {
        int safeSize =
                size < 1
                        ? AvatarPartAdminService.DEFAULT_PAGE_SIZE
                        : Math.min(size, AvatarPartAdminService.MAX_PAGE_SIZE);
        Page<AvatarBundle> found =
                bundleRepository.search(
                        saleStatus,
                        AvatarPartAdminService.likePattern(keyword),
                        PageRequest.of(Math.max(page, 0), safeSize));
        // 쪽에 든 묶음의 부위를 한 번에 읽는다
        Set<Long> partIds = new HashSet<>();
        found.getContent().forEach(bundle -> partIds.addAll(bundle.partIds()));
        Map<Long, AvatarPart> partsById = partsById(partIds);
        return AvatarBundlePageResponse.from(
                found,
                found.getContent().stream().map(bundle -> toResponse(bundle, partsById)).toList());
    }

    @Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
    public AvatarBundleResponse get(Long id) {
        AvatarBundle bundle =
                bundleRepository
                        .findById(id)
                        .orElseThrow(() -> AvatarException.of(AvatarError.BUNDLE_NOT_FOUND));
        return toResponse(bundle, partsById(bundle.partIds()));
    }

    /** 등록 — 판매 상태는 늘 준비 중(DRAFT)으로 시작한다 */
    public AvatarBundleResponse create(AvatarBundleRequest request) {
        Map<Long, AvatarPart> partsById = validatedParts(request.partIds());
        AvatarBundle bundle =
                AvatarBundle.draft(
                        textsOf(request),
                        request.price(),
                        request.sortOrder() == null ? 0 : request.sortOrder());
        bundle.replaceParts(request.partIds());
        // 바로 flush 해 ID·생성 시각이 응답에 실리게 한다
        bundleRepository.saveAndFlush(bundle);
        log.info(
                "아바타 묶음 등록: id={}, name={}, parts={}",
                bundle.getId(),
                bundle.getName(),
                request.partIds());
        return toResponse(bundle, partsById);
    }

    /** 수정 — 든 부위는 보낸 목록으로 통째로 바꾼다. 판매 상태는 바꾸지 않는다. 판매 중인 묶음은 고친 뒤에도 판매 조건을 지켜야 한다 */
    public AvatarBundleResponse update(Long id, AvatarBundleRequest request) {
        AvatarBundle bundle = findForUpdate(id);
        Map<Long, AvatarPart> partsById = validatedParts(request.partIds());
        if (bundle.getSaleStatus() == AvatarSaleStatus.ON_SALE) {
            // 값을 바꾸기 전에 요청 값으로 본다
            AvatarBundleRule.requireReadyForSale(
                    request.name(), request.nameEn(), request.price(), partsById.values());
        }
        bundle.change(
                textsOf(request),
                request.price(),
                request.sortOrder() == null ? bundle.getSortOrder() : request.sortOrder());
        bundle.replaceParts(request.partIds());
        bundleRepository.saveAndFlush(bundle);
        log.info("아바타 묶음 수정: id={}, name={}, parts={}", id, bundle.getName(), request.partIds());
        return toResponse(bundle, partsById);
    }

    /** 삭제 — 준비 중인 묶음만. 한 번이라도 판매한 묶음은 지우지 않고 판매 끝으로 둔다(409) */
    public void delete(Long id) {
        AvatarBundle bundle = findForUpdate(id);
        if (bundle.getSaleStatus().everOnSale()) {
            throw AvatarException.of(
                    AvatarError.BUNDLE_DELETE_NOT_DRAFT,
                    null,
                    "sale_status",
                    bundle.getSaleStatus().name());
        }
        bundleRepository.delete(bundle);
        log.info("아바타 묶음 삭제: id={}, name={}", id, bundle.getName());
    }

    /**
     * 판매 상태 변경 — {@code DRAFT → ON_SALE}, {@code ON_SALE ↔ ENDED} 만. 같은 상태로의 요청은 그대로 성공한다(멱등). 판매
     * 중으로 바꿀 때는 판매 조건을 본다.
     */
    public AvatarBundleResponse changeStatus(Long id, AvatarPartStatusRequest request) {
        AvatarBundle bundle = findForUpdate(id);
        Map<Long, AvatarPart> partsById = partsById(bundle.partIds());
        AvatarSaleStatus current = bundle.getSaleStatus();
        AvatarSaleStatus target = request.saleStatus();
        if (current == target) {
            return toResponse(bundle, partsById);
        }
        AvatarBundleRule.requireTransition(current, target);
        if (target == AvatarSaleStatus.ON_SALE) {
            AvatarBundleRule.requireReadyForSale(
                    bundle.getName(), bundle.getNameEn(), bundle.getPrice(), partsById.values());
        }
        bundle.changeSaleStatus(target);
        bundleRepository.saveAndFlush(bundle);
        log.info("아바타 묶음 판매 상태 변경: id={}, {} -> {}", id, current, target);
        return toResponse(bundle, partsById);
    }

    private AvatarBundle findForUpdate(Long id) {
        return bundleRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> AvatarException.of(AvatarError.BUNDLE_NOT_FOUND));
    }

    /** 요청의 부위를 읽어 묶음에 담을 수 있는지 검사한다 */
    private Map<Long, AvatarPart> validatedParts(List<Long> partIds) {
        Map<Long, AvatarPart> partsById = partsById(new HashSet<>(partIds));
        AvatarBundleRule.validateParts(partIds, partsById);
        return partsById;
    }

    private Map<Long, AvatarPart> partsById(Collection<Long> partIds) {
        if (partIds.isEmpty()) {
            return Map.of();
        }
        return partRepository.findAllById(partIds).stream()
                .collect(Collectors.toMap(AvatarPart::getId, Function.identity()));
    }

    private static AvatarBundleResponse toResponse(
            AvatarBundle bundle, Map<Long, AvatarPart> partsById) {
        List<AvatarPart> parts =
                bundle.partIds().stream()
                        .map(partsById::get)
                        .sorted(AvatarShopRule.PART_ORDER)
                        .toList();
        return AvatarBundleResponse.of(bundle, parts, AvatarBundleRule.partsPriceTotal(parts));
    }

    private static AvatarPartTexts textsOf(AvatarBundleRequest request) {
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
}
