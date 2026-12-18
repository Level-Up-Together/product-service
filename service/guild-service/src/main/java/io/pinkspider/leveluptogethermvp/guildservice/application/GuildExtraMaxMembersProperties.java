package io.pinkspider.leveluptogethermvp.guildservice.application;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * LUT-962: 길드 추가 정원 설정.
 *
 * <p>정원 = 레벨 정원(10 + (길드 레벨 - 1)) + 추가 정원. 추가 정원은 어드민이 길드마다 0 ~ {@code max} 로 정한다.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "guild.extra-max-members")
public class GuildExtraMaxMembersProperties {

    /** 길드 하나에 얹을 수 있는 추가 정원의 상한 */
    private int max = 500;
}
