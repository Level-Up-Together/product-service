package io.pinkspider.leveluptogethermvp.supportservice.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.global.web.ClientIpResolver;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryCreateRequest;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryResponse;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryTypeOption;
import io.pinkspider.leveluptogethermvp.supportservice.application.CustomerInquiryService;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryPageApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/support/inquiries")
@RequiredArgsConstructor
public class CustomerInquiryController {

    private final CustomerInquiryService customerInquiryService;
    private final ClientIpResolver clientIpResolver;

    /**
     * 문의 등록 — 비로그인 허용. 계정 문제(로그인 불가·탈퇴·결제)로 문의하는 사람은 로그인하지 못하는 경우가 많다.
     *
     * <p>비로그인 접수는 본문 {@code email}(답변 받을 주소)이 필수이고, 같은 IP·같은 이메일의 접수 횟수를 제한한다. 거절은 {@code
     * GuestInquiryExceptionHandler} 가 400 {@code 000301}(이메일)·429 {@code 000302}(횟수)·400 {@code
     * 000303}(내용 길이)로 응답한다. 로그인 접수는 예전 그대로다.
     */
    @PostMapping
    public ResponseEntity<ApiResult<InquiryResponse>> createInquiry(
            @CurrentUser(required = false) String userId,
            @Valid @RequestBody InquiryCreateRequest request,
            HttpServletRequest httpRequest) {

        InquiryResponse inquiry =
                userId == null
                        ? customerInquiryService.createGuestInquiry(
                                request, clientIpResolver.resolve(httpRequest))
                        : customerInquiryService.createInquiry(userId, request);
        return ResponseEntity.ok(ApiResult.<InquiryResponse>builder().value(inquiry).build());
    }

    /** 내 문의 목록 조회 */
    @GetMapping
    public ResponseEntity<ApiResult<AdminInquiryPageApiResponse.PageValue>> getMyInquiries(
            @CurrentUser String userId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        AdminInquiryPageApiResponse.PageValue inquiries =
                customerInquiryService.getMyInquiries(userId, page, size);
        return ResponseEntity.ok(
                ApiResult.<AdminInquiryPageApiResponse.PageValue>builder()
                        .value(inquiries)
                        .build());
    }

    /** 문의 상세 조회 */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResult<InquiryResponse>> getInquiry(
            @PathVariable Long id, @CurrentUser String userId) {

        InquiryResponse inquiry = customerInquiryService.getInquiry(id, userId);
        if (inquiry == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(ApiResult.<InquiryResponse>builder().value(inquiry).build());
    }

    /** 문의 유형 목록 조회 — 비로그인 허용(비로그인 접수 폼이 쓴다) */
    @GetMapping("/types")
    public ResponseEntity<ApiResult<InquiryTypeOption[]>> getInquiryTypes() {
        InquiryTypeOption[] types = customerInquiryService.getInquiryTypeOptions();
        return ResponseEntity.ok(ApiResult.<InquiryTypeOption[]>builder().value(types).build());
    }
}
