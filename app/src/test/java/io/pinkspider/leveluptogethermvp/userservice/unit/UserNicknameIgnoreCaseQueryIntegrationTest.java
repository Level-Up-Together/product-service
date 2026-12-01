package io.pinkspider.leveluptogethermvp.userservice.unit;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-873: 닉네임 중복 검사 JPQL 검증 — 대소문자를 구분하지 않는다(kiki 가 있으면 Kiki·KIKI 도 중복).
 *
 * <p>비교가 JPQL({@code LOWER(nickname) = LOWER(:nickname)}) 안에 있어 Mockito 단위 테스트로는 검증되지 않는다. 실제 SQL
 * 실행 결과를 H2 로 확인한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "userTransactionManager")
class UserNicknameIgnoreCaseQueryIntegrationTest {

    @Autowired private UserRepository userRepository;

    private String saveUser(String nickname) {
        Users user =
                Users.builder()
                        .nickname(nickname)
                        .email("lut873-" + System.nanoTime() + "@test.com")
                        .provider("google")
                        .build();
        return userRepository.saveAndFlush(user).getId();
    }

    @Test
    @DisplayName("대소문자만 다른 닉네임은 이미 있는 닉네임으로 본다")
    void existsIgnoringCase() {
        saveUser("Lut873Kiki");

        assertThat(userRepository.existsByNicknameIgnoreCase("Lut873Kiki")).isTrue();
        assertThat(userRepository.existsByNicknameIgnoreCase("lut873kiki")).isTrue();
        assertThat(userRepository.existsByNicknameIgnoreCase("LUT873KIKI")).isTrue();
        assertThat(userRepository.existsByNicknameIgnoreCase("lut873kik")).isFalse();
    }

    @Test
    @DisplayName("자신을 뺀 검사 — 내 닉네임의 대소문자만 바꾸는 것은 중복이 아니고, 남의 닉네임과 대소문자만 다르면 중복이다")
    void existsIgnoringCaseExceptMe() {
        String me = saveUser("Lut873Rumi");
        String other = saveUser("Lut873Momo");

        assertThat(userRepository.existsByNicknameIgnoreCaseAndIdNot("lut873rumi", me)).isFalse();
        assertThat(userRepository.existsByNicknameIgnoreCaseAndIdNot("LUT873MOMO", me)).isTrue();
        assertThat(userRepository.existsByNicknameIgnoreCaseAndIdNot("lut873rumi", other)).isTrue();
    }

    @Test
    @DisplayName("한글 닉네임은 그대로 비교된다")
    void koreanNickname() {
        saveUser("엘유티팔칠삼");

        assertThat(userRepository.existsByNicknameIgnoreCase("엘유티팔칠삼")).isTrue();
        assertThat(userRepository.existsByNicknameIgnoreCase("엘유티팔칠사")).isFalse();
    }
}
