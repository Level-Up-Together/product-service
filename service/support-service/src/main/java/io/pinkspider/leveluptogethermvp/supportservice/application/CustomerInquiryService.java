package io.pinkspider.leveluptogethermvp.supportservice.application;

import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryCreateRequest;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryResponse;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryType;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryTypeOption;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryApiResponse;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryFeignClient;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryPageApiResponse;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryTypesApiResponse;
import java.util.Arrays;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class CustomerInquiryService {

    /** 비로그인 접수의 내용 최대 길이 — 웹 폼의 입력 한도와 같다. */
    static final int GUEST_CONTENT_MAX_LENGTH = 5000;

    static final int GUEST_EMAIL_MAX_LENGTH = 254;

    /** 답변을 보낼 수 있는 주소 모양만 본다 — 공백 없음, 골뱅이 하나, 도메인에 점. 실제로 받는 주소인지는 알 수 없다. */
    private static final Pattern GUEST_EMAIL =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$");

    private final AdminInquiryFeignClient adminInquiryFeignClient;
    private final UserQueryFacade userQueryFacadeService;
    private final GuestInquiryRateLimiter guestInquiryRateLimiter;

    /** 문의 등록 */
    public InquiryResponse createInquiry(String userId, InquiryCreateRequest request) {
        try {
            if (!userQueryFacadeService.userExistsById(userId)) {
                throw new CustomException("404", "error.user.not_found");
            }

            UserProfileInfo profile = userQueryFacadeService.getUserProfile(userId);
            String email = userQueryFacadeService.getUserEmail(userId);

            // QA-94: HTTP 헤더 ISO-8859-1 한계 → 한글 닉네임은 Base64(UTF-8)로 별도 전달
            String nickname = profile.nickname();
            String nicknameB64 =
                    nickname != null
                            ? java.util.Base64.getEncoder()
                                    .encodeToString(
                                            nickname.getBytes(
                                                    java.nio.charset.StandardCharsets.UTF_8))
                            : null;

            AdminInquiryApiResponse response =
                    adminInquiryFeignClient.createInquiry(
                            userId, nickname, nicknameB64, email, request);

            if (response != null && response.getValue() != null) {
                log.info("문의 등록 성공: userId={}, type={}", userId, request.getInquiryType());
                return response.getValue();
            }

            throw new CustomException("500", "error.inquiry.create_failed");
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("문의 등록 실패: userId={}", userId, e);
            throw new CustomException("500", "error.inquiry.create_failed");
        }
    }

    /**
     * 비로그인 문의 등록 — 유저 ID 없이 접수하고 답변은 {@code email} 로 보낸다(어드민 운영자가 메일로 답한다).
     *
     * <p>순서: 이메일 형식 → 내용 길이 → 접수 횟수(같은 IP·같은 이메일) → 어드민에 저장. 앞의 둘은 횟수를 쓰지 않는다. 거절은 {@link
     * GuestInquiryException}(4xx)으로, 저장 실패는 로그인 접수와 같은 500 으로 나간다.
     */
    public InquiryResponse createGuestInquiry(InquiryCreateRequest request, String clientIp) {
        String email = normalizeGuestEmail(request.getEmail());
        if (email == null) {
            throw GuestInquiryException.emailRequired();
        }
        if (request.getContent() != null
                && request.getContent().length() > GUEST_CONTENT_MAX_LENGTH) {
            throw GuestInquiryException.contentTooLong();
        }
        if (!guestInquiryRateLimiter.allow(clientIp, email)) {
            throw GuestInquiryException.rateLimited();
        }

        InquiryCreateRequest forwarded =
                InquiryCreateRequest.builder()
                        .title(request.getTitle())
                        .content(request.getContent())
                        .inquiryType(request.getInquiryType())
                        .email(email)
                        .build();
        try {
            AdminInquiryApiResponse response =
                    adminInquiryFeignClient.createInquiry(null, null, null, null, forwarded);

            if (response != null && response.getValue() != null) {
                log.info(
                        "비로그인 문의 등록 성공: id={}, type={}",
                        response.getValue().getId(),
                        request.getInquiryType());
                return response.getValue();
            }

            throw new CustomException("500", "error.inquiry.create_failed");
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("비로그인 문의 등록 실패: type={}", request.getInquiryType(), e);
            throw new CustomException("500", "error.inquiry.create_failed");
        }
    }

    /** 앞뒤 공백을 뗀 주소. 비었거나 너무 길거나 주소 모양이 아니면 null. */
    static String normalizeGuestEmail(String raw) {
        if (raw == null) {
            return null;
        }
        String email = raw.trim();
        if (email.isEmpty()
                || email.length() > GUEST_EMAIL_MAX_LENGTH
                || !GUEST_EMAIL.matcher(email).matches()) {
            return null;
        }
        return email;
    }

    /** 내 문의 목록 조회 */
    public AdminInquiryPageApiResponse.PageValue getMyInquiries(String userId, int page, int size) {
        try {
            AdminInquiryPageApiResponse response =
                    adminInquiryFeignClient.getMyInquiries(userId, page, size);

            if (response != null && response.getValue() != null) {
                log.debug(
                        "내 문의 목록 조회: userId={}, count={}",
                        userId,
                        response.getValue().getTotalElements());
                return response.getValue();
            }

            return null;
        } catch (Exception e) {
            log.error("내 문의 목록 조회 실패: userId={}", userId, e);
            throw new CustomException("500", "error.inquiry.list_failed");
        }
    }

    /** 문의 상세 조회 */
    public InquiryResponse getInquiry(Long id, String userId) {
        try {
            AdminInquiryApiResponse response = adminInquiryFeignClient.getInquiry(id, userId);

            if (response != null && response.getValue() != null) {
                log.debug("문의 상세 조회: id={}, userId={}", id, userId);
                return response.getValue();
            }

            return null;
        } catch (Exception e) {
            log.error("문의 상세 조회 실패: id={}, userId={}", id, userId, e);
            throw new CustomException("500", "error.inquiry.read_failed");
        }
    }

    /** 문의 유형 목록 조회 (enum 배열) */
    public InquiryType[] getInquiryTypes() {
        try {
            AdminInquiryTypesApiResponse response = adminInquiryFeignClient.getInquiryTypes();

            if (response != null && response.getValue() != null) {
                return response.getValue();
            }

            return InquiryType.values();
        } catch (Exception e) {
            log.error("문의 유형 조회 실패", e);
            return InquiryType.values();
        }
    }

    /** 문의 유형 옵션 목록 조회 (value, label 포함) */
    public InquiryTypeOption[] getInquiryTypeOptions() {
        return Arrays.stream(InquiryType.values())
                .map(InquiryTypeOption::from)
                .toArray(InquiryTypeOption[]::new);
    }
}
