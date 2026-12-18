package io.pinkspider.leveluptogethermvp.towerservice.application.exception;

import org.springframework.http.HttpStatus;

/** 탑 공통 설정 저장 오류(어드민 입력, 400). 코드 1507xx. */
public class TowerSettingException extends TowerException {

    /** 자동 착석 층으로 지정한 층 ID 가 없다 */
    public static final String AUTO_SEAT_FLOOR_NOT_FOUND = "150701";

    private TowerSettingException(String code, String messageKey) {
        super(code, messageKey, HttpStatus.BAD_REQUEST);
    }

    public static TowerSettingException autoSeatFloorNotFound() {
        return new TowerSettingException(
                AUTO_SEAT_FLOOR_NOT_FOUND, "error.tower.setting.auto_seat_floor_not_found");
    }
}
