package io.pinkspider.leveluptogethermvp.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.missionservice.application.MissionImageProperties;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.unit.DataSize;

/**
 * 미션 기록 사진 한도는 설정 파일 값이 클래스 기본값을 덮는다. LUT-608 이 기본값만 10MB 로 올리고 {@code application.yml} 의 5MB 를 남겨
 * 상향이 적용되지 않았다(LUT-956). 설정 파일을 직접 읽어 두 값이 같은지 고정한다.
 */
@DisplayName("미션 기록 사진 업로드 한도 설정 (LUT-956)")
class MissionImageUploadLimitConfigTest {

    private static Properties applicationYml() {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource("config/application.yml"));
        return factory.getObject();
    }

    @Test
    @DisplayName("application.yml 의 mission-image.max-size 는 MissionImageProperties 기본값(10MB)과 같다")
    void ymlMaxSizeMatchesPropertiesDefault() {
        long ymlMaxSize =
                Long.parseLong(applicationYml().getProperty("app.upload.mission-image.max-size"));

        assertThat(ymlMaxSize).isEqualTo(new MissionImageProperties().getMaxSize());
        assertThat(ymlMaxSize).isEqualTo(10L * 1024 * 1024);
    }

    @Test
    @DisplayName("multipart 파일 1장 상한은 미션 기록 사진 한도 이상이다 — 아니면 저장소 검사 전에 막힌다")
    void multipartFileLimitCoversMissionImage() {
        Properties yml = applicationYml();
        long multipartMaxFile =
                DataSize.parse(yml.getProperty("spring.servlet.multipart.max-file-size")).toBytes();
        long ymlMaxSize = Long.parseLong(yml.getProperty("app.upload.mission-image.max-size"));

        assertThat(multipartMaxFile).isGreaterThanOrEqualTo(ymlMaxSize);
    }
}
