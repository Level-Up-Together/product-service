package io.pinkspider.leveluptogethermvp.towerservice.application;

import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerSettingException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorView;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerFloor;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerSetting;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerSettingRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-635: 탑 공통 설정 — 저장 즉시 반영되도록 캐시 없이 읽는다.
 *
 * <ul>
 *   <li>동시 접속 상한(대기열 LUT-701 이 {@link #getMaxConcurrentUsers()} 로 판정). 값이 없으면 제한 없음.
 *   <li>LUT-693 NPC 노출 비율 0~100(A/B — {@link #getNpcExposurePercent()}). 값이 없으면 100(모두에게 보임).
 *   <li>자동 착석 지정 층({@link #getAutoSeatFloorId()} — 미션 시작으로 자동 착석할 때 {@code TowerSeatService} 가
 *       읽는다). 값은 층 번호가 아니라 층 ID(번호는 어드민이 바꿀 수 있다). 값이 없으면 지정 없음(사람이 가장 적은 층).
 * </ul>
 */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "towerTransactionManager", readOnly = true)
public class TowerSettingService {

    public static final String MAX_CONCURRENT_USERS = "max_concurrent_users";
    public static final String NPC_EXPOSURE_PERCENT = "npc_exposure_percent";
    public static final String AUTO_SEAT_FLOOR_ID = "auto_seat_floor_id";
    public static final int DEFAULT_NPC_EXPOSURE_PERCENT = 100;

    private final TowerSettingRepository towerSettingRepository;
    private final TowerFloorRepository towerFloorRepository;

    public TowerSettingsResponse get() {
        return new TowerSettingsResponse(
                getMaxConcurrentUsers().orElse(null), getNpcExposurePercent(), autoSeatFloorView());
    }

    /** 탑 전체 동시 접속 상한. 없거나 숫자가 아니면 empty(= 제한 없음). */
    public Optional<Integer> getMaxConcurrentUsers() {
        return read(MAX_CONCURRENT_USERS).filter(value -> value >= 1);
    }

    /** NPC 를 보여 줄 유저 비율(0~100). 없거나 범위 밖이면 100. */
    public int getNpcExposurePercent() {
        return read(NPC_EXPOSURE_PERCENT)
                .filter(value -> value >= 0 && value <= 100)
                .orElse(DEFAULT_NPC_EXPOSURE_PERCENT);
    }

    /**
     * 자동 착석 지정 층의 ID. 없거나 숫자가 아니면 empty(= 지정 없음). 그 층이 지금 있는지·공개인지는 보지 않는다 — 쓰는 쪽이 들어갈 수 있는 층인지
     * 확인한다.
     */
    public Optional<Long> getAutoSeatFloorId() {
        return towerSettingRepository
                .findById(AUTO_SEAT_FLOOR_ID)
                .map(TowerSetting::getSettingValue)
                .flatMap(TowerSettingService::parseLong)
                .filter(value -> value >= 1);
    }

    /**
     * 동시 접속 상한 null = 제한 없음(행 삭제). NPC 노출 비율 null = 바꾸지 않음. 자동 착석 지정 층은 {@code auto_seat_floor} 가
     * 없으면 바꾸지 않고, 있으면 그 안의 층 ID 로 바꾼다(ID 가 null 이면 지정 해제, 없는 층이면 아무것도 저장하지 않고 400).
     */
    @Transactional(transactionManager = "towerTransactionManager")
    public TowerSettingsResponse update(TowerSettingsRequest request) {
        TowerAutoSeatFloorRequest autoSeat = request.autoSeatFloor();
        // 없는 층이면 다른 값도 저장하기 전에 거절한다
        TowerFloor autoSeatFloor =
                autoSeat == null || autoSeat.floorId() == null
                        ? null
                        : towerFloorRepository
                                .findById(autoSeat.floorId())
                                .orElseThrow(TowerSettingException::autoSeatFloorNotFound);

        Integer maxUsers = request.maxConcurrentUsers();
        if (maxUsers == null) {
            towerSettingRepository.deleteById(MAX_CONCURRENT_USERS);
            log.info("탑 공통 설정: 동시 접속 상한 해제(제한 없음)");
        } else {
            write(MAX_CONCURRENT_USERS, maxUsers);
            log.info("탑 공통 설정: 동시 접속 상한={}", maxUsers);
        }
        Integer npcPercent = request.npcExposurePercent();
        if (npcPercent != null) {
            write(NPC_EXPOSURE_PERCENT, npcPercent);
            log.info("탑 공통 설정: NPC 노출 비율={}%", npcPercent);
        }
        TowerAutoSeatFloorView autoSeatView;
        if (autoSeat == null) {
            autoSeatView = autoSeatFloorView();
        } else if (autoSeatFloor == null) {
            towerSettingRepository.deleteById(AUTO_SEAT_FLOOR_ID);
            log.info("탑 공통 설정: 자동 착석 지정 층 해제(사람이 가장 적은 층)");
            autoSeatView = null;
        } else {
            write(AUTO_SEAT_FLOOR_ID, autoSeatFloor.getId());
            log.info(
                    "탑 공통 설정: 자동 착석 지정 층 id={} floor={} public={}",
                    autoSeatFloor.getId(),
                    autoSeatFloor.getFloorNumber(),
                    autoSeatFloor.isPublicFloor());
            autoSeatView = TowerAutoSeatFloorView.from(autoSeatFloor);
        }
        return new TowerSettingsResponse(
                maxUsers, npcPercent != null ? npcPercent : getNpcExposurePercent(), autoSeatView);
    }

    /**
     * 층을 지울 때 — 그 층이 자동 착석 지정 층이면 지정을 지운다(층 삭제는 막지 않는다). 층 삭제와 같은 트랜잭션에서 부른다.
     *
     * @return 지정을 지웠는가
     */
    @Transactional(transactionManager = "towerTransactionManager")
    public boolean clearAutoSeatFloorOf(Long floorId) {
        if (getAutoSeatFloorId().filter(id -> id.equals(floorId)).isEmpty()) {
            return false;
        }
        towerSettingRepository.deleteById(AUTO_SEAT_FLOOR_ID);
        log.info("탑 공통 설정: 자동 착석 지정 층 해제 — 지정한 층이 삭제됨 floorId={}", floorId);
        return true;
    }

    /** 지정 층의 번호·이름·공개 여부. 지정이 없거나 그 층이 없으면 null */
    private TowerAutoSeatFloorView autoSeatFloorView() {
        return getAutoSeatFloorId()
                .flatMap(towerFloorRepository::findById)
                .map(TowerAutoSeatFloorView::from)
                .orElse(null);
    }

    private Optional<Integer> read(String key) {
        return towerSettingRepository
                .findById(key)
                .map(TowerSetting::getSettingValue)
                .flatMap(TowerSettingService::parseInt);
    }

    private void write(String key, long value) {
        TowerSetting setting =
                towerSettingRepository
                        .findById(key)
                        .orElseGet(
                                () ->
                                        TowerSetting.builder()
                                                .settingKey(key)
                                                .settingValue(String.valueOf(value))
                                                .build());
        setting.update(String.valueOf(value));
        towerSettingRepository.save(setting);
    }

    private static Optional<Integer> parseInt(String raw) {
        try {
            return Optional.of(Integer.parseInt(raw.trim()));
        } catch (NumberFormatException | NullPointerException e) {
            log.warn("탑 공통 설정 값이 숫자가 아님: {}", raw);
            return Optional.empty();
        }
    }

    private static Optional<Long> parseLong(String raw) {
        try {
            return Optional.of(Long.parseLong(raw.trim()));
        } catch (NumberFormatException | NullPointerException e) {
            log.warn("탑 공통 설정 값이 숫자가 아님: {}", raw);
            return Optional.empty();
        }
    }
}
