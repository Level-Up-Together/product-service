package io.pinkspider.leveluptogethermvp.towerservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.towerservice.application.TowerFloorAdminService;
import io.pinkspider.leveluptogethermvp.towerservice.application.TowerSettingService;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerSettingException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorView;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerFloor;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerSetting;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerSettingRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 자동 착석 지정 층 설정을 실제 DB(H2)와 실제 빈으로 확인한다 — 층 ID 가 키-값 표({@code tower_setting})에 글자로 저장됐다가 다시 숫자로
 * 읽히는지, 이 값을 모르는 요청(구 어드민)이 다른 값을 저장해도 남는지, 층을 지우면 지정이 함께 지워지는지.
 *
 * <p>대부분의 테스트는 테스트 트랜잭션 안에서 돌고 끝에 되돌린다(공개 층을 실제로 커밋하지 않는다 — 다른 통합 테스트가 미션을 시작하면 그 층에 자동 착석해
 * presence(Redis)에 쓰게 된다). 테스트 트랜잭션은 서비스의 트랜잭션 선언을 가리므로, {@link #committedForReal()} 하나는 트랜잭션 없이 불러
 * 서비스가 스스로 커밋하는지(설정 서비스·층 어드민 서비스는 클래스 전체가 읽기 전용이다) 다른 트랜잭션에서 다시 읽어 확인한다 — 이 테스트는 비공개 층만 쓴다.
 *
 * <p>자동 착석 자체({@code TowerSeatService})는 presence(Redis)에 쓰므로 여기서 부르지 않는다 — 층을 고르는 판단은 단위 테스트가 본다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "towerTransactionManager")
@DisplayName("탑 자동 착석 지정 층 설정 통합 테스트")
class TowerAutoSeatFloorSettingIntegrationTest {

    @Autowired private TowerSettingService towerSettingService;
    @Autowired private TowerFloorAdminService towerFloorAdminService;
    @Autowired private TowerFloorRepository towerFloorRepository;
    @Autowired private TowerSettingRepository towerSettingRepository;

    @PersistenceContext(unitName = "tower")
    private EntityManager entityManager;

