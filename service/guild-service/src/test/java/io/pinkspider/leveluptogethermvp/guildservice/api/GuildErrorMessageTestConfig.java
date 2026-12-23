package io.pinkspider.leveluptogethermvp.guildservice.api;

import java.util.Locale;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/**
 * 길드 컨트롤러 슬라이스 테스트용 오류 문구 — {@code GuildExceptionHandler} 가 요청 언어({@code Accept-Language})의 문구를
 * 내보내는 길을 확인할 때 쓴다.
 *
 * <p>실제 번들({@code app/src/main/resources/i18n/errors_*.properties})은 app 모듈에 있어 service 테스트 클래스패스에
 * 없고, {@code MessageConfig} 는 {@code @Configuration} 이라 {@code @WebMvcTest} 슬라이스에 올라오지 않는다 — 그대로 두면
 * 응답 문구가 메시지 키({@code error.guild.full}) 그대로 나온다. 그래서 같은 키의 문구를 여기에 따로 넣는다. 이 문구는 "요청 언어에 맞는 문구가
 * 나간다"만 보려는 것이고, 실제 번들의 5개 언어 문구는 app {@code GuildFullMessageTest} 가 본다.
 *
 * <p>쓰는 법: 컨트롤러 테스트에 {@code @Import({ControllerTestConfig.class,
 * GuildErrorMessageTestConfig.class})}.
 */
@TestConfiguration
public class GuildErrorMessageTestConfig {

    public static final String GUILD_FULL_KEY = "error.guild.full";

    public static final String GUILD_FULL_KO = "길드 인원이 가득 찼습니다.";
    public static final String GUILD_FULL_EN = "Guild is full.";
    public static final String GUILD_FULL_JA = "ギルドの定員に達しています。";
    public static final String GUILD_FULL_AR = "النقابة ممتلئة.";
    public static final String GUILD_FULL_ZH = "公会人数已满。";

    @Bean
    public MessageSource messageSource() {
        StaticMessageSource source = new StaticMessageSource();
        source.addMessage(GUILD_FULL_KEY, Locale.forLanguageTag("ko"), GUILD_FULL_KO);
        source.addMessage(GUILD_FULL_KEY, Locale.forLanguageTag("en"), GUILD_FULL_EN);
        source.addMessage(GUILD_FULL_KEY, Locale.forLanguageTag("ja"), GUILD_FULL_JA);
        source.addMessage(GUILD_FULL_KEY, Locale.forLanguageTag("ar"), GUILD_FULL_AR);
        source.addMessage(GUILD_FULL_KEY, Locale.forLanguageTag("zh"), GUILD_FULL_ZH);
        return source;
    }

    /**
     * 정원 초과 응답 — 400 {@code 040104}, 주어진 문구, {@code value} 없음. {@code andExpectAll(guildFull(문구))}
     * 로 쓴다.
     */
    public static ResultMatcher[] guildFull(String expectedMessage) {
        return new ResultMatcher[] {
            MockMvcResultMatchers.status().isBadRequest(),
            MockMvcResultMatchers.jsonPath("$.code").value("040104"),
            MockMvcResultMatchers.jsonPath("$.message").value(expectedMessage),
            MockMvcResultMatchers.jsonPath("$.value").doesNotExist()
        };
    }
}
