package io.pinkspider.leveluptogethermvp.towerservice.application;

import static io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures.floor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerSettingException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerAutoSeatFloorView;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerSettingsResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerSetting;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerSettingRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("TowerSettingService (LUT-635)")
class TowerSettingServiceTest {
    @Mock private TowerSettingRepository repository;
    @Mock private TowerFloorRepository floorRepository;
    @InjectMocks private TowerSettingService service;

    private static TowerSetting row(String value) {
        return TowerSetting.builder()
                .settingKey(TowerSettingService.MAX_CONCURRENT_USERS)
                .settingValue(value)
                .build();
    }

    @Test
    @DisplayName("조회: 행 없음·숫자 아님·0 이하 → 제한 없음(null), 정상 값은 그대로")
    void get() {
        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.empty());
        assertThat(service.get().maxConcurrentUsers()).isNull();
        assertThat(service.getMaxConcurrentUsers()).isEmpty();

        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.of(row("abc")));
        assertThat(service.getMaxConcurrentUsers()).isEmpty();
        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.of(row("0")));
        assertThat(service.getMaxConcurrentUsers()).isEmpty();
        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.of(row(" 300 ")));
        assertThat(service.getMaxConcurrentUsers()).contains(300);
    }

    @Test
    @DisplayName("수정: 없으면 만들고 있으면 값을 바꾼다, null 은 행 삭제(제한 없음)")
    void update() {
        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.empty());
        TowerSettingsResponse created = service.update(new TowerSettingsRequest(500, null, null));
        ArgumentCaptor<TowerSetting> captor = ArgumentCaptor.forClass(TowerSetting.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSettingKey()).isEqualTo("max_concurrent_users");
        assertThat(captor.getValue().getSettingValue()).isEqualTo("500");
        assertThat(created.maxConcurrentUsers()).isEqualTo(500);

        TowerSetting existing = row("500");
        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.of(existing));
        assertThat(service.update(new TowerSettingsRequest(120, null, null)).maxConcurrentUsers())
                .isEqualTo(120);
        assertThat(existing.getSettingValue()).isEqualTo("120");

        assertThat(service.update(new TowerSettingsRequest(null, null, null)).maxConcurrentUsers())
                .isNull();
        verify(repository).deleteById(TowerSettingService.MAX_CONCURRENT_USERS);
        verify(repository, org.mockito.Mockito.times(2)).save(any(TowerSetting.class));
    }

    @Test
    @DisplayName("LUT-693 NPC 노출 비율: 없거나 숫자 아님·범위 밖이면 100, 저장하면 그 값 · null 은 바꾸지 않는다")
    void npcExposurePercent() {
        assertThat(service.getNpcExposurePercent()).isEqualTo(100);
        when(repository.findById(TowerSettingService.NPC_EXPOSURE_PERCENT))
                .thenReturn(Optional.of(row("abc")));
        assertThat(service.getNpcExposurePercent()).isEqualTo(100);
        when(repository.findById(TowerSettingService.NPC_EXPOSURE_PERCENT))
                .thenReturn(Optional.of(row("150")));
        assertThat(service.getNpcExposurePercent()).isEqualTo(100);
        when(repository.findById(TowerSettingService.NPC_EXPOSURE_PERCENT))
                .thenReturn(Optional.of(row("-1")));
        assertThat(service.getNpcExposurePercent()).isEqualTo(100);
        when(repository.findById(TowerSettingService.NPC_EXPOSURE_PERCENT))
                .thenReturn(Optional.of(row(" 0 ")));
        assertThat(service.getNpcExposurePercent()).isZero();
        assertThat(service.get().npcExposurePercent()).isZero();

        when(repository.findById(TowerSettingService.NPC_EXPOSURE_PERCENT))
                .thenReturn(Optional.empty());
        TowerSettingsResponse saved = service.update(new TowerSettingsRequest(null, 40, null));
        ArgumentCaptor<TowerSetting> captor = ArgumentCaptor.forClass(TowerSetting.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSettingKey()).isEqualTo("npc_exposure_percent");
        assertThat(captor.getValue().getSettingValue()).isEqualTo("40");
        assertThat(saved.npcExposurePercent()).isEqualTo(40);
        assertThat(saved.maxConcurrentUsers()).isNull();

        when(repository.findById(TowerSettingService.NPC_EXPOSURE_PERCENT))
                .thenReturn(Optional.of(row("40")));
        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.empty());
        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.empty());
        assertThat(service.update(new TowerSettingsRequest(10, null, null)).npcExposurePercent())
                .isEqualTo(40);
    }

    private static TowerSetting autoSeatRow(String value) {
        return TowerSetting.builder()
                .settingKey(TowerSettingService.AUTO_SEAT_FLOOR_ID)
                .settingValue(value)
                .build();
    }

    @Test
    @DisplayName("자동 착석 지정 층 ID: 행 없음·숫자 아님·0 이하 → 지정 없음(empty), 정상 값은 그대로")
    void autoSeatFloorId() {
        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.empty());
        assertThat(service.getAutoSeatFloorId()).isEmpty();

        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.of(autoSeatRow("1층")));
        assertThat(service.getAutoSeatFloorId()).isEmpty();
        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.of(autoSeatRow("0")));
        assertThat(service.getAutoSeatFloorId()).isEmpty();
        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.of(autoSeatRow(" 12 ")));
        assertThat(service.getAutoSeatFloorId()).contains(12L);
    }

    @Test
    @DisplayName("조회: 지정 없음 → auto_seat_floor null · 지정 층이 있으면 번호·이름·공개 여부 · 지정한 층이 지워졌으면 null")
    void getAutoSeatFloorView() {
        assertThat(service.get().autoSeatFloor()).isNull();

        // get() 은 다른 키(상한·NPC 비율)를 먼저 읽는다 — 엄격 스텁의 인자 불일치 검사에서 뺀다
        lenient()
                .when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.of(autoSeatRow("12")));
        when(floorRepository.findById(12L)).thenReturn(Optional.of(floor(12L, 3, 10, false, true)));
        assertThat(service.get().autoSeatFloor())
                .isEqualTo(new TowerAutoSeatFloorView(12L, 3, "3층", true));

        // 비공개 층 — 지정은 남아 있고 is_public 으로 알린다
        when(floorRepository.findById(12L))
                .thenReturn(Optional.of(floor(12L, 3, 10, false, false)));
        assertThat(service.get().autoSeatFloor())
                .isEqualTo(new TowerAutoSeatFloorView(12L, 3, "3층", false));

        // 지정한 층이 없다(삭제와 저장이 엇갈림 등) → 지정 없음으로 본다
        when(floorRepository.findById(12L)).thenReturn(Optional.empty());
        assertThat(service.get().autoSeatFloor()).isNull();
    }

    @Test
    @DisplayName("수정: auto_seat_floor 가 없으면 지정 층을 건드리지 않는다 — 구 어드민의 저장이 지우지 않는다")
    void updateKeepsAutoSeatFloorWhenAbsent() {
        when(repository.findById(TowerSettingService.MAX_CONCURRENT_USERS))
                .thenReturn(Optional.empty());
        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.of(autoSeatRow("12")));
        when(floorRepository.findById(12L)).thenReturn(Optional.of(floor(12L, 3, 10, false, true)));

        TowerSettingsResponse saved = service.update(new TowerSettingsRequest(300, null, null));

        assertThat(saved.autoSeatFloor()).isEqualTo(new TowerAutoSeatFloorView(12L, 3, "3층", true));
        verify(repository, never()).deleteById(TowerSettingService.AUTO_SEAT_FLOOR_ID);
        ArgumentCaptor<TowerSetting> captor = ArgumentCaptor.forClass(TowerSetting.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSettingKey()).isEqualTo("max_concurrent_users");
    }

    @Test
    @DisplayName("수정: floor_id 를 주면 층 ID 로 저장한다(비공개 층도 받는다) · 이미 있으면 값을 바꾼다")
    void updateSetsAutoSeatFloor() {
        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.empty());
        when(floorRepository.findById(12L))
                .thenReturn(Optional.of(floor(12L, 3, 10, false, false)));

        TowerSettingsResponse saved =
                service.update(
                        new TowerSettingsRequest(null, null, new TowerAutoSeatFloorRequest(12L)));

        ArgumentCaptor<TowerSetting> captor = ArgumentCaptor.forClass(TowerSetting.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSettingKey()).isEqualTo("auto_seat_floor_id");
        assertThat(captor.getValue().getSettingValue()).isEqualTo("12");
        assertThat(saved.autoSeatFloor())
                .isEqualTo(new TowerAutoSeatFloorView(12L, 3, "3층", false));

        TowerSetting existing = autoSeatRow("12");
        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.of(existing));
        when(floorRepository.findById(5L)).thenReturn(Optional.of(floor(5L, 1, null, true, true)));
        assertThat(
                        service.update(
                                        new TowerSettingsRequest(
                                                null, null, new TowerAutoSeatFloorRequest(5L)))
                                .autoSeatFloor())
                .isEqualTo(new TowerAutoSeatFloorView(5L, 1, "1층", true));
        assertThat(existing.getSettingValue()).isEqualTo("5");
    }

    @Test
    @DisplayName("수정: floor_id null 이면 지정을 지운다(사람이 가장 적은 층으로) — 층을 조회하지 않는다")
    void updateClearsAutoSeatFloor() {
        TowerSettingsResponse saved =
                service.update(
                        new TowerSettingsRequest(null, null, new TowerAutoSeatFloorRequest(null)));

        verify(repository).deleteById(TowerSettingService.AUTO_SEAT_FLOOR_ID);
        verify(floorRepository, never()).findById(any());
        assertThat(saved.autoSeatFloor()).isNull();
    }

    @Test
    @DisplayName("수정: 없는 층을 지정하면 150701 로 거절하고 다른 값도 저장하지 않는다")
    void updateRejectsMissingAutoSeatFloor() {
        when(floorRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(
                        () ->
                                service.update(
                                        new TowerSettingsRequest(
                                                300, 40, new TowerAutoSeatFloorRequest(99L))))
                .isInstanceOf(TowerSettingException.class)
                .satisfies(
                        e -> {
                            TowerSettingException ex = (TowerSettingException) e;
                            assertThat(ex.getCode()).isEqualTo("150701");
                            assertThat(ex.getStatus().value()).isEqualTo(400);
                        });
        verify(repository, never()).save(any());
        verify(repository, never()).deleteById(anyString());
    }

    @Test
    @DisplayName("층 삭제: 그 층이 지정 층이면 지정을 지운다 · 다른 층이거나 지정이 없으면 그대로")
    void clearAutoSeatFloorOf() {
        assertThat(service.clearAutoSeatFloorOf(12L)).isFalse();

        when(repository.findById(TowerSettingService.AUTO_SEAT_FLOOR_ID))
                .thenReturn(Optional.of(autoSeatRow("12")));
        assertThat(service.clearAutoSeatFloorOf(5L)).isFalse();
        verify(repository, never()).deleteById(anyString());

        assertThat(service.clearAutoSeatFloorOf(12L)).isTrue();
        verify(repository).deleteById(TowerSettingService.AUTO_SEAT_FLOOR_ID);
    }
}
