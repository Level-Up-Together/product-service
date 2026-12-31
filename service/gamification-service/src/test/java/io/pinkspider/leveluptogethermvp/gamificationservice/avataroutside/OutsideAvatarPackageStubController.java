package io.pinkspider.leveluptogethermvp.gamificationservice.avataroutside;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 테스트 전용 — 아바타 패키지({@code …gamificationservice.avatar}) <b>밖</b>에 있는 컨트롤러. {@code
 * AvatarExceptionHandlerPrecedenceTest} 가 아바타 어드바이스가 다른 패키지의 응답을 바꾸지 않는지 보는 대조군이다. 패키지 이름이 {@code
 * avatar} 로 시작하지만 범위 판정은 점까지 붙여서({@code …avatar.}) 하므로 범위 밖이다.
 */
@RestController
public class OutsideAvatarPackageStubController {

    @GetMapping("/stub/outside-avatar/avatar-exception")
    public String avatarException() {
        throw AvatarException.of(AvatarError.PART_NOT_FOUND);
    }

    @GetMapping("/stub/outside-avatar/type-mismatch")
    public String typeMismatch(@RequestParam int number) {
        return String.valueOf(number);
    }
}
