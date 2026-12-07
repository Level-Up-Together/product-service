package io.pinkspider.leveluptogethermvp.metaservice.core.config;

import io.pinkspider.global.component.metaredis.CommonCodeDataLoader;
import io.pinkspider.global.domain.dto.CommonCodeDto;
import io.pinkspider.leveluptogethermvp.metaservice.application.CommonCodeService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class CommonCodeRedisConfig {

    private final CommonCodeService commonCodeService;

    // meta service 서버에 올라갈때 redis에 등록.
    // LUT-899: 기동마다 DB 전체 목록으로 키를 통째로 덮어쓴다(TTL 없는 캐시가 아니다) — DTO 에 칸을 더해도(code_title_ja)
    // 새 서버가 뜨면 바로 새 값이 실린다. 롤링 중 옛 서버는 모르는 칸을 무시하고 읽는다(ObjectMapperUtils 가
    // FAIL_ON_UNKNOWN_PROPERTIES=false). 배포 뒤 따로 지울 필요 없음.
    @EventListener(ApplicationReadyEvent.class)
    public void initFlattenCommonCode() {
        List<CommonCodeDto> commonCodeDtoList = commonCodeService.retrieveAllCommonCode();

        CommonCodeDataLoader.createCommonCodeListInRedis(commonCodeDtoList);
    }
}
