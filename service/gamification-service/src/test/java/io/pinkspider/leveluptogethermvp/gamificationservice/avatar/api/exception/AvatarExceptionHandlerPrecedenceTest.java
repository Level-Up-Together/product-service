package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.global.handler.RestExceptionHandler;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api.AvatarPartAdminInternalController;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartImageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avataroutside.OutsideAvatarPackageStubController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 운영과 같은 예외 처리 순서(플랫폼 {@link RestExceptionHandler} + 아바타 어드바이스)에서 아바타 API 의 거절이 500 이 아니라 4xx 로
 * 나가는지 본다. {@code @WebMvcTest} 슬라이스에는 플랫폼 핸들러가 없어, 슬라이스 테스트만으로는 플랫폼이 먼저 500 으로 바꾸는 경우가 보이지 않는다 —
 * 그래서 둘을 함께 올린다.
 *
 * <p>대조군: 아바타 패키지 밖의 컨트롤러가 던진 같은 예외는 이 어드바이스가 받지 않는다(패키지 한정 — 다른 서비스의 응답을 바꾸지 않는다).
 */
@DisplayName("AvatarExceptionHandler 우선순위 (플랫폼 핸들러와 함께)")
class AvatarExceptionHandlerPrecedenceTest {

    private static final String BASE = "/api/internal/avatar/parts";

    private AvatarPartAdminService adminService;
    private AvatarPartImageService imageService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        adminService = mock(AvatarPartAdminService.class);
        imageService = mock(AvatarPartImageService.class);
        mockMvc =
                MockMvcBuilders.standaloneSetup(
                                new AvatarPartAdminInternalController(adminService, imageService),
                                new OutsideAvatarPackageStubController())
                        .setControllerAdvice(
                                new RestExceptionHandler(), new AvatarExceptionHandler(null))
                        .build();
    }

    @Test
    @DisplayName("아바타 거절(CustomException 하위)은 플랫폼의 500 을 앞질러 그 상태 코드로 나간다")
    void avatarExceptionKeepsItsStatus() throws Exception {
        when(adminService.get(99L)).thenThrow(AvatarException.of(AvatarError.PART_NOT_FOUND));
        when(adminService.changeStatus(any(), any()))
                .thenThrow(AvatarException.of(AvatarError.INVALID_STATUS_TRANSITION));

        mockMvc.perform(get(BASE + "/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121101"));
        mockMvc.perform(
                        put(BASE + "/1/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"sale_status\":\"DRAFT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121111"));
    }

    @Test
    @DisplayName("요청 검증·본문 형식 오류는 400 121102 (플랫폼의 000710 대신 아바타 코드)")
    void validationIs400() throws Exception {
        mockMvc.perform(
                        post(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"slot\":\"HAT\",\"layers\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
    }

    @Test
    @DisplayName("쿼리·경로 값의 형식 오류는 400 121102 — 이 어드바이스가 없으면 플랫폼이 500 000500 으로 낸다")
    void typeMismatchIs400() throws Exception {
        mockMvc.perform(get(BASE).queryParam("slot", "WING"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("slot"));
        mockMvc.perform(get(BASE + "/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
    }

    @Test
    @DisplayName("그림 파일 파트가 없으면 400 121120 — 이 어드바이스가 없으면 플랫폼이 500 으로 낸다")
    void missingFilePartIs400() throws Exception {
        mockMvc.perform(multipart(BASE + "/images"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121120"));
        // multipart 요청이 아닌 경우
        mockMvc.perform(
                        post(BASE + "/images")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121120"));
    }

    @Test
    @DisplayName("대조군 — 다른 패키지의 컨트롤러가 던진 예외는 받지 않는다(플랫폼이 예전대로 500)")
    void otherPackagesAreUntouched() throws Exception {
        mockMvc.perform(get("/stub/outside-avatar/avatar-exception"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("121101"));
        mockMvc.perform(get("/stub/outside-avatar/type-mismatch").queryParam("number", "x"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("000500"));
    }

    @Test
    @DisplayName("문구 번들이 없으면 문구 키를 그대로 낸다")
    void messageKeyWithoutBundle() throws Exception {
        when(adminService.get(99L)).thenThrow(AvatarException.of(AvatarError.PART_NOT_FOUND));

        String body =
                mockMvc.perform(get(BASE + "/99")).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("error.avatar.part.not_found");
    }
}
