package io.pinkspider.leveluptogethermvp.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * LUT-899: 문구 번들의 언어별 키 집합이 같아야 한다. {@code errors_ar} 에 키 6개, {@code messages_ar} 에 키 1개가 빠져 아랍어
 * 사용자에게 키 이름이 그대로 보일 수 있었다({@code MessageConfig} 가 {@code useCodeAsDefaultMessage=true} 이고 다른 언어로
 * 떨어지지 않는다). 지원 언어 5개(ko·en·ja·ar + LUT-918 zh) 파일이 모두 있고, 그 밖의 언어 파일을 더해도 같은 키를 갖는지 본다.
 */
class I18nBundleKeyParityTest {

    private static final List<String> SUPPORTED = List.of("ko", "en", "ja", "ar", "zh");

    @ParameterizedTest(name = "{0}_*.properties 의 키 집합이 언어마다 같다")
    @ValueSource(strings = {"errors", "notifications", "messages"})
    @DisplayName("i18n 번들 언어별 키 집합이 같다")
    void sameKeysInEveryLocale(String bundle) throws IOException {
        Map<String, Set<String>> keysByLocale = loadKeys(bundle);
        assertThat(keysByLocale.keySet()).containsAll(SUPPORTED);

        Set<String> all = new TreeSet<>();
        keysByLocale.values().forEach(all::addAll);

        List<String> problems = new ArrayList<>();
        keysByLocale.forEach(
                (locale, keys) -> {
                    Set<String> missing = new TreeSet<>(all);
                    missing.removeAll(keys);
                    if (!missing.isEmpty()) {
                        problems.add(bundle + "_" + locale + " 에 없는 키: " + missing);
                    }
                });
        assertThat(problems).isEmpty();
    }

    private static Map<String, Set<String>> loadKeys(String bundle) throws IOException {
        Resource[] files =
                new PathMatchingResourcePatternResolver()
                        .getResources("classpath:i18n/" + bundle + "_*.properties");
        Map<String, Set<String>> result = new TreeMap<>();
        for (Resource file : files) {
            String name = file.getFilename();
            String locale =
                    name.substring(bundle.length() + 1, name.length() - ".properties".length());
            Properties properties = new Properties();
            try (InputStream in = file.getInputStream()) {
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
            result.put(locale, new TreeSet<>(properties.stringPropertyNames()));
        }
        return result;
    }
}
