package io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

@DisplayName("LUT-873: 닉네임 유니크 인덱스 위반 판별")
class NicknameUniqueIndexTest {

    @Test
    @DisplayName("원인 메시지에 닉네임 인덱스 이름이 있으면 닉네임 중복이다")
    void nicknameIndexViolation() {
        DataIntegrityViolationException e =
                new DataIntegrityViolationException(
                        "could not execute statement",
                        new RuntimeException(
                                "ERROR: duplicate key value violates unique constraint"
                                        + " \"uk_users_nickname_lower\""));

        assertThat(NicknameUniqueIndex.isViolatedBy(e)).isTrue();
    }

    @Test
    @DisplayName("다른 제약 위반은 닉네임 중복이 아니다")
    void otherConstraintViolation() {
        DataIntegrityViolationException e =
                new DataIntegrityViolationException(
                        "could not execute statement",
                        new RuntimeException(
                                "ERROR: duplicate key value violates unique constraint"
                                        + " \"users_pkey\""));

        assertThat(NicknameUniqueIndex.isViolatedBy(e)).isFalse();
    }

    @Test
    @DisplayName("원인 메시지가 없으면 닉네임 중복이 아니다")
    void noMessage() {
        DataIntegrityViolationException e =
                new DataIntegrityViolationException(null, new RuntimeException((String) null));

        assertThat(NicknameUniqueIndex.isViolatedBy(e)).isFalse();
    }
}
