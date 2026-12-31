package io.pinkspider.leveluptogethermvp.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.NotificationType;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

/**
 * 아바타 알림 문구 — 실제 번들을 {@code MessageConfig} 와 같은 설정으로 읽어, 두 알림(구매·획득)의 제목·본문이 5개 언어 모두에 있고 이름이 채워져
 * 나가는지 본다. 문구 인자 {@code {1}}(받는 사람 유저 ID)은 이동 링크에만 쓰여 문구에 나오면 안 된다.
 *
 * <p>획득 문구는 함께 받은 다른 부위 수에 따라 달라진다 — 인자 {@code {2}}(숫자, "외 N개"를 붙일지 고른다)·{@code {3}}(문장에 찍는 글자). 레벨
 * 보상으로 여러 부위를 한 번에 받으면 알림 한 건에 "'초록 후드' 외 2개"로 나간다.
 */
class AvatarNotificationMessageTest {

    private static final String USER_ID = "user-123";

    private static ReloadableResourceBundleMessageSource messageSource() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:i18n/notifications");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(true);
        return source;
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
        "AVATAR_PART_PURCHASED, ko, 아바타 아이템 구매 완료!, '''초록 후드'' 아이템을 구매했어요. 지금 입어 보세요!'",
        "AVATAR_PART_PURCHASED, en, Avatar Item Purchased!, 'You bought the ''초록 후드'' item. Try it"
                + " on now!'",
        "AVATAR_PART_PURCHASED, ja, アバターアイテム購入完了！, 『초록 후드』アイテムを購入しました。さっそく着てみましょう！",
        "AVATAR_PART_PURCHASED, ar, تم شراء عنصر الأفاتار!, 'اشتريت عنصر ''초록 후드''. جرّبه الآن!'",
        "AVATAR_PART_PURCHASED, zh, 虚拟形象道具购买成功！, 你购买了道具“초록 후드”。快去试穿吧！",
        "AVATAR_PART_GRANTED, ko, 아바타 아이템이 도착했습니다!, '''초록 후드'' 아이템을 받았어요. 지금 입어 보세요!'",
        "AVATAR_PART_GRANTED, en, Avatar Item Received!, 'You received the ''초록 후드'' item. Try it"
                + " on now!'",
        "AVATAR_PART_GRANTED, ja, アバターアイテムが届きました！, 『초록 후드』アイテムを受け取りました。さっそく着てみましょう！",
        "AVATAR_PART_GRANTED, ar, وصل عنصر أفاتار جديد!, 'حصلت على عنصر ''초록 후드''. جرّبه الآن!'",
        "AVATAR_PART_GRANTED, zh, 收到虚拟形象道具！, 你获得了道具“초록 후드”。快去试穿吧！"
    })
    @DisplayName("제목·본문이 그 언어 번들에 있고 이름이 채워져 나간다 — 유저 ID 는 문구에 나오지 않는다")
    void titleAndMessage(NotificationType type, String language, String title, String message) {
        Locale locale = Locale.forLanguageTag(language);
        // 리스너가 넘기는 것과 같은 모양 — 구매는 둘, 획득은 넷(함께 받은 다른 부위 없음)
        Object[] args =
                type == NotificationType.AVATAR_PART_GRANTED
                        ? new Object[] {"초록 후드", USER_ID, 0, "0"}
                        : new Object[] {"초록 후드", USER_ID};

        String actualTitle = messageSource().getMessage(type.getDefaultTitle(), args, locale);
        String actualMessage = messageSource().getMessage(type.getMessageTemplate(), args, locale);

        assertThat(actualTitle).isEqualTo(title);
        assertThat(actualMessage).isEqualTo(message);
        assertThat(actualTitle + actualMessage).doesNotContain(USER_ID, "{", "notification.");
        // 같은 인자로 이동 링크를 만든다
        assertThat(type.resolveActionUrl(7L, args)).isEqualTo("/profile/user-123?tab=avatar");
    }

    @ParameterizedTest(name = "{0} 외 {1}개")
    @CsvSource({
        "ko, 1, '''초록 후드'' 외 1개 아이템을 받았어요. 지금 입어 보세요!'",
        "ko, 2, '''초록 후드'' 외 2개 아이템을 받았어요. 지금 입어 보세요!'",
        "ko, 1200, '''초록 후드'' 외 1200개 아이템을 받았어요. 지금 입어 보세요!'",
        "en, 1, 'You received the ''초록 후드'' item and 1 more. Try them on now!'",
        "en, 12, 'You received the ''초록 후드'' item and 12 more. Try them on now!'",
        "ja, 2, 『초록 후드』ほか2点のアイテムを受け取りました。さっそく着てみましょう！",
        "zh, 2, 你获得了道具“초록 후드”和另外2件道具。快去试穿吧！",
        // 아랍어는 수에 따라 낱말 꼴이 달라진다(하나·둘·3~10·11 이상). 숫자는 받은 글자 그대로 찍힌다
        "ar, 1, 'حصلت على عنصر ''초록 후드'' وعنصر آخر. جرّبها الآن!'",
        "ar, 2, 'حصلت على عنصر ''초록 후드'' وعنصرين آخرين. جرّبها الآن!'",
        "ar, 5, 'حصلت على عنصر ''초록 후드'' و5 عناصر أخرى. جرّبها الآن!'",
        "ar, 11, 'حصلت على عنصر ''초록 후드'' و11 عنصرًا آخر. جرّبها الآن!'"
    })
    @DisplayName("획득 문구 — 여러 부위를 함께 받으면 대표 이름과 나머지 개수로 한 문장이 된다(5개 언어)")
    void grantedWithOthers(String language, int otherCount, String message) {
        Locale locale = Locale.forLanguageTag(language);
        NotificationType type = NotificationType.AVATAR_PART_GRANTED;
        Object[] args = {"초록 후드", USER_ID, otherCount, String.valueOf(otherCount)};

        String actual = messageSource().getMessage(type.getMessageTemplate(), args, locale);

        assertThat(actual).isEqualTo(message);
        assertThat(actual).doesNotContain(USER_ID, "{", "notification.");
        assertThat(messageSource().getMessage(type.getDefaultTitle(), args, locale))
                .doesNotContain("{", "notification.");
        assertThat(type.resolveActionUrl(7L, args)).isEqualTo("/profile/user-123?tab=avatar");
    }
}
