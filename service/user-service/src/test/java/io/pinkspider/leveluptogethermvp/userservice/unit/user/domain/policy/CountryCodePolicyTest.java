package io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CountryCodePolicy — 닉네임 옆 국기 국가 코드 규칙 (LUT-904)")
class CountryCodePolicyTest {

    @Test
    @DisplayName("null·빈 값·공백은 '국가 없음'(null)")
    void normalize_blankIsNull() {
        assertThat(CountryCodePolicy.normalize(null)).isNull();
        assertThat(CountryCodePolicy.normalize("")).isNull();
        assertThat(CountryCodePolicy.normalize("   ")).isNull();
    }

    @Test
    @DisplayName("앞뒤 공백을 지우고 대문자로 바꾼다")
    void normalize_trimsAndUppercases() {
        assertThat(CountryCodePolicy.normalize(" kr ")).isEqualTo("KR");
        assertThat(CountryCodePolicy.normalize("Jp")).isEqualTo("JP");
        assertThat(CountryCodePolicy.normalize("SA")).isEqualTo("SA");
    }

    @Test
    @DisplayName("ISO 3166-1 alpha-2 목록에 있는 대문자 두 글자만 받는다")
    void isKnown() {
        assertThat(CountryCodePolicy.isKnown("KR")).isTrue();
        assertThat(CountryCodePolicy.isKnown("US")).isTrue();
        assertThat(CountryCodePolicy.isKnown("XX")).isFalse();
        assertThat(CountryCodePolicy.isKnown("kr")).isFalse();
        assertThat(CountryCodePolicy.isKnown("KOR")).isFalse();
        assertThat(CountryCodePolicy.isKnown(null)).isFalse();
    }

    @Test
    @DisplayName("Users: 표시를 켠 경우에만 공개 국가가 있고, 국가 없이 표시를 켤 수 없으며, 탈퇴하면 지운다")
    void usersPublicCountry() {
        Users user = Users.builder().nickname("닉").email("a@b.c").provider("google").build();
        assertThat(user.getCountryCode()).isNull();
        assertThat(user.isShowCountryFlag()).isFalse();
        assertThat(user.getPublicCountryCode()).isNull();

        user.updateCountry("KR", false);
        assertThat(user.getCountryCode()).isEqualTo("KR");
        assertThat(user.getPublicCountryCode()).isNull();

        user.updateCountry("KR", true);
        assertThat(user.getPublicCountryCode()).isEqualTo("KR");

        user.updateCountry(null, true);
        assertThat(user.isShowCountryFlag()).isFalse();
        assertThat(user.getPublicCountryCode()).isNull();

        user.updateCountry("JP", true);
        user.withdraw();
        assertThat(user.getCountryCode()).isNull();
        assertThat(user.isShowCountryFlag()).isFalse();
        assertThat(user.getPublicCountryCode()).isNull();
    }
}
