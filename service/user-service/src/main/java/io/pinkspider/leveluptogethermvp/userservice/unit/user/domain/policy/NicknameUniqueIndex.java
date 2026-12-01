package io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.policy;

import org.springframework.dao.DataIntegrityViolationException;

/**
 * LUT-873: 닉네임 중복은 대소문자를 구분하지 않는다. 서비스가 먼저 검사하지만, 같은 닉네임(대소문자만 다름)으로 동시에 가입·변경하면 둘 다 검사를 통과할 수 있어
 * DB 의 부분 유니크 인덱스({@code lower(nickname)}, 탈퇴 유저 제외 — Flyway user V1_2_0_001)가 마지막에 막는다. 그 위반을 "이미
 * 사용 중인 닉네임" 오류로 바꾸려고 인덱스 이름으로 가려낸다(이메일 등 다른 제약 위반과 섞이지 않게).
 */
public final class NicknameUniqueIndex {

    public static final String NAME = "uk_users_nickname_lower";

    private NicknameUniqueIndex() {}

    public static boolean isViolatedBy(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains(NAME);
    }
}