    private TowerFloor floor(int number, Integer entryLevel, boolean isPublic) {
        return towerFloorRepository.save(
                TowerFloor.builder()
                        .floorNumber(number)
                        .name(number + "층 정원")
                        .nameEn("Floor " + number)
                        .nameJa(number + "F")
                        .nameAr("F" + number)
                        .entryLevel(entryLevel)
                        .guestAllowed(false)
                        .backgroundImageUrl("https://cdn.test/tower/bg-" + number + ".jpg")
                        .floorMaskUrl("https://cdn.test/tower/mask-" + number + ".png")
                        .entryPointX(100)
                        .entryPointY(200)
                        .bgmUrl(isPublic ? "https://cdn.test/tower/bgm-" + number + ".mp3" : null)
                        .isPublic(isPublic)
                        .build());
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private static TowerSettingsRequest autoSeat(Long floorId) {
        return new TowerSettingsRequest(null, null, new TowerAutoSeatFloorRequest(floorId));
    }

    @Test
    @DisplayName("지정하면 층 ID 가 저장되고, 조회는 그 층의 번호·이름·공개 여부를 함께 준다")
    void designateAndRead() {
        assertThat(towerSettingService.getAutoSeatFloorId()).isEmpty();
        assertThat(towerSettingService.get().autoSeatFloor()).isNull();
        floor(1, null, true);
        TowerFloor second = floor(2, 5, true);
        flushAndClear();

        TowerSettingsResponse saved = towerSettingService.update(autoSeat(second.getId()));
        flushAndClear();

        TowerAutoSeatFloorView expected =
                new TowerAutoSeatFloorView(second.getId(), 2, "2층 정원", true);
        assertThat(saved.autoSeatFloor()).isEqualTo(expected);
        assertThat(towerSettingService.getAutoSeatFloorId()).contains(second.getId());
        assertThat(towerSettingService.get().autoSeatFloor()).isEqualTo(expected);
        assertThat(towerSettingRepository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .map(TowerSetting::getSettingValue)
                .contains(String.valueOf(second.getId()));
    }

    @Test
    @DisplayName("auto_seat_floor 없이 다른 값만 저장해도(구 어드민) 지정 층은 남는다 · floor_id null 은 지정을 지운다")
    void keptWhenAbsentAndClearedOnNull() {
        TowerFloor first = floor(1, null, true);
        towerSettingService.update(autoSeat(first.getId()));
        flushAndClear();

        TowerSettingsResponse other =
                towerSettingService.update(new TowerSettingsRequest(300, 40, null));
        flushAndClear();

        assertThat(other.autoSeatFloor().floorId()).isEqualTo(first.getId());
        assertThat(towerSettingService.getAutoSeatFloorId()).contains(first.getId());
        assertThat(towerSettingService.getMaxConcurrentUsers()).contains(300);
        assertThat(towerSettingService.getNpcExposurePercent()).isEqualTo(40);

        // 지정 해제 — 같은 요청의 max_concurrent_users null 은 예전 규칙대로 제한 없음, NPC 비율은 그대로
        TowerSettingsResponse cleared = towerSettingService.update(autoSeat(null));
        flushAndClear();

        assertThat(cleared.autoSeatFloor()).isNull();
        assertThat(towerSettingService.getAutoSeatFloorId()).isEmpty();
        assertThat(towerSettingRepository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .isEmpty();
        assertThat(towerSettingService.getMaxConcurrentUsers()).isEmpty();
        assertThat(towerSettingService.getNpcExposurePercent()).isEqualTo(40);

        // 지정이 없을 때 해제를 한 번 더 보내도 오류가 없다
        assertThat(towerSettingService.update(autoSeat(null)).autoSeatFloor()).isNull();
    }

    @Test
    @DisplayName("비공개 층도 지정할 수 있고 is_public=false 로 알린다 · 없는 층은 150701 이고 아무것도 저장하지 않는다")
    void privateFloorAcceptedAndMissingRejected() {
        floor(1, null, true);
        TowerFloor hidden = floor(2, null, false);
        flushAndClear();

        assertThat(towerSettingService.update(autoSeat(hidden.getId())).autoSeatFloor())
                .isEqualTo(new TowerAutoSeatFloorView(hidden.getId(), 2, "2층 정원", false));
        flushAndClear();

        long missingId = hidden.getId() + 1000;
        assertThatThrownBy(
                        () ->
                                towerSettingService.update(
                                        new TowerSettingsRequest(
                                                500, 10, new TowerAutoSeatFloorRequest(missingId))))
                .isInstanceOf(TowerSettingException.class)
                .satisfies(
                        e ->
                                assertThat(((TowerSettingException) e).getCode())
                                        .isEqualTo(
                                                TowerSettingException.AUTO_SEAT_FLOOR_NOT_FOUND));
        flushAndClear();

        assertThat(towerSettingService.getAutoSeatFloorId()).contains(hidden.getId());
        assertThat(towerSettingService.getMaxConcurrentUsers()).isEmpty();
        assertThat(towerSettingService.getNpcExposurePercent()).isEqualTo(100);
    }

    @Test
    @DisplayName("지정한 층을 지우면 삭제는 그대로 되고 지정이 함께 지워진다 · 다른 층을 지우면 지정은 남는다")
    void floorDeleteClearsDesignation() {
        TowerFloor first = floor(1, null, true);
        TowerFloor second = floor(2, null, true);
        TowerFloor third = floor(3, null, true);
        towerSettingService.update(autoSeat(second.getId()));
        flushAndClear();

        // 다른 층 삭제 — 지정은 그대로
        towerFloorAdminService.delete(third.getId());
        flushAndClear();
        assertThat(towerSettingService.getAutoSeatFloorId()).contains(second.getId());

        // 지정한 층 삭제 — 막지 않고 지정을 지운다
        towerFloorAdminService.delete(second.getId());
        flushAndClear();

        assertThat(towerFloorRepository.findById(second.getId())).isEmpty();
        assertThat(towerFloorRepository.findById(first.getId())).isPresent();
        assertThat(towerSettingService.getAutoSeatFloorId()).isEmpty();
        assertThat(towerSettingService.get().autoSeatFloor()).isNull();
    }

    @Test
    @DisplayName("지정한 층이 설정에만 남아 있으면(층이 이미 없음) 조회는 지정 없음으로 답한다")
    void staleDesignationReadsAsNone() {
        TowerFloor first = floor(1, null, true);
        towerSettingService.update(autoSeat(first.getId()));
        flushAndClear();
        // 옛 서버가 층을 지운 경우처럼 설정 행은 두고 층만 지운다
        towerFloorRepository.deleteById(first.getId());
        flushAndClear();

        assertThat(towerSettingService.getAutoSeatFloorId()).contains(first.getId());
        assertThat(towerSettingService.get().autoSeatFloor()).isNull();
    }

    @Test
    @Transactional(
            transactionManager = "towerTransactionManager",
            propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("테스트 트랜잭션 없이: 지정 저장과 층 삭제에 따른 지정 해제가 서비스의 트랜잭션으로 실제 커밋된다 (비공개 층만 사용)")
    void committedForReal() {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        TowerFloor kept = floor(9831, null, false);
        TowerFloor designated = floor(9832, null, false);
        try {
            towerSettingService.update(autoSeat(designated.getId()));
            assertThat(towerSettingService.getAutoSeatFloorId()).contains(designated.getId());
            assertThat(towerSettingService.get().autoSeatFloor())
                    .isEqualTo(
                            new TowerAutoSeatFloorView(
                                    designated.getId(), 9832, "9832층 정원", false));

            towerFloorAdminService.delete(designated.getId());

            assertThat(towerFloorRepository.findById(designated.getId())).isEmpty();
            assertThat(towerFloorRepository.findById(kept.getId())).isPresent();
            assertThat(towerSettingService.getAutoSeatFloorId()).isEmpty();
            assertThat(towerSettingRepository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                    .isEmpty();
        } finally {
            towerSettingRepository.deleteById(TowerSettingService.AUTO_SEAT_FLOOR_ID);
            towerFloorRepository.deleteAllById(List.of(kept.getId(), designated.getId()));
        }
        assertThat(towerFloorRepository.findById(kept.getId())).isEmpty();
    }
}
