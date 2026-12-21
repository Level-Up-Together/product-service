package io.pinkspider.leveluptogethermvp.userservice.terms.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.RecentTermsResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.TermAgreementsByUserResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.TermsRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TermsServiceTest {

    @Mock private TermsRepository termsRepository;

    @InjectMocks private TermsService termsService;

    private static final String TEST_USER_ID = "test-user-123";

    // Object[] 형태로 RecentTerms 데이터 생성
    // 컬럼 순서: term_id(0), term_title(1), code(2), type(3), is_required(4), version_id(5),
    // version(6), created_at(7), content(8)
    private Object[] createRawRecentTerms(Long termId, String termTitle, boolean isRequired) {
        return new Object[] {
            termId, // term_id
            termTitle, // term_title
            "TERMS_001", // code
            "REQUIRED", // type
            isRequired, // is_required
            1L, // version_id
            "1.0", // version
            "2024-01-01", // created_at
            "약관 내용" // content
        };
    }

    // Object[] 형태로 TermAgreement 데이터 생성
    // 컬럼 순서: term_id(0), term_title(1), is_required(2), latest_version_id(3), version(4),
    // is_agreed(5), agreed_at(6)
    private Object[] createRawTermAgreement(Long termId, String termTitle, boolean isAgreed) {
        return new Object[] {
            termId, // term_id
            termTitle, // term_title
            true, // is_required
            1L, // latest_version_id
            "1.0", // version
            isAgreed, // is_agreed
            isAgreed ? "2024-01-01" : null // agreed_at
        };
    }

    // Helper method to create List<Object[]>
    private List<Object[]> createObjectArrayList(Object[]... arrays) {
        List<Object[]> result = new ArrayList<>();
        for (Object[] array : arrays) {
            result.add(array);
        }
        return result;
    }

    @Nested
    @DisplayName("getRecentAllTerms 테스트")
    class GetRecentAllTermsTest {

        @Test
        @DisplayName("최근 약관 목록을 조회한다")
        void getRecentAllTerms_success() {
            // given
            Object[] term1 = createRawRecentTerms(1L, "이용약관", true);
            Object[] term2 = createRawRecentTerms(2L, "개인정보처리방침", true);

            doReturn(createObjectArrayList(term1, term2))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            // when
            List<RecentTermsResponseDto> result = termsService.getRecentAllTerms();

            // then
            assertThat(result).hasSize(2);
            assertThat(result.get(0).getTermId()).isEqualTo("1");
            assertThat(result.get(0).getTermTitle()).isEqualTo("이용약관");
            assertThat(result.get(1).getTermId()).isEqualTo("2");
            assertThat(result.get(1).getTermTitle()).isEqualTo("개인정보처리방침");
            verify(termsRepository).getRecentAllTermsRaw();
        }

        @Test
        @DisplayName("약관이 없으면 빈 목록을 반환한다")
        void getRecentAllTerms_empty() {
            // given
            when(termsRepository.getRecentAllTermsRaw()).thenReturn(Collections.emptyList());

            // when
            List<RecentTermsResponseDto> result = termsService.getRecentAllTerms();

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getTermAgreementsByUser 테스트")
    class GetTermAgreementsByUserTest {

        @Test
        @DisplayName("사용자별 약관 동의 내역을 조회한다")
        void getTermAgreementsByUser_success() {
            // given
            Object[] agreement = createRawTermAgreement(1L, "이용약관", true);

            doReturn(createObjectArrayList(agreement))
                    .when(termsRepository)
                    .getTermAgreementsByUserRaw(TEST_USER_ID);

            // when
            List<TermAgreementsByUserResponseDto> result =
                    termsService.getTermAgreementsByUser(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTermId()).isEqualTo("1");
            assertThat(result.get(0).getTermTitle()).isEqualTo("이용약관");
            assertThat(result.get(0).getIsAgreed()).isTrue();
        }
    }

    @Nested
    @DisplayName("getPendingTermsByUser 테스트")
    class GetPendingTermsByUserTest {

        @Test
        @DisplayName("사용자가 동의하지 않은 약관 목록을 조회한다")
        void getPendingTermsByUser_success() {
            // given
            Object[] pendingTerm = createRawTermAgreement(1L, "이용약관", false);

            doReturn(createObjectArrayList(pendingTerm))
                    .when(termsRepository)
                    .getPendingTermsByUserRaw(TEST_USER_ID);

            // when
            List<TermAgreementsByUserResponseDto> result =
                    termsService.getPendingTermsByUser(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTermId()).isEqualTo("1");
            assertThat(result.get(0).getIsAgreed()).isFalse();
        }

        @Test
        @DisplayName("동의하지 않은 약관이 없으면 빈 목록을 반환한다")
        void getPendingTermsByUser_empty() {
            // given
            when(termsRepository.getPendingTermsByUserRaw(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            List<TermAgreementsByUserResponseDto> result =
                    termsService.getPendingTermsByUser(TEST_USER_ID);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("DTO 매핑 엣지 케이스 테스트")
    class DtoMappingEdgeCasesTest {

        @Test
        @DisplayName("null 값이 포함된 데이터도 정상적으로 매핑된다")
        void mapToDto_withNullValues() {
            // given
            Object[] termWithNulls =
                    new Object[] {
                        1L, // term_id
                        "약관", // term_title
                        "CODE_001", // code
                        "REQUIRED", // type
                        true, // is_required
                        1L, // version_id
                        "1.0", // version
                        null, // created_at (null)
                        null // content (null)
                    };

            doReturn(createObjectArrayList(termWithNulls))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            // when
            List<RecentTermsResponseDto> result = termsService.getRecentAllTerms();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTermId()).isEqualTo("1");
            assertThat(result.get(0).getCreatedAt()).isNull();
            assertThat(result.get(0).getContent()).isNull();
        }

        @Test
        @DisplayName("Boolean null 값은 false로 매핑된다")
        void mapToDto_nullBoolean_becomeFalse() {
            // given
            Object[] termWithNullBoolean =
                    new Object[] {
                        1L, // term_id
                        "약관", // term_title
                        "CODE_001", // code
                        "REQUIRED", // type
                        null, // is_required (null)
                        1L, // version_id
                        "1.0", // version
                        "2024-01-01", // created_at
                        "내용" // content
                    };

            doReturn(createObjectArrayList(termWithNullBoolean))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            // when
            List<RecentTermsResponseDto> result = termsService.getRecentAllTerms();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getIsRequired()).isFalse();
        }

        @Test
        @DisplayName("약관 동의 상태에서 null 값이 포함되어도 정상 매핑된다")
        void mapToTermAgreementDto_withNullValues() {
            // given
            Object[] agreementWithNulls =
                    new Object[] {
                        1L, // term_id
                        "약관", // term_title
                        null, // is_required (null -> false)
                        null, // latest_version_id (null)
                        null, // version (null)
                        null, // is_agreed (null -> false)
                        null // agreed_at (null)
                    };

            doReturn(createObjectArrayList(agreementWithNulls))
                    .when(termsRepository)
                    .getTermAgreementsByUserRaw(TEST_USER_ID);

            // when
            List<TermAgreementsByUserResponseDto> result =
                    termsService.getTermAgreementsByUser(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTermId()).isEqualTo("1");
            assertThat(result.get(0).getIsRequired()).isFalse();
            assertThat(result.get(0).getLatestVersionId()).isNull();
            assertThat(result.get(0).getIsAgreed()).isFalse();
            assertThat(result.get(0).getAgreedAt()).isNull();
        }

        @Test
        @DisplayName("다양한 타입의 ID가 String으로 변환된다")
        void mapToDto_differentIdTypes() {
            // given - Integer 타입 ID
            Object[] termWithIntegerId =
                    new Object[] {
                        Integer.valueOf(99), // term_id (Integer)
                        "약관",
                        "CODE_001",
                        "REQUIRED",
                        true,
                        Integer.valueOf(50), // version_id (Integer)
                        "1.0",
                        "2024-01-01",
                        "내용"
                    };

            doReturn(createObjectArrayList(termWithIntegerId))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            // when
            List<RecentTermsResponseDto> result = termsService.getRecentAllTerms();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTermId()).isEqualTo("99");
            assertThat(result.get(0).getVersionId()).isEqualTo("50");
        }

        @Test
        @DisplayName("여러 개의 약관을 한번에 조회한다")
        void getRecentAllTerms_multipleTerms() {
            // given
            Object[] term1 = createRawRecentTerms(1L, "이용약관", true);
            Object[] term2 = createRawRecentTerms(2L, "개인정보처리방침", true);
            Object[] term3 = createRawRecentTerms(3L, "마케팅 동의", false);

            doReturn(createObjectArrayList(term1, term2, term3))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            // when
            List<RecentTermsResponseDto> result = termsService.getRecentAllTerms();

            // then
            assertThat(result).hasSize(3);
            assertThat(result.get(0).getTermTitle()).isEqualTo("이용약관");
            assertThat(result.get(1).getTermTitle()).isEqualTo("개인정보처리방침");
            assertThat(result.get(2).getTermTitle()).isEqualTo("마케팅 동의");
            assertThat(result.get(2).getIsRequired()).isFalse();
        }

        @Test
        @DisplayName("여러 개의 미동의 약관을 조회한다")
        void getPendingTermsByUser_multipleTerms() {
            // given
            Object[] pending1 = createRawTermAgreement(1L, "이용약관", false);
            Object[] pending2 = createRawTermAgreement(2L, "개인정보처리방침", false);

            doReturn(createObjectArrayList(pending1, pending2))
                    .when(termsRepository)
                    .getPendingTermsByUserRaw(TEST_USER_ID);

            // when
            List<TermAgreementsByUserResponseDto> result =
                    termsService.getPendingTermsByUser(TEST_USER_ID);

            // then
            assertThat(result).hasSize(2);
            assertThat(result).allMatch(dto -> !dto.getIsAgreed());
        }
    }

    @Nested
    @DisplayName("LUT-950 다국어")
    class LocalizationTest {

        // 번역 칸까지 있는 목록 행: 0~8 기존 + title_en·ja·ar·zh(9~12) + content_en·ja·ar·zh(13~16)
        private Object[] localizedRecentRow(
                String titleEn, String titleJa, Object contentEn, Object contentJa) {
            return new Object[] {
                1L,
                "서비스 이용약관",
                "SERVICE_TERMS",
                "REQUIRED",
                true,
                7L,
                "2.0",
                "2026-12-10",
                "한국어 정본",
                titleEn,
                titleJa,
                null,
                null,
                contentEn,
                contentJa,
                null,
                null
            };
        }

        @Test
        @DisplayName("요청 언어 번역이 있으면 그 언어 — 정본 term_title·content 는 한국어 그대로")
        void recent_requestedLanguage() {
            doReturn(createObjectArrayList(localizedRecentRow("Terms", "利用規約", "English", "日本語")))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            RecentTermsResponseDto dto = termsService.getRecentAllTerms("ja").get(0);

            assertThat(dto.getTermTitle()).isEqualTo("서비스 이용약관");
            assertThat(dto.getContent()).isEqualTo("한국어 정본");
            assertThat(dto.getLocalizedTitle()).isEqualTo("利用規約");
            assertThat(dto.getLocalizedContent()).isEqualTo("日本語");
            assertThat(dto.getContentLocale()).isEqualTo("ja");
            assertThat(dto.getIsTranslation()).isTrue();
        }

        @Test
        @DisplayName("요청 언어 번역이 없으면 영어로 대신한다")
        void recent_fallsBackToEnglish() {
            doReturn(createObjectArrayList(localizedRecentRow("Terms", null, "English", null)))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            RecentTermsResponseDto dto = termsService.getRecentAllTerms("ar").get(0);

            assertThat(dto.getLocalizedTitle()).isEqualTo("Terms");
            assertThat(dto.getLocalizedContent()).isEqualTo("English");
            assertThat(dto.getContentLocale()).isEqualTo("en");
            assertThat(dto.getIsTranslation()).isTrue();
        }

        @Test
        @DisplayName("영어도 없으면 한국어 정본 — 번역본 아님")
        void recent_fallsBackToKorean() {
            doReturn(createObjectArrayList(localizedRecentRow(null, null, null, null)))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            RecentTermsResponseDto dto = termsService.getRecentAllTerms("en").get(0);

            assertThat(dto.getLocalizedTitle()).isEqualTo("서비스 이용약관");
            assertThat(dto.getLocalizedContent()).isEqualTo("한국어 정본");
            assertThat(dto.getContentLocale()).isEqualTo("ko");
            assertThat(dto.getIsTranslation()).isFalse();
        }

        @Test
        @DisplayName("번역 칸이 CLOB 으로 와도(H2 드라이버) 글자로 읽는다")
        void recent_readsClob() throws Exception {
            doReturn(
                            createObjectArrayList(
                                    localizedRecentRow(
                                            "Terms",
                                            null,
                                            new javax.sql.rowset.serial.SerialClob(
                                                    "English CLOB".toCharArray()),
                                            null)))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            assertThat(termsService.getRecentAllTerms("en").get(0).getLocalizedContent())
                    .isEqualTo("English CLOB");
        }

        @Test
        @DisplayName("CLOB 을 읽지 못하면 오류로 알린다")
        void recent_unreadableClob() throws Exception {
            java.sql.Clob broken = org.mockito.Mockito.mock(java.sql.Clob.class);
            when(broken.length()).thenThrow(new java.sql.SQLException("closed"));
            doReturn(createObjectArrayList(localizedRecentRow("Terms", null, broken, null)))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> termsService.getRecentAllTerms("en"))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("동의 상태·재동의 목록의 localized_title 도 요청 언어 → 영어 → 한국어")
        void agreements_localizedTitle() {
            Object[] row = {
                1L, "서비스 이용약관", true, 7L, "2.0", false, null, "Terms", null, null, "服务条款"
            };
            doReturn(createObjectArrayList(row))
                    .when(termsRepository)
                    .getTermAgreementsByUserRaw(TEST_USER_ID);
            doReturn(createObjectArrayList(row))
                    .when(termsRepository)
                    .getPendingTermsByUserRaw(TEST_USER_ID);

            assertThat(
                            termsService
                                    .getTermAgreementsByUser(TEST_USER_ID, "zh")
                                    .get(0)
                                    .getLocalizedTitle())
                    .isEqualTo("服务条款");
            TermAgreementsByUserResponseDto pending =
                    termsService.getPendingTermsByUser(TEST_USER_ID, "ja").get(0);
            assertThat(pending.getLocalizedTitle()).isEqualTo("Terms");
            assertThat(pending.getTermTitle()).isEqualTo("서비스 이용약관");
        }

        @Test
        @DisplayName("번역 칸이 없는 예전 모양의 행은 한국어 정본으로 읽는다")
        void legacyRows_keepOriginal() {
            doReturn(createObjectArrayList(createRawRecentTerms(1L, "이용약관", true)))
                    .when(termsRepository)
                    .getRecentAllTermsRaw();

            RecentTermsResponseDto dto = termsService.getRecentAllTerms("en").get(0);

            assertThat(dto.getLocalizedContent()).isEqualTo("약관 내용");
            assertThat(dto.getContentLocale()).isEqualTo("ko");
        }
    }
}
