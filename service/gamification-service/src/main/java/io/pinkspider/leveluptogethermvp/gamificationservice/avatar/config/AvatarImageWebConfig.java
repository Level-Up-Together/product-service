package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.config;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageProperties;
import java.io.File;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 로컬 저장 아바타 그림 정적 서빙 (prod 외). 없으면 dev 에서 {@code /uploads/avatar/**} 가 404 → 어드민 미리보기에 그림이 안 나온다.
 */
@Slf4j
@Configuration
@Profile("!prod")
@RequiredArgsConstructor
public class AvatarImageWebConfig implements WebMvcConfigurer {
    private final AvatarImageProperties properties;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String resourceLocation = "file:" + new File(properties.getPath()).getAbsolutePath() + "/";
        String pattern = properties.getUrlPrefix() + "/**";
        log.info("아바타 그림 리소스 핸들러: {} -> {}", pattern, resourceLocation);
        registry.addResourceHandler(pattern)
                .addResourceLocations(resourceLocation)
                .setCacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable());
    }
}
