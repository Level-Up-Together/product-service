package io.pinkspider.leveluptogethermvp.supportservice.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.global.web.ClientIpResolver;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryCreateRequest;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryResponse;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryStatus;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryType;
import io.pinkspider.leveluptogethermvp.supportservice.api.dto.InquiryTypeOption;
import io.pinkspider.leveluptogethermvp.supportservice.application.CustomerInquiryService;
import io.pinkspider.leveluptogethermvp.supportservice.application.GuestInquiryException;
import io.pinkspider.leveluptogethermvp.supportservice.core.feignclient.AdminInquiryPageApiResponse;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@WebMvcTest(
        controllers = CustomerInquiryController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerInquiryControllerTest {

    @Autowired protected MockMvc mockMvc;

    private final LmObjectMapper objectMapper = new LmObjectMapper();

    @MockitoBean private CustomerInquiryService customerInquiryService;

    @MockitoBean private ClientIpResolver clientIpResolver;

    private static final String MOCK_USER_ID = "test-user-123";

    private InquiryResponse createMockInquiryResponse() {
        return InquiryResponse.builder()
                .id(1L)
                .inquiryType(InquiryType.BUG)
                .inquiryTypeName("버그 신고")
                .title("앱이 자꾸 튕겨요")
                .content("미션 완료 버튼을 누르면 앱이 종료됩니다.")
                .status(InquiryStatus.PENDING)
                .statusName("대기중")
                .createdAt(LocalDateTime.now())
                .modifiedAt(LocalDateTime.now())
                .replies(List.of())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/support/inquiries : 문의 등록")
    void createInquiryTest() throws Exception {
        // given
        InquiryCreateRequest request =
                InquiryCreateRequest.builder()
                        .title("앱이 자꾸 튕겨요")
                        .content("미션 완료 버튼을 누르면 앱이 종료됩니다.")
                        .inquiryType(InquiryType.BUG)
                        .build();

        when(customerInquiryService.createInquiry(anyString(), any(InquiryCreateRequest.class)))
                .thenReturn(createMockInquiryResponse());

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.post("/api/v1/support/inquiries")
                                        .with(user(MOCK_USER_ID))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "문의-01. 문의 등록",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Customer Inquiry")
                                                        .description(
                                                                "새 문의 등록. 비로그인도 접수한다 — 그때는 email(답변"
                                                                    + " 받을 주소)이 필수이고 답변은 이메일로 보낸다."
                                                                    + " 비로그인 거절: 이메일 없음·형식 오류 400"
                                                                    + " 000301, 접수 횟수 초과 429"
                                                                    + " 000302, 내용 5000자 초과 400"
                                                                    + " 000303")
                                                        .requestFields(
                                                                fieldWithPath("title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "문의 제목 (최대 200자)"),
                                                                fieldWithPath("content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 내용"),
                                                                fieldWithPath("inquiry_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "문의 유형 (ACCOUNT,"
                                                                                    + " PAYMENT,"
                                                                                    + " BUG,"
                                                                                    + " SUGGESTION,"
                                                                                    + " GUILD,"
                                                                                    + " MISSION,"
                                                                                    + " OTHER)"),
                                                                fieldWithPath("email")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description(
                                                                                "답변 받을 이메일 (최대"
                                                                                    + " 254자) —"
                                                                                    + " 비로그인 접수에서만"
                                                                                    + " 쓰고 그때는 필수."
                                                                                    + " 로그인 유저가 보내면"
                                                                                    + " 무시한다")
                                                                        .optional())
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("문의 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("문의 ID"),
                                                                fieldWithPath("value.inquiry_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형"),
                                                                fieldWithPath(
                                                                                "value.inquiry_type_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형명"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 제목"),
                                                                fieldWithPath("value.content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 내용"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 상태"),
                                                                fieldWithPath("value.status_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 상태명"),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("등록일시"),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시"),
                                                                fieldWithPath("value.replies")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("답변 목록"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/support/inquiries : 내 문의 목록 조회")
    void getMyInquiriesTest() throws Exception {
        // given
        AdminInquiryPageApiResponse.PageValue pageValue =
                new AdminInquiryPageApiResponse.PageValue(
                        List.of(createMockInquiryResponse()), 1, 1, 20, 0, true, true, false);

        when(customerInquiryService.getMyInquiries(anyString(), anyInt(), anyInt()))
                .thenReturn(pageValue);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get("/api/v1/support/inquiries")
                                        .with(user(MOCK_USER_ID))
                                        .param("page", "0")
                                        .param("size", "20"))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "문의-02. 내 문의 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Customer Inquiry")
                                                        .description("내 문의 목록 조회 (JWT 토큰 인증 필요)")
                                                        .queryParameters(
                                                                parameterWithName("page")
                                                                        .description(
                                                                                "페이지 번호 (기본값: 0)")
                                                                        .optional(),
                                                                parameterWithName("size")
                                                                        .description(
                                                                                "페이지 크기 (기본값: 20)")
                                                                        .optional())
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("페이지 정보"),
                                                                fieldWithPath("value.content")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("문의 목록"),
                                                                fieldWithPath("value.content[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("문의 ID"),
                                                                fieldWithPath(
                                                                                "value.content[].inquiry_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형"),
                                                                fieldWithPath(
                                                                                "value.content[].inquiry_type_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형명"),
                                                                fieldWithPath(
                                                                                "value.content[].title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 제목"),
                                                                fieldWithPath(
                                                                                "value.content[].content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 내용"),
                                                                fieldWithPath(
                                                                                "value.content[].status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 상태"),
                                                                fieldWithPath(
                                                                                "value.content[].status_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 상태명"),
                                                                fieldWithPath(
                                                                                "value.content[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("등록일시"),
                                                                fieldWithPath(
                                                                                "value.content[].modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시"),
                                                                fieldWithPath(
                                                                                "value.content[].replies")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("답변 목록"),
                                                                fieldWithPath("value.total_pages")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 페이지 수"),
                                                                fieldWithPath(
                                                                                "value.total_elements")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("전체 요소 수"),
                                                                fieldWithPath("value.size")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("페이지 크기"),
                                                                fieldWithPath("value.number")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("현재 페이지 번호"),
                                                                fieldWithPath("value.first")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("첫 페이지 여부"),
                                                                fieldWithPath("value.last")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("마지막 페이지 여부"),
                                                                fieldWithPath("value.empty")
                                                                        .type(JsonFieldType.BOOLEAN)
                                                                        .description("빈 페이지 여부"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/support/inquiries/{id} : 문의 상세 조회")
    void getInquiryTest() throws Exception {
        // given
        InquiryResponse response =
                InquiryResponse.builder()
                        .id(1L)
                        .inquiryType(InquiryType.BUG)
                        .inquiryTypeName("버그 신고")
                        .title("앱이 자꾸 튕겨요")
                        .content("미션 완료 버튼을 누르면 앱이 종료됩니다.")
                        .status(InquiryStatus.RESOLVED)
                        .statusName("해결됨")
                        .createdAt(LocalDateTime.now())
                        .modifiedAt(LocalDateTime.now())
                        .replies(
                                List.of(
                                        InquiryResponse.ReplyResponse.builder()
                                                .id(1L)
                                                .content(
                                                        "안녕하세요. 해당 버그를 확인하여 수정했습니다. 최신 버전으로 업데이트"
                                                                + " 부탁드립니다.")
                                                .createdAt(LocalDateTime.now())
                                                .build()))
                        .build();

        when(customerInquiryService.getInquiry(anyLong(), anyString())).thenReturn(response);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/support/inquiries/{id}", 1L)
                                        .with(user(MOCK_USER_ID)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "문의-03. 문의 상세 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Customer Inquiry")
                                                        .description("문의 상세 조회 (JWT 토큰 인증 필요)")
                                                        .pathParameters(
                                                                parameterWithName("id")
                                                                        .description("문의 ID"))
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.OBJECT)
                                                                        .description("문의 정보"),
                                                                fieldWithPath("value.id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("문의 ID"),
                                                                fieldWithPath("value.inquiry_type")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형"),
                                                                fieldWithPath(
                                                                                "value.inquiry_type_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형명"),
                                                                fieldWithPath("value.title")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 제목"),
                                                                fieldWithPath("value.content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 내용"),
                                                                fieldWithPath("value.status")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 상태"),
                                                                fieldWithPath("value.status_name")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 상태명"),
                                                                fieldWithPath("value.created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("등록일시"),
                                                                fieldWithPath("value.modified_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("수정일시"),
                                                                fieldWithPath("value.replies")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("답변 목록"),
                                                                fieldWithPath("value.replies[].id")
                                                                        .type(JsonFieldType.NUMBER)
                                                                        .description("답변 ID"),
                                                                fieldWithPath(
                                                                                "value.replies[].content")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("답변 내용"),
                                                                fieldWithPath(
                                                                                "value.replies[].created_at")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("답변 등록일시"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("GET /api/v1/support/inquiries/{id} : 문의 상세 조회 - 존재하지 않는 문의")
    void getInquiryNotFoundTest() throws Exception {
        // given
        when(customerInquiryService.getInquiry(anyLong(), anyString())).thenReturn(null);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/support/inquiries/{id}", 999L)
                                .with(user(MOCK_USER_ID)));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    @DisplayName("GET /api/v1/support/inquiries/types : 문의 유형 목록 조회")
    void getInquiryTypesTest() throws Exception {
        // given
        InquiryTypeOption[] typeOptions =
                Arrays.stream(InquiryType.values())
                        .map(InquiryTypeOption::from)
                        .toArray(InquiryTypeOption[]::new);

        when(customerInquiryService.getInquiryTypeOptions()).thenReturn(typeOptions);

        // when
        ResultActions resultActions =
                mockMvc.perform(
                                RestDocumentationRequestBuilders.get(
                                                "/api/v1/support/inquiries/types")
                                        .with(user(MOCK_USER_ID)))
                        .andDo(
                                MockMvcRestDocumentationWrapper.document(
                                        "문의-04. 문의 유형 목록 조회",
                                        preprocessRequest(prettyPrint()),
                                        preprocessResponse(prettyPrint()),
                                        resource(
                                                ResourceSnippetParameters.builder()
                                                        .tag("Customer Inquiry")
                                                        .description("문의 유형 목록 조회")
                                                        .responseFields(
                                                                fieldWithPath("code")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 코드"),
                                                                fieldWithPath("message")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("응답 메시지"),
                                                                fieldWithPath("value")
                                                                        .type(JsonFieldType.ARRAY)
                                                                        .description("문의 유형 목록"),
                                                                fieldWithPath("value[].value")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형 코드"),
                                                                fieldWithPath("value[].label")
                                                                        .type(JsonFieldType.STRING)
                                                                        .description("문의 유형 라벨"))
                                                        .build())));

        // then
        resultActions.andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/support/inquiries : 비로그인은 이메일과 함께 접수한다")
    void createGuestInquiryTest() throws Exception {
        InquiryCreateRequest request =
                InquiryCreateRequest.builder()
                        .title("로그인이 안 돼요")
                        .content("구글 로그인이 계속 실패합니다.")
                        .inquiryType(InquiryType.ACCOUNT)
                        .email("guest@example.com")
                        .build();
        when(clientIpResolver.resolve(any())).thenReturn("203.0.113.7");
        when(customerInquiryService.createGuestInquiry(
                        any(InquiryCreateRequest.class), eq("203.0.113.7")))
                .thenReturn(createMockInquiryResponse());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/support/inquiries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value.id").value(1));

        ArgumentCaptor<InquiryCreateRequest> captor =
                ArgumentCaptor.forClass(InquiryCreateRequest.class);
        verify(customerInquiryService).createGuestInquiry(captor.capture(), eq("203.0.113.7"));
        assertThat(captor.getValue().getEmail()).isEqualTo("guest@example.com");
        // 로그인 접수 경로는 타지 않는다
        verify(customerInquiryService, never()).createInquiry(any(), any());
    }

    @Test
    @DisplayName("POST /api/v1/support/inquiries : 로그인 유저는 이메일을 보내도 로그인 접수 경로를 탄다")
    void createInquiry_loggedInWithEmail_usesLoggedInPath() throws Exception {
        InquiryCreateRequest request =
                InquiryCreateRequest.builder()
                        .title("앱이 자꾸 튕겨요")
                        .content("내용")
                        .inquiryType(InquiryType.BUG)
                        .email("other@example.com")
                        .build();
        when(customerInquiryService.createInquiry(anyString(), any(InquiryCreateRequest.class)))
                .thenReturn(createMockInquiryResponse());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/support/inquiries")
                                .with(user(MOCK_USER_ID))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(MockMvcResultMatchers.status().isOk());

        verify(customerInquiryService).createInquiry(eq(MOCK_USER_ID), any());
        verify(customerInquiryService, never()).createGuestInquiry(any(), any());
    }

    @Test
    @DisplayName("비로그인 접수에 이메일이 없으면 400 000301")
    void createGuestInquiry_emailRequired() throws Exception {
        when(customerInquiryService.createGuestInquiry(any(), any()))
                .thenThrow(GuestInquiryException.emailRequired());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/support/inquiries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"제목\",\"content\":\"내용\","
                                                + "\"inquiry_type\":\"ACCOUNT\"}"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.code")
                                .value(GuestInquiryException.CODE_EMAIL_REQUIRED))
                .andExpect(MockMvcResultMatchers.jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("비로그인 접수 횟수를 넘으면 429 000302")
    void createGuestInquiry_rateLimited() throws Exception {
        when(customerInquiryService.createGuestInquiry(any(), any()))
                .thenThrow(GuestInquiryException.rateLimited());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/support/inquiries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"제목\",\"content\":\"내용\","
                                                + "\"inquiry_type\":\"ACCOUNT\","
                                                + "\"email\":\"guest@example.com\"}"))
                .andExpect(MockMvcResultMatchers.status().isTooManyRequests())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.code")
                                .value(GuestInquiryException.CODE_RATE_LIMITED));
    }

    @Test
    @DisplayName("비로그인 접수 내용이 너무 길면 400 000303")
    void createGuestInquiry_contentTooLong() throws Exception {
        when(customerInquiryService.createGuestInquiry(any(), any()))
                .thenThrow(GuestInquiryException.contentTooLong());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/support/inquiries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"제목\",\"content\":\"내용\","
                                                + "\"inquiry_type\":\"ACCOUNT\","
                                                + "\"email\":\"guest@example.com\"}"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.code")
                                .value(GuestInquiryException.CODE_CONTENT_TOO_LONG));
    }

    @Test
    @DisplayName("이메일이 254자를 넘으면 서비스까지 가지 않고 400")
    void createInquiry_emailTooLong_rejectedByValidation() throws Exception {
        String email = "a".repeat(243) + "@example.com"; // 255자

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post("/api/v1/support/inquiries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"제목\",\"content\":\"내용\","
                                                + "\"inquiry_type\":\"ACCOUNT\",\"email\":\""
                                                + email
                                                + "\"}"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());

        verify(customerInquiryService, never()).createGuestInquiry(any(), any());
    }

    @Test
    @DisplayName("GET /api/v1/support/inquiries/types : 비로그인도 문의 유형을 받는다")
    void getInquiryTypes_withoutLogin() throws Exception {
        when(customerInquiryService.getInquiryTypeOptions())
                .thenReturn(new InquiryTypeOption[] {InquiryTypeOption.from(InquiryType.ACCOUNT)});

        mockMvc.perform(RestDocumentationRequestBuilders.get("/api/v1/support/inquiries/types"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.value[0].value").value("ACCOUNT"));
    }
}
