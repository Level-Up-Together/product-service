package io.pinkspider.leveluptogethermvp.guildservice.application;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * LUT-969: 길드 마스터 자동 승계 설정.
 *
 * <p>배치 시각은 {@code guild.master-succession.cron}(기본 매일 10:00 KST) — 스케줄러 어노테이션이 직접 읽는다.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "guild.master-succession")
public class GuildMasterSuccessionProperties {

    /** 배치를 돌릴지 (회원 탈퇴 때의 승계는 이 값과 상관없이 늘 한다) */
    private boolean enabled = true;

    /** 마스터가 이 개월 수 동안 한 번도 출석하지 않으면 예고한다. 승계 대상자의 활동을 세는 기간이기도 하다 */
    private int inactiveMonths = 3;

    /** 예고한 뒤 이 일수가 지나도 마스터가 출석하지 않으면 넘긴다 */
    private int noticeDays = 7;
}
