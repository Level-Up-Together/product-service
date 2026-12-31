package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse.GrantedPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPurchaseKind;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 * 아바타 구매 이력(어드민) — 구매 기록에 산 것의 이름·그 구매로 받은 부위·닉네임을 붙인다. 최신 구매가 먼저다.
 *
 * <p>통계 제외 유저의 구매도 그대로 나온다({@code excluded: true} 로 표시만 한다 — 통계의 수에서만 빠진다). 닉네임은 유저 서비스에서 한 번에 읽고,
 * 못 읽으면 null 로 둔다(목록은 그대로 응답한다). 값은 유저 서비스가 주는 그대로다 — 탈퇴한 유저는 익명으로 바뀐 닉네임, 유저 행이 없는 ID 는 유저 서비스의 기본
 * 표기로 나온다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class AvatarPurchaseHistoryService {

    private final AvatarPurchaseRepository purchaseRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final AvatarPartRepository partRepository;
    private final AvatarBundleRepository bundleRepository;
    private final AvatarStatsExcludedUsers excludedUsers;
    private final UserQueryFacade userQueryFacade;

    /**
     * 거르기는 모두 선택이다.
     *
     * @param userId 그 유저의 구매만(비었으면 전체)
     * @param partId <b>그 부위가 지급된 구매</b> — 낱개로 산 구매와 그 부위를 받은 묶음 구매
     * @param bundleId 그 묶음을 산 구매
     * @param from·to 한국 시간 날짜, 양끝 포함. 둘 다 비우면 전체 기간, 하나만 주면 400
     * @param size 기본 20·최대 100
     */
    public AvatarPurchaseHistoryPageResponse search(
            String userId,
            Long partId,
            Long bundleId,
            LocalDate from,
            LocalDate to,
            int page,
            int size) {
        AvatarStatsPeriod period = AvatarStatsPeriod.optional(from, to);
        int safeSize =
                size < 1
                        ? AvatarPartAdminService.DEFAULT_PAGE_SIZE
                        : Math.min(size, AvatarPartAdminService.MAX_PAGE_SIZE);
        Page<AvatarPurchase> found =
                purchaseRepository.searchHistory(
                        userId == null || userId.isBlank() ? null : userId.trim(),
                        partId,
                        bundleId,
                        period.utcStart(),
                        period.utcEnd(),
                        PageRequest.of(Math.max(page, 0), safeSize));
        List<AvatarPurchase> purchases = found.getContent();
        if (purchases.isEmpty()) {
            return AvatarPurchaseHistoryPageResponse.from(found, List.of());
        }

        // 구매 기록 ID → 그 구매로 받은 부위 ID
        Map<Long, List<Long>> grantedByPurchase = new HashMap<>();
        for (Object[] row :
                userAvatarPartRepository.findGrantedByPurchaseIds(
                        purchases.stream().map(AvatarPurchase::getId).toList())) {
            grantedByPurchase
                    .computeIfAbsent((Long) row[0], key -> new ArrayList<>())
                    .add((Long) row[1]);
        }
        Set<Long> partIds = new HashSet<>();
        grantedByPurchase.values().forEach(partIds::addAll);
        purchases.stream()
                .map(AvatarPurchase::getPartId)
                .filter(Objects::nonNull)
                .forEach(partIds::add);
        Map<Long, AvatarPart> parts =
                partRepository.findAllById(partIds).stream()
                        .collect(Collectors.toMap(AvatarPart::getId, Function.identity()));
        Map<Long, AvatarBundle> bundles =
                bundleRepository
                        .findAllById(
                                purchases.stream()
                                        .map(AvatarPurchase::getBundleId)
                                        .filter(Objects::nonNull)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(AvatarBundle::getId, Function.identity()));
        Map<String, UserProfileInfo> profiles =
                profilesOf(purchases.stream().map(AvatarPurchase::getUserId).distinct().toList());

        List<AvatarPurchaseHistoryResponse> content =
                purchases.stream()
                        .map(
                                purchase ->
                                        toResponse(
                                                purchase,
                                                grantedByPurchase.get(purchase.getId()),
                                                parts,
                                                bundles,
                                                profiles))
                        .toList();
        return AvatarPurchaseHistoryPageResponse.from(found, content);
    }

    /** 닉네임을 한 번에 읽는다 — 실패해도 목록은 응답한다(닉네임만 null) */
    private Map<String, UserProfileInfo> profilesOf(List<String> userIds) {
        try {
            Map<String, UserProfileInfo> profiles = userQueryFacade.getUserProfiles(userIds);
            return profiles == null ? Map.of() : profiles;
        } catch (RuntimeException e) {
            log.warn("아바타 구매 이력 — 닉네임을 읽지 못했다(닉네임 없이 응답한다): users={}", userIds.size(), e);
            return Map.of();
        }
    }

    private AvatarPurchaseHistoryResponse toResponse(
            AvatarPurchase purchase,
            List<Long> grantedPartIds,
            Map<Long, AvatarPart> parts,
            Map<Long, AvatarBundle> bundles,
            Map<String, UserProfileInfo> profiles) {
        boolean bundle = purchase.getBundleId() != null;
        // 구매 기록을 가리키는 보유 행이 없는 낱개 구매(그 칸이 생기기 전의 행)는 산 부위를 받은 부위로 본다
        List<Long> granted =
                grantedPartIds != null
                        ? grantedPartIds
                        : purchase.getPartId() == null ? List.of() : List.of(purchase.getPartId());
        UserProfileInfo profile = profiles.get(purchase.getUserId());
        return new AvatarPurchaseHistoryResponse(
                purchase.getId(),
                purchase.getUserId(),
                profile == null ? null : profile.nickname(),
                excludedUsers.contains(purchase.getUserId()),
                bundle ? AvatarPurchaseKind.BUNDLE : AvatarPurchaseKind.PART,
                purchase.getPartId(),
                purchase.getBundleId(),
                itemName(purchase, parts, bundles),
                purchase.getPrice(),
                purchase.getBlueSpent(),
                purchase.getPinkSpent(),
                granted.stream().map(partId -> grantedPart(partId, parts.get(partId))).toList(),
                purchase.getCreatedAt());
    }

    /** 산 것의 한국어 이름 — 묶음이면 묶음 이름, 낱개면 부위 이름(행을 못 찾으면 null) */
    private static String itemName(
            AvatarPurchase purchase, Map<Long, AvatarPart> parts, Map<Long, AvatarBundle> bundles) {
        if (purchase.getBundleId() != null) {
            AvatarBundle bundle = bundles.get(purchase.getBundleId());
            return bundle == null ? null : bundle.getName();
        }
        AvatarPart part = parts.get(purchase.getPartId());
        return part == null ? null : part.getName();
    }

    private static GrantedPart grantedPart(Long partId, AvatarPart part) {
        return part == null
                ? new GrantedPart(partId, null, null)
                : new GrantedPart(partId, part.getSlot(), part.getName());
    }
}
