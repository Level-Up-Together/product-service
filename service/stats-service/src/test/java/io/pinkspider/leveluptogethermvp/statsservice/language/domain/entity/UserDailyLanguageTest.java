package io.pinkspider.leveluptogethermvp.statsservice.language.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UserDailyLanguage 테스트 (LUT-900)")
class UserDailyLanguageTest {

    @Test
    @DisplayName("create 는 유저·날짜·언어·생성 시각을 채운다")
    void create() {
        LocalDate date = LocalDate.of(2026, 12, 3);

        UserDailyLanguage row = UserDailyLanguage.create("u1", date, "zh-TW");

        assertThat(row.getUserId()).isEqualTo("u1");
        assertThat(row.getActivityDate()).isEqualTo(date);
        assertThat(row.getLanguage()).isEqualTo("zh-TW");
        assertThat(row.getCreatedAt()).isNotNull();
        assertThat(row.getId()).isNull();
    }

    @Test
    @DisplayName("isStorableLanguage: 비어 있지 않고 10자 이하만")
    void isStorableLanguage() {
        assertThat(UserDailyLanguage.isStorableLanguage("ko")).isTrue();
        assertThat(UserDailyLanguage.isStorableLanguage("abcdefghij")).isTrue();
        assertThat(UserDailyLanguage.isStorableLanguage("abcdefghijk")).isFalse();
        assertThat(UserDailyLanguage.isStorableLanguage(" ")).isFalse();
        assertThat(UserDailyLanguage.isStorableLanguage(null)).isFalse();
    }
}
