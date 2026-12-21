package io.pinkspider.leveluptogethermvp.userservice.terms.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.userservice.terms.application.UserTermsService;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.policy.TermsLocalePolicy;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.request.AgreementTermsByUserRequestDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.RecentTermsResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.TermAgreementsByUserResponseDto;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/terms")
@CrossOrigin(origins = "*", maxAge = 3600)
@RequiredArgsConstructor
@Validated
public class UserTermsController {

    private final UserTermsService userTermsService;

    /**
     * 최신 게시 약관 목록 (비로그인 허용). LUT-950: 언어 = 쿼리 {@code lang}(스토어 링크용) → {@code Accept-Language} — 그
     * 언어의 제목·본문을 {@code localized_*} 에 싣는다(없으면 영어 → 한국어). {@code term_title}·{@code content} 는 한국어
     * 정본 그대로.
     */
    @GetMapping("/list")
    public ApiResult<List<RecentTermsResponseDto>> getRecentAllTerms(
            @RequestParam(value = "lang", required = false) String lang,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        List<RecentTermsResponseDto> termList =
                userTermsService.getRecentAllTerms(
                        TermsLocalePolicy.requestedLocale(lang, acceptLanguage));

        return ApiResult.<List<RecentTermsResponseDto>>builder().value(termList).build();
    }

    @GetMapping("/agreements/{userId}")
    public ApiResult<List<TermAgreementsByUserResponseDto>> getTermAgreementsByUser(
            @PathVariable("userId") String userId,
            @RequestParam(value = "lang", required = false) String lang,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {
        List<TermAgreementsByUserResponseDto> result =
                userTermsService.getTermAgreementsByUser(
                        userId, TermsLocalePolicy.requestedLocale(lang, acceptLanguage));

        return ApiResult.<List<TermAgreementsByUserResponseDto>>builder().value(result).build();
    }

    /** 사용자가 동의하지 않은 약관 목록 조회 (약관 버전 업데이트 시 새로 동의가 필요한 약관만 반환) */
    @GetMapping("/pending/{userId}")
    public ApiResult<List<TermAgreementsByUserResponseDto>> getPendingTermsByUser(
            @PathVariable("userId") String userId,
            @RequestParam(value = "lang", required = false) String lang,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {
        List<TermAgreementsByUserResponseDto> result =
                userTermsService.getPendingTermsByUser(
                        userId, TermsLocalePolicy.requestedLocale(lang, acceptLanguage));

        return ApiResult.<List<TermAgreementsByUserResponseDto>>builder().value(result).build();
    }

    @PostMapping("/agreements/{userId}")
    public ApiResult<?> agreementTermsByUser(
            @PathVariable("userId") String userId,
            @RequestBody AgreementTermsByUserRequestDto requestDto) {
        userTermsService.agreementTermsByUser(userId, requestDto);
        return ApiResult.getBase();
    }
}
