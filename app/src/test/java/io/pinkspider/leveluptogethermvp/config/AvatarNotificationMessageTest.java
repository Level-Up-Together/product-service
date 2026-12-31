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
        Object[] args = {"초록 후드", USER_ID};

        String actualTitle = messageSource().getMessage(type.getDefaultTitle(), args, locale);
        String actualMessage = messageSource().getMessage(type.getMessageTemplate(), args, locale);

        assertThat(actualTitle).isEqualTo(title);
        assertThat(actualMessage).isEqualTo(message);
        assertThat(actualTitle + actualMessage).doesNotContain(USER_ID, "{", "notification.");
        // 같은 인자로 이동 링크를 만든다
        assertThat(type.resolveActionUrl(7L, args)).isEqualTo("/profile/user-123?tab=avatar");
    }
}
