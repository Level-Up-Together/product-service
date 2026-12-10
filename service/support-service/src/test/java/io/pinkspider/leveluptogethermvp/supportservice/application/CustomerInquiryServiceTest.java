package io.pinkspider.leveluptogethermvp.supportservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryCreateRequest;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryResponse;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryStatus;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryType;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryTypeOption;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryApiResponse;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryFeignClient;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryPageApiResponse;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryTypesApiResponse;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class CustomerInquiryServiceTest {

    @Mock private AdminInquiryFeignClient adminInquiryFeignClient;

    @Mock private UserQueryFacade userQueryFacadeService;

    @Mock private GuestInquiryRateLimiter guestInquiryRateLimiter;

    @InjectMocks private CustomerInquiryService customerInquiryService;

    private static final String TEST_USER_ID = "test-user-123";

    private UserProfileInfo createTestProfile() {
        return new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 1, null, null, null);
    }

    private static final String TEST_EMAIL = "test@example.com";

    private InquiryResponse createTestInquiryResponse(Long id) {
        return InquiryResponse.builder()
                .id(id)
                .inquiryType(InquiryType.BUG)
                .title("테스트 문의")
                .content("테스트 내용")
                .status(InquiryStatus.PENDING)
                .build();
    }

    private InquiryCreateRequest createTestRequest() {
        return InquiryCreateRequest.builder()
                .inquiryType(InquiryType.BUG)
                .title("테스트 문의")
                .content("테스트 내용")
                .build();
    }

    @Nested
    @DisplayName("createGuestInquiry — 비로그인 문의 등록")
    class CreateGuestInquiryTest {

        private static final String CLIENT_IP = "203.0.113.7";

        private InquiryCreateRequest guestRequest(String email) {
            return InquiryCreateRequest.builder()
                    .inquiryType(InquiryType.ACCOUNT)
                    .title("로그인이 안 돼요")
                    .content("구글 로그인이 계속 실패합니다.")
                    .email(email)
                    .build();
        }

        @Test
        @DisplayName("유저 ID 없이 어드민에 넘기고, 이메일은 앞뒤 공백을 떼어 본문으로 보낸다")
        void success() {
            AdminInquiryApiResponse apiResponse =
                    new AdminInquiryApiResponse("0000", "success", createTestInquiryResponse(7L));
            when(guestInquiryRateLimiter.allow(CLIENT_IP, "guest@example.com")).thenReturn(true);
            when(adminInquiryFeignClient.createInquiry(
                            isNull(),
                            isNull(),
                            isNull(),
                            isNull(),
                            any(InquiryCreateRequest.class)))
                    .thenReturn(apiResponse);

            InquiryResponse result =
                    customerInquiryService.createGuestInquiry(
                            guestRequest("  guest@example.com "), CLIENT_IP);

            assertThat(result.getId()).isEqualTo(7L);
            ArgumentCaptor<InquiryCreateRequest> captor =
                    ArgumentCaptor.forClass(InquiryCreateRequest.class);
            verify(adminInquiryFeignClient)
                    .createInquiry(isNull(), isNull(), isNull(), isNull(), captor.capture());
            assertThat(captor.getValue().getEmail()).isEqualTo("guest@example.com");
            assertThat(captor.getValue().getTitle()).isEqualTo("로그인이 안 돼요");
            assertThat(captor.getValue().getContent()).isEqualTo("구글 로그인이 계속 실패합니다.");
            assertThat(captor.getValue().getInquiryType()).isEqualTo(InquiryType.ACCOUNT);
            // 유저를 찾지 않는다
            verifyNoInteractions(userQueryFacadeService);
        }

        @ParameterizedTest(name = "이메일이 [{0}] 이면 400 000301 — 횟수를 쓰지 않고 어드민도 부르지 않는다")
        @NullSource
        @ValueSource(
                strings = {
                    "",
                    "   ",
                    "guest",
                    "guest@",
                    "@example.com",
                    "guest@example",
                    "guest@@example.com",
                    "gu est@example.com",
                    "guest@exam ple.com",
                    "guest@example..com",
                    "guest@example.com.",
                    "게스트@example.com",
                    "guest@example.com\r\nBcc: other@example.com"
                })
        void invalidEmail(String email) {
            assertThatThrownBy(
                            () ->
                                    customerInquiryService.createGuestInquiry(
                                            guestRequest(email), CLIENT_IP))
                    .isInstanceOfSatisfying(
                            GuestInquiryException.class,
                            e -> {
                                assertThat(e.getCode())
                                        .isEqualTo(GuestInquiryException.CODE_EMAIL_REQUIRED);
                                assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                            });
            verifyNoInteractions(guestInquiryRateLimiter, adminInquiryFeignClient);
        }

        @Test
        @DisplayName("이메일이 254자를 넘으면 400 000301")
        void emailTooLong() {
            String email = "a".repeat(243) + "@example.com"; // 255자
            assertThatThrownBy(
                            () ->
                                    customerInquiryService.createGuestInquiry(
                                            guestRequest(email), CLIENT_IP))
                    .isInstanceOf(GuestInquiryException.class)
                    .hasMessage(GuestInquiryException.KEY_EMAIL_REQUIRED);
        }

        @Test
        @DisplayName("내용이 5000자를 넘으면 400 000303 — 횟수를 쓰지 않는다")
        void contentTooLong() {
            InquiryCreateRequest request =
                    InquiryCreateRequest.builder()
                            .inquiryType(InquiryType.OTHER)
                            .title("제목")
                            .content("가".repeat(5001))
                            .email("guest@example.com")
                            .build();

            assertThatThrownBy(() -> customerInquiryService.createGuestInquiry(request, CLIENT_IP))
                    .isInstanceOfSatisfying(
                            GuestInquiryException.class,
                            e -> {
                                assertThat(e.getCode())
                                        .isEqualTo(GuestInquiryException.CODE_CONTENT_TOO_LONG);
                                assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                            });
            verifyNoInteractions(guestInquiryRateLimiter, adminInquiryFeignClient);
        }

        @Test
        @DisplayName("내용이 정확히 5000자면 받는다")
        void contentAtLimit() {
            InquiryCreateRequest request =
                    InquiryCreateRequest.builder()
                            .inquiryType(InquiryType.OTHER)
                            .title("제목")
                            .content("가".repeat(5000))
                            .email("guest@example.com")
                            .build();
            when(guestInquiryRateLimiter.allow(any(), any())).thenReturn(true);
            when(adminInquiryFeignClient.createInquiry(any(), any(), any(), any(), any()))
                    .thenReturn(
                            new AdminInquiryApiResponse(
                                    "0000", "success", createTestInquiryResponse(8L)));

            assertThat(customerInquiryService.createGuestInquiry(request, CLIENT_IP).getId())
                    .isEqualTo(8L);
        }

        @Test
        @DisplayName("접수 횟수를 넘으면 429 000302 — 어드민을 부르지 않는다")
        void rateLimited() {
            when(guestInquiryRateLimiter.allow(CLIENT_IP, "guest@example.com")).thenReturn(false);

            assertThatThrownBy(
                            () ->
                                    customerInquiryService.createGuestInquiry(
                                            guestRequest("guest@example.com"), CLIENT_IP))
                    .isInstanceOfSatisfying(
                            GuestInquiryException.class,
                            e -> {
                                assertThat(e.getCode())
                                        .isEqualTo(GuestInquiryException.CODE_RATE_LIMITED);
                                assertThat(e.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                            });
            verifyNoInteractions(adminInquiryFeignClient);
        }

        @Test
        @DisplayName("어드민 응답이 비면 로그인 접수와 같은 등록 실패 예외")
        void nullResponse() {
            when(guestInquiryRateLimiter.allow(any(), any())).thenReturn(true);
            when(adminInquiryFeignClient.createInquiry(any(), any(), any(), any(), any()))
                    .thenReturn(null);

            assertThatThrownBy(
                            () ->
                                    customerInquiryService.createGuestInquiry(
                                            guestRequest("guest@example.com"), CLIENT_IP))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.inquiry.create_failed");
        }

        @Test
        @DisplayName("어드민 호출이 실패하면 등록 실패 예외로 바꾼다")
        void apiException() {
            when(guestInquiryRateLimiter.allow(any(), any())).thenReturn(true);
            when(adminInquiryFeignClient.createInquiry(any(), any(), any(), any(), any()))
                    .thenThrow(new RuntimeException("API Error"));

            assertThatThrownBy(
                            () ->
                                    customerInquiryService.createGuestInquiry(
                                            guestRequest("guest@example.com"), CLIENT_IP))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.inquiry.create_failed");
        }

        @ParameterizedTest(name = "[{0}] 은 받는 주소다")
        @ValueSource(
                strings = {
                    "guest@example.com",
                    "Guest.Name+tag@sub.example.co.kr",
                    "a_b%c-d@ex-ample.io"
                })
        void validEmail(String email) {
            assertThat(CustomerInquiryService.normalizeGuestEmail(email)).isEqualTo(email);
        }
    }

    @Nested
    @DisplayName("createInquiry 테스트")
    class CreateInquiryTest {

        @Test
        @DisplayName("문의를 성공적으로 등록한다")
        void createInquiry_success() {
            // given
            UserProfileInfo profile = createTestProfile();
            InquiryCreateRequest request = createTestRequest();
            InquiryResponse inquiryResponse = createTestInquiryResponse(1L);
            AdminInquiryApiResponse apiResponse =
                    new AdminInquiryApiResponse("0000", "success", inquiryResponse);

            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(true);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(profile);
            when(userQueryFacadeService.getUserEmail(TEST_USER_ID)).thenReturn(TEST_EMAIL);
            when(adminInquiryFeignClient.createInquiry(
                            eq(TEST_USER_ID),
                            eq(profile.nickname()),
                            anyString(),
                            eq(TEST_EMAIL),
                            any(InquiryCreateRequest.class)))
                    .thenReturn(apiResponse);

            // when
            InquiryResponse result = customerInquiryService.createInquiry(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(1L);
            assertThat(result.getTitle()).isEqualTo("테스트 문의");
        }

        @Test
        @DisplayName("사용자를 찾을 수 없으면 예외 발생")
        void createInquiry_userNotFound_throwsException() {
            // given
            InquiryCreateRequest request = createTestRequest();

            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> customerInquiryService.createInquiry(TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.user.not_found");
        }

        @Test
        @DisplayName("API 응답이 null이면 예외 발생")
        void createInquiry_nullResponse_throwsException() {
            // given
            UserProfileInfo profile = createTestProfile();
            InquiryCreateRequest request = createTestRequest();

            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(true);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(profile);
            when(userQueryFacadeService.getUserEmail(TEST_USER_ID)).thenReturn(TEST_EMAIL);
            when(adminInquiryFeignClient.createInquiry(
                            anyString(), anyString(), anyString(), anyString(), any()))
                    .thenReturn(null);

            // when & then
            assertThatThrownBy(() -> customerInquiryService.createInquiry(TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.inquiry.create_failed");
        }

        @Test
        @DisplayName("API 호출 중 예외 발생 시 CustomException으로 변환")
        void createInquiry_apiException_throwsCustomException() {
            // given
            UserProfileInfo profile = createTestProfile();
            InquiryCreateRequest request = createTestRequest();

            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(true);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(profile);
            when(userQueryFacadeService.getUserEmail(TEST_USER_ID)).thenReturn(TEST_EMAIL);
            when(adminInquiryFeignClient.createInquiry(
                            anyString(), anyString(), anyString(), anyString(), any()))
                    .thenThrow(new RuntimeException("API 연결 실패"));

            // when & then
            assertThatThrownBy(() -> customerInquiryService.createInquiry(TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.inquiry.create_failed");
        }
    }

    @Nested
    @DisplayName("getMyInquiries 테스트")
    class GetMyInquiriesTest {

        @Test
        @DisplayName("내 문의 목록을 조회한다")
        void getMyInquiries_success() {
            // given
            List<InquiryResponse> content =
                    List.of(createTestInquiryResponse(1L), createTestInquiryResponse(2L));
            AdminInquiryPageApiResponse.PageValue pageValue =
                    new AdminInquiryPageApiResponse.PageValue(
                            content, 1, 10, 10, 0, true, true, false);
            AdminInquiryPageApiResponse apiResponse =
                    new AdminInquiryPageApiResponse("0000", "success", pageValue);

            when(adminInquiryFeignClient.getMyInquiries(TEST_USER_ID, 0, 10))
                    .thenReturn(apiResponse);

            // when
            AdminInquiryPageApiResponse.PageValue result =
                    customerInquiryService.getMyInquiries(TEST_USER_ID, 0, 10);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getTotalElements()).isEqualTo(10);
            assertThat(result.getContent()).hasSize(2);
        }

        @Test
        @DisplayName("API 응답이 null이면 null 반환")
        void getMyInquiries_nullResponse_returnsNull() {
            // given
            when(adminInquiryFeignClient.getMyInquiries(anyString(), anyInt(), anyInt()))
                    .thenReturn(null);

            // when
            AdminInquiryPageApiResponse.PageValue result =
                    customerInquiryService.getMyInquiries(TEST_USER_ID, 0, 10);

            // then
            assertThat(result).isNull();
        }

        @Test
        @DisplayName("API 호출 중 예외 발생 시 CustomException 발생")
        void getMyInquiries_apiException_throwsCustomException() {
            // given
            when(adminInquiryFeignClient.getMyInquiries(anyString(), anyInt(), anyInt()))
                    .thenThrow(new RuntimeException("API 연결 실패"));

            // when & then
            assertThatThrownBy(() -> customerInquiryService.getMyInquiries(TEST_USER_ID, 0, 10))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.inquiry.list_failed");
        }
    }

    @Nested
    @DisplayName("getInquiry 테스트")
    class GetInquiryTest {

        @Test
        @DisplayName("문의 상세를 조회한다")
        void getInquiry_success() {
            // given
            Long inquiryId = 1L;
            InquiryResponse inquiryResponse = createTestInquiryResponse(inquiryId);
            AdminInquiryApiResponse apiResponse =
                    new AdminInquiryApiResponse("0000", "success", inquiryResponse);

            when(adminInquiryFeignClient.getInquiry(inquiryId, TEST_USER_ID))
                    .thenReturn(apiResponse);

            // when
            InquiryResponse result = customerInquiryService.getInquiry(inquiryId, TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(inquiryId);
        }

        @Test
        @DisplayName("API 응답이 null이면 null 반환")
        void getInquiry_nullResponse_returnsNull() {
            // given
            when(adminInquiryFeignClient.getInquiry(anyLong(), anyString())).thenReturn(null);

            // when
            InquiryResponse result = customerInquiryService.getInquiry(1L, TEST_USER_ID);

            // then
            assertThat(result).isNull();
        }

        @Test
        @DisplayName("API 호출 중 예외 발생 시 CustomException 발생")
        void getInquiry_apiException_throwsCustomException() {
            // given
            when(adminInquiryFeignClient.getInquiry(anyLong(), anyString()))
                    .thenThrow(new RuntimeException("API 연결 실패"));

            // when & then
            assertThatThrownBy(() -> customerInquiryService.getInquiry(1L, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.inquiry.read_failed");
        }
    }

    @Nested
    @DisplayName("getInquiryTypes 테스트")
    class GetInquiryTypesTest {

        @Test
        @DisplayName("문의 유형 목록을 조회한다")
        void getInquiryTypes_success() {
            // given
            InquiryType[] types = InquiryType.values();
            AdminInquiryTypesApiResponse apiResponse =
                    new AdminInquiryTypesApiResponse("0000", "success", types);

            when(adminInquiryFeignClient.getInquiryTypes()).thenReturn(apiResponse);

            // when
            InquiryType[] result = customerInquiryService.getInquiryTypes();

            // then
            assertThat(result).isNotNull();
            assertThat(result.length).isEqualTo(types.length);
        }

        @Test
        @DisplayName("API 응답이 null이면 기본 enum 값 반환")
        void getInquiryTypes_nullResponse_returnsDefaultValues() {
            // given
            when(adminInquiryFeignClient.getInquiryTypes()).thenReturn(null);

            // when
            InquiryType[] result = customerInquiryService.getInquiryTypes();

            // then
            assertThat(result).isNotNull();
            assertThat(result).isEqualTo(InquiryType.values());
        }

        @Test
        @DisplayName("API 호출 중 예외 발생 시 기본 enum 값 반환")
        void getInquiryTypes_apiException_returnsDefaultValues() {
            // given
            when(adminInquiryFeignClient.getInquiryTypes())
                    .thenThrow(new RuntimeException("API 연결 실패"));

            // when
            InquiryType[] result = customerInquiryService.getInquiryTypes();

            // then
            assertThat(result).isNotNull();
            assertThat(result).isEqualTo(InquiryType.values());
        }
    }

    @Nested
    @DisplayName("getInquiryTypeOptions 테스트")
    class GetInquiryTypeOptionsTest {

        @Test
        @DisplayName("문의 유형 옵션 목록을 조회한다")
        void getInquiryTypeOptions_success() {
            // when
            InquiryTypeOption[] result = customerInquiryService.getInquiryTypeOptions();

            // then
            assertThat(result).isNotNull();
            assertThat(result.length).isEqualTo(InquiryType.values().length);

            // 각 옵션이 제대로 매핑되었는지 확인
            for (int i = 0; i < result.length; i++) {
                assertThat(result[i]).isNotNull();
            }
        }
    }
}
