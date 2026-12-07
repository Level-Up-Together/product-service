package io.pinkspider.leveluptogethermvp.towerservice.application;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerFloorException;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerNpcException;
import io.pinkspider.leveluptogethermvp.towerservice.application.image.TowerImageStorageService;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcAdminRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcAdminResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcCardDto;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcCardLinkDto;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcFormDto;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcLineDto;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcMotionDto;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcWalkDto;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerFloor;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpc;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcForm;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcFormDisplayMode;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcWalkRangeType;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerNpcFormRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerNpcRepository;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-693: 어드민 NPC CRUD (층마다 등록, 층당 인원 제한 없음 — LUT-836 에서 3명 제한을 없앴다). 저장 규칙 — 자리는 배경 그림 안(150403,
 * 못 읽으면 150109 — LUT-746 부터 이동 불가 영역에도 둘 수 있다. 유저가 걸어와 NPC 를 가리지 않게 카운터 뒤·벽 앞에 둔다) · 대사 한 문장 160자
 * 이내(LUT-751 {@link TowerNpcTextRule#fitsNpcLine}, 150404 — 예전엔 표시 폭 80). 수정은 다음 입장(스냅샷)부터 반영된다. 안
 * 쓰게 된 프로필 이미지는 커밋 뒤 지운다. LUT-733: 창 이미지·링크 — 상점 아이템은 판매 중(150405)·이벤트는 있는 것(150405), 앱 경로
 * 규칙({@link TowerNpcCardRule}, 150406), 기간 시작 ≤ 종료(150407). 안 쓰게 된 창 이미지도 지운다. LUT-760: 입력 받기
 * 설정({@code form}, NPC 당 1행) — 켜진 설정은 버튼 문구 4개 언어 필수, 이메일 받기면 동의 문구 4개 언어 필수 + 로그인 유저만 받기 강제, 공개
 * 방식을 고르면 공개 영역 마스크 필수(150408)이고 배경과 비율이 같아야 한다(150409, 못 읽으면 150109). 안 쓰게 된 공개 영역 마스크도 지운다.
 * LUT-864: 움직이는 그림({@code motion}) — 값 사이 관계({@link TowerNpcMotionRule}, 150416)와 시트가 우리 저장소
 * 파일인지(150417)를 본다. 안 쓰게 된 시트도 지운다. LUT-882: 구독자 전용({@code subscriber_only})·대체 대사({@code
 * locked_lines}, 대사와 같은 길이 규칙) — 수정 요청에 없으면 그대로. 대체 대사가 비어도 저장은 막지 않는다(입장 스냅샷이 기본 문장을 쓴다). LUT-879:
 * 걷는 동안의 그림({@code walk_motion}, {@code motion} 과 같은 검사 150416·150417)과 산책 설정({@code walk}) — 켜진
 * 설정은 범위가 MASK 면 마스크 필수·쉬는 시간 최소 ≤ 최대(150419), 마스크는 배경과 비율이 같아야 한다(150420, 못 읽으면 150109). 꺼진 설정은 값만
 * 저장한다. 둘 다 수정 요청에 없으면 그대로. 안 쓰게 된 걷는 그림 시트·산책 영역 마스크도 지운다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(transactionManager = "towerTransactionManager", readOnly = true)
public class TowerNpcAdminService {

    private final TowerFloorRepository towerFloorRepository;
    private final TowerNpcRepository towerNpcRepository;
    private final TowerNpcFormRepository towerNpcFormRepository;
    private final FloorMaskChecker floorMaskChecker;
    private final TowerStoredFileCleaner fileCleaner;
    private final GamificationQueryFacade gamificationQueryFacade;
    private final TowerImageStorageService imageStorage;

    @Value("${tower.floor.mask-check.enabled:true}")
    private boolean maskCheckEnabled = true;

    public List<TowerNpcAdminResponse> list(Long floorId) {
        findFloor(floorId);
        List<TowerNpc> npcs = towerNpcRepository.findAllByFloorIdOrderBySortOrderAscIdAsc(floorId);
        Map<Long, TowerNpcForm> forms =
                towerNpcFormRepository
                        .findAllByNpcIdIn(npcs.stream().map(TowerNpc::getId).toList())
                        .stream()
                        .collect(Collectors.toMap(TowerNpcForm::getNpcId, f -> f, (a, b) -> a));
        return npcs.stream()
                .map(npc -> TowerNpcAdminResponse.from(npc, forms.get(npc.getId())))
                .toList();
    }

    @Transactional(transactionManager = "towerTransactionManager")
    public TowerNpcAdminResponse create(Long floorId, TowerNpcAdminRequest request) {
        TowerFloor floor = findFloor(floorId);
        validate(floor, request);
        TowerNpc saved = towerNpcRepository.save(request.toEntity(floorId));
        TowerNpcForm form = null;
        if (request.form() != null) {
            form = towerNpcFormRepository.save(request.form().toEntity(saved.getId()));
        }
        log.info(
                "탑 NPC 등록: id={}, floor={}, public={}, form={}, walk={}",
                saved.getId(),
                floor.getFloorNumber(),
                saved.isPublicNpc(),
                form != null && form.isEnabled(),
                saved.isWalkEnabled());
        return TowerNpcAdminResponse.from(saved, form);
    }

    @Transactional(transactionManager = "towerTransactionManager")
    public TowerNpcAdminResponse update(Long floorId, Long npcId, TowerNpcAdminRequest request) {
        TowerFloor floor = findFloor(floorId);
        TowerNpc npc = findNpc(floorId, npcId);
        validate(floor, request);
        String previousImage = npc.getProfileImageUrl();
        String previousCardImage = cardImageOf(npc);
        String previousSheet = motionSheetOf(npc);
        String previousWalkSheet = walkSheetOf(npc);
        String previousWalkMask = walkMaskOf(npc);
        TowerNpcForm form = towerNpcFormRepository.findByNpcId(npcId).orElse(null);
        String previousMask = form != null ? form.getDisplayMaskUrl() : null;
        npc.update(request.toEntity(floorId));
        npc.updateAutoBubble(request.autoBubble(), request.bubbleIntervalSeconds());
        if (request.card() != null) {
            npc.updateCard(request.card().toEntityOrNull());
        }
        if (request.motion() != null) {
            npc.updateMotion(request.motion().toEntityOrNull());
        }
        // LUT-879: 걷는 그림·산책 설정 — 요청에 없으면(null) 그대로
        if (request.walkMotion() != null) {
            npc.updateWalkMotion(request.walkMotion().toEntityOrNull());
        }
        if (request.walk() != null) {
            npc.updateWalk(request.walk().toEntity());
        }
        // LUT-882: 구독자 전용·대체 대사 — 요청에 없으면(null) 그대로
        npc.updateSubscriberOnly(
                request.subscriberOnly(),
                request.lockedLines() != null ? request.lockedLineEntities() : null);
        if (request.form() != null) {
            TowerNpcForm source = request.form().toEntity(npcId);
            if (form == null) {
                form = towerNpcFormRepository.save(source);
            } else {
                form.update(source);
            }
        }
        String currentMask = form != null ? form.getDisplayMaskUrl() : null;
        fileCleaner.scheduleCleanup(
                TowerStoredFileCleaner.urls(
                        previousImage,
                        previousCardImage,
                        previousMask,
                        previousSheet,
                        previousWalkSheet,
                        previousWalkMask),
                TowerStoredFileCleaner.urls(
                        npc.getProfileImageUrl(),
                        cardImageOf(npc),
                        currentMask,
                        motionSheetOf(npc),
                        walkSheetOf(npc),
                        walkMaskOf(npc)));
        log.info(
                "탑 NPC 수정: id={}, floor={}, public={}, form={}, walk={}",
                npcId,
                floor.getFloorNumber(),
                npc.isPublicNpc(),
                form != null && form.isEnabled(),
                npc.isWalkEnabled());
        return TowerNpcAdminResponse.from(npc, form);
    }

    @Transactional(transactionManager = "towerTransactionManager")
    public void delete(Long floorId, Long npcId) {
        TowerNpc npc = findNpc(floorId, npcId);
        String mask =
                towerNpcFormRepository
                        .findByNpcId(npcId)
                        .map(TowerNpcForm::getDisplayMaskUrl)
                        .orElse(null);
        towerNpcRepository.delete(npc); // 설정·글은 DB ON DELETE CASCADE
        fileCleaner.scheduleCleanup(
                TowerStoredFileCleaner.urls(
                        npc.getProfileImageUrl(),
                        cardImageOf(npc),
                        mask,
                        motionSheetOf(npc),
                        walkSheetOf(npc),
                        walkMaskOf(npc)),
                Set.of());
        log.info("탑 NPC 삭제: id={}, floorId={}", npcId, floorId);
    }

    private void validate(TowerFloor floor, TowerNpcAdminRequest request) {
        validateLineLengths(request.lines());
        // LUT-882: 대체 대사도 대사와 같은 길이 규칙
        if (request.lockedLines() != null) {
            validateLineLengths(request.lockedLines());
        }
        validateSeat(floor, request.seatX(), request.seatY());
        validateCard(request.card());
        validateForm(floor, request.form());
        validateMotion(request.motion());
        validateMotion(request.walkMotion()); // LUT-879: 걷는 그림도 같은 검사
        validateWalk(floor, request.walk());
    }

    private static void validateLineLengths(List<TowerNpcLineDto> lines) {
        for (TowerNpcLineDto line : lines) {
            if (!TowerNpcTextRule.fitsNpcLine(line.text())
                    || !TowerNpcTextRule.fitsNpcLine(line.textEn())
                    || !TowerNpcTextRule.fitsNpcLine(line.textJa())
                    || !TowerNpcTextRule.fitsNpcLine(line.textZh())
                    || !TowerNpcTextRule.fitsNpcLine(line.textAr())) {
                throw TowerNpcException.lineTooLong();
            }
        }
    }

    /** LUT-864: 지우기(시트 주소 비움)는 검사하지 않는다 */
    private void validateMotion(TowerNpcMotionDto motion) {
        if (motion == null || motion.isRemoval()) {
            return;
        }
        if (!TowerNpcMotionRule.isValid(motion)) {
            throw TowerNpcException.motionInvalid();
        }
        if (!imageStorage.isOwned(motion.sheetUrl().trim())) {
            throw TowerNpcException.motionSheetNotUploaded();
        }
    }

    /**
     * LUT-760: 켜진 설정만 본다 — 버튼 문구 4개 언어, 이메일 받기면 동의 문구 4개 언어, 공개 방식(TAG·FLOAT)이면 공개 영역 마스크(배경과 같은
     * 비율). 꺼진 설정은 값만 저장한다(다시 켤 때 검사).
     */
    private void validateForm(TowerFloor floor, TowerNpcFormDto form) {
        if (form == null || !form.isEnabled()) {
            return;
        }
        if (isBlank(form.submitLabel())
                || isBlank(form.submitLabelEn())
                || isBlank(form.submitLabelJa())
                || isBlank(form.submitLabelAr())) {
            throw TowerNpcException.formInvalid();
        }
        if (form.isEmailEnabled()
                && (isBlank(form.consentText())
                        || isBlank(form.consentTextEn())
                        || isBlank(form.consentTextJa())
                        || isBlank(form.consentTextAr()))) {
            throw TowerNpcException.formInvalid();
        }
        if (form.displayModeOrNone() != TowerNpcFormDisplayMode.NONE) {
            if (isBlank(form.displayMaskUrl())) {
                throw TowerNpcException.formInvalid();
            }
            validateDisplayMask(floor, form.displayMaskUrl().trim());
        }
    }

    /** 공개 영역 마스크는 앞 가림 마스크(LUT-725)와 같은 규칙 — 배경과 비율이 같아야 한다 */
    private void validateDisplayMask(TowerFloor floor, String maskUrl) {
        if (!sameAspectAsBackground(floor, maskUrl, "공개 영역")) {
            throw TowerNpcException.formMaskAspectMismatch();
        }
    }

    /**
     * LUT-879: 켜진 산책 설정만 본다 — 범위가 MASK 면 마스크 필수, 쉬는 시간 최소 ≤ 최대(비운 값은 기본값으로 비교), 마스크는 배경과 같은 비율. 꺼진
     * 설정은 값만 저장한다(다시 켤 때 검사 — 입력 받기 설정과 같은 방식). 숫자 범위·enum 은 요청 검증이 먼저 막는다.
     */
    private void validateWalk(TowerFloor floor, TowerNpcWalkDto walk) {
        if (walk == null || !walk.enabledOrFalse()) {
            return;
        }
        if (walk.restMinSecondsOrDefault() > walk.restMaxSecondsOrDefault()) {
            throw TowerNpcException.walkInvalid();
        }
        if (walk.rangeTypeOrDefault() != TowerNpcWalkRangeType.MASK) {
            return;
        }
        String maskUrl = walk.maskUrlOrNull();
        if (maskUrl == null) {
            throw TowerNpcException.walkInvalid();
        }
        if (!sameAspectAsBackground(floor, maskUrl, "산책 영역")) {
            throw TowerNpcException.walkMaskAspectMismatch();
        }
    }

    /**
     * 마스크가 배경과 가로세로 비율이 같은가 — 못 읽으면 150109. 검사가 꺼져 있으면(local) 같다고 본다.
     *
     * @param label 로그에 남길 마스크 종류
     */
    private boolean sameAspectAsBackground(TowerFloor floor, String maskUrl, String label) {
        if (!maskCheckEnabled) {
            log.warn(
                    "탑 NPC {} 마스크 비율 검사가 꺼져 있다(tower.floor.mask-check.enabled=false): floor={}",
                    label,
                    floor.getFloorNumber());
            return true;
        }
        try {
            return floorMaskChecker.sameAspectRatio(maskUrl, floor.getBackgroundImageUrl());
        } catch (IOException | RuntimeException e) {
            log.warn(
                    "탑 NPC {} 마스크를 읽지 못함: floor={}, mask={}, error={}",
                    label,
                    floor.getFloorNumber(),
                    maskUrl,
                    e.getMessage());
            throw TowerFloorException.maskUnreadable();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** LUT-733: 창 이미지·링크 — 이미지도 링크도 없는 묶음은 저장하지 않는다(toEntityOrNull) */
    private void validateCard(TowerNpcCardDto card) {
        if (card == null) {
            return;
        }
        if (card.startsOn() != null
                && card.endsOn() != null
                && card.startsOn().isAfter(card.endsOn())) {
            throw TowerNpcException.cardPeriodInvalid();
        }
        TowerNpcCardLinkDto link = card.link();
        if (link == null || link.type() == null) {
            return;
        }
        switch (link.type()) {
            case SHOP_ITEM -> {
                Long id = requireTarget(link);
                if (!gamificationQueryFacade.findOnSaleShopItemIds(List.of(id)).contains(id)) {
                    throw TowerNpcException.cardLinkTargetMissing();
                }
            }
            case EVENT -> {
                Long id = requireTarget(link);
                if (!gamificationQueryFacade.findExistingEventIds(List.of(id)).contains(id)) {
                    throw TowerNpcException.cardLinkTargetMissing();
                }
            }
            case PATH -> {
                if (!TowerNpcCardRule.isAppPath(link.path() == null ? null : link.path().trim())) {
                    throw TowerNpcException.cardLinkInvalid();
                }
            }
            case SUBSCRIPTION -> {
                // 대상 없음 — 클라이언트가 멤버십 화면으로 보낸다
            }
        }
    }

    private static Long requireTarget(TowerNpcCardLinkDto link) {
        if (link.targetId() == null || link.targetId() <= 0) {
            throw TowerNpcException.cardLinkInvalid();
        }
        return link.targetId();
    }

    private static String cardImageOf(TowerNpc npc) {
        return npc.getCard() != null ? npc.getCard().getImageUrl() : null;
    }

    private static String motionSheetOf(TowerNpc npc) {
        return npc.getMotion() != null ? npc.getMotion().getSheetUrl() : null;
    }

    /** LUT-879 */
    private static String walkSheetOf(TowerNpc npc) {
        return npc.getWalkMotion() != null ? npc.getWalkMotion().getSheetUrl() : null;
    }

    /** LUT-879 */
    private static String walkMaskOf(TowerNpc npc) {
        return npc.getWalk() != null ? npc.getWalk().getMaskUrl() : null;
    }

    /** LUT-746: 자리는 배경 그림 안이기만 하면 된다 — 바닥 마스크(이동 가능 영역)는 보지 않는다. 음수는 요청 검증(@Min 0)이 먼저 막는다 */
    private void validateSeat(TowerFloor floor, int x, int y) {
        if (!maskCheckEnabled) {
            log.warn(
                    "탑 NPC 자리 배경 범위 검사가 꺼져 있다(tower.floor.mask-check.enabled=false): floor={}",
                    floor.getFloorNumber());
            return;
        }
        boolean inside;
        try {
            inside = floorMaskChecker.isInsideImage(floor.getBackgroundImageUrl(), x, y);
        } catch (IOException | RuntimeException e) {
            log.warn(
                    "탑 NPC 자리 검사 중 배경을 읽지 못함: floor={}, background={}, error={}",
                    floor.getFloorNumber(),
                    floor.getBackgroundImageUrl(),
                    e.getMessage());
            throw TowerFloorException.backgroundUnreadable();
        }
        if (!inside) {
            throw TowerNpcException.seatOutsideBackground();
        }
    }

    private TowerFloor findFloor(Long floorId) {
        return towerFloorRepository.findById(floorId).orElseThrow(TowerFloorException::notFound);
    }

    private TowerNpc findNpc(Long floorId, Long npcId) {
        return towerNpcRepository
                .findByIdAndFloorId(npcId, floorId)
                .orElseThrow(TowerNpcException::notFound);
    }
}
