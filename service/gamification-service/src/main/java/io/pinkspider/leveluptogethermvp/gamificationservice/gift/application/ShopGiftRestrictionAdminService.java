package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionLogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestriction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftFundingRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 어드민 선물 제한 관리(내부 API, admin-service 전달은 LUT-889) — 제한 목록·수동 제한·해제·이력.
 *
 * <p>제한 규칙 자체는 {@link ShopGiftRestrictionService} 에 있고, 여기는 유저 존재 확인·닉네임·선물 관련 환불 건수를 붙여 어드민 응답을
 * 만든다. 유저 파사드를 쓰는 쪽을 따로 둔 이유는 그 클래스 주석(빈 순환) 참고.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class ShopGiftRestrictionAdminService {

    private final ShopGiftRestrictionService restrictionService;
    private final ShopGiftRestrictionRepository restrictionRepository;
    private final ShopGiftRestrictionLogRepository restrictionLogRepository;
    private final ShopGiftFundingRepository fundingRepository;
    private final UserQueryFacade userQueryFacade;

    /** 수동 제한 — 사유는 컨트롤러가 필수로 받는다. 없는 유저 121011, 이미 제한 중 121018 */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public ShopGiftRestrictionResponse restrict(String userId, String reason, Long adminId) {
        if (!userQueryFacade.userExistsById(userId)) {
            throw new ShopGiftException(ShopGiftError.USER_NOT_FOUND);
        }
        return toResponse(restrictionService.restrictByAdmin(userId, reason, adminId));
    }

    /** 해제 — 제한 중이 아니면 121017 */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public ShopGiftRestrictionResponse lift(String userId, String reason, Long adminId) {
        return toResponse(restrictionService.liftByAdmin(userId, reason, adminId));
    }

    /**
     * 제한 목록 — 제한한 시각 최신 먼저.
     *
     * @param active null 이면 제한된 적 있는 유저 전부, true 면 지금 제한 중, false 면 해제된 유저
     */
    public ShopGiftPageResponse<ShopGiftRestrictionResponse> list(
            Boolean active, int page, int size) {
        Pageable pageable =
                PageRequest.of(
                        Math.max(page, 0),
                        ShopGiftAdminService.clampSize(size),
                        Sort.by(Sort.Order.desc("restrictedAt"), Sort.Order.desc("id")));
        Page<ShopGiftRestriction> rows =
                active == null
                        ? restrictionRepository.findAll(pageable)
                        : restrictionRepository.findByActive(active, pageable);

        List<String> userIds =
                rows.getContent().stream().map(ShopGiftRestriction::getUserId).toList();
        Map<String, UserProfileInfo> profiles =
                userIds.isEmpty() ? Map.of() : userQueryFacade.getUserProfiles(userIds);
        Map<String, Long> refundCounts = refundCounts(userIds);

        List<ShopGiftRestrictionResponse> content =
                rows.getContent().stream()
                        .map(
                                r ->
                                        ShopGiftRestrictionResponse.of(
                                                r,
                                                nickname(profiles, r.getUserId()),
                                                refundCounts.getOrDefault(r.getUserId(), 0L)))
                        .toList();
        return ShopGiftPageResponse.from(rows, content);
    }

    /** 한 유저의 제한·해제 이력 — 최신 먼저 */
    public List<ShopGiftRestrictionLogResponse> logs(String userId) {
        return restrictionLogRepository.findByUserIdOrderByIdDesc(userId).stream()
                .map(ShopGiftRestrictionLogResponse::from)
                .toList();
    }

    private ShopGiftRestrictionResponse toResponse(ShopGiftRestriction restriction) {
        String userId = restriction.getUserId();
        return ShopGiftRestrictionResponse.of(
                restriction,
                userQueryFacade.findUserNickname(userId),
                restrictionService.refundCount(userId));
    }

    private Map<String, Long> refundCounts(List<String> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<String, Long> counts = new HashMap<>();
        for (Object[] row :
                fundingRepository.countGiftFundingPurchasesBySender(
                        userIds, DiamondPurchaseStatus.REFUNDED)) {
            counts.put((String) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private static String nickname(Map<String, UserProfileInfo> profiles, String userId) {
        UserProfileInfo profile = profiles.get(userId);
        return profile == null ? null : profile.nickname();
    }
}
