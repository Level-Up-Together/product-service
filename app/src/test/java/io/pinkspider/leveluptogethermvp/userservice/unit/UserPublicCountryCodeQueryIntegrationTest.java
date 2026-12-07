package io.pinkspider.leveluptogethermvp.userservice.unit;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-905: 공개 국가 묶음 조회 JPQL 검증 — 국기 표시를 켜고 국가가 있는 유저만 나온다({@code Users.getPublicCountryCode()} 와 같은
 * 조건).
 *
 * <p>조건이 JPQL 안에 있어 Mockito 단위 테스트로는 검증되지 않는다. 실제 SQL 실행 결과를 H2 로 확인한다(기본 컨텍스트 그대로).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "userTransactionManager")
class UserPublicCountryCodeQueryIntegrationTest {

    @Autowired private UserRepository userRepository;

    @Autowired private UserQueryFacade userQueryFacade;

    private String saveUser(String countryCode, boolean show) {
        Users user =
                Users.builder()
                        .nickname("lut905-" + System.nanoTime())
                        .email("lut905-" + System.nanoTime() + "@test.com")
                        .provider("google")
                        .build();
        user.updateCountry(countryCode, show);
        return userRepository.saveAndFlush(user).getId();
    }

    @Test
    @DisplayName("국기를 켠 유저만 (ID, 국가) 행이 나오고, 끈 유저·국가 없는 유저·없는 ID 는 빠진다")
    void onlyPublicCountries() {
        String shown = saveUser("KR", true);
        String hidden = saveUser("JP", false);
        String noCountry = saveUser(null, false);

        List<Object[]> rows =
                userRepository.findPublicCountryCodesByIdIn(
                        List.of(shown, hidden, noCountry, "no-such-user"));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)).containsExactly(shown, "KR");
    }

    @Test
    @DisplayName("파사드 묶음 조회도 같은 결과를 맵으로 돌려준다")
    void facadeReturnsMap() {
        String shown = saveUser("SA", true);
        String hidden = saveUser("KR", false);

        Map<String, String> codes = userQueryFacade.getPublicCountryCodes(List.of(shown, hidden));

        assertThat(codes).containsExactly(Map.entry(shown, "SA"));
    }
}
