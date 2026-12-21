package io.pinkspider.leveluptogethermvp.userservice.terms;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.userservice.terms.application.TermsService;
import io.pinkspider.leveluptogethermvp.userservice.terms.application.UserTermsService;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.request.AgreementTermsByUserRequestDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.request.AgreementTermsByUserRequestDto.AgreementTerms;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.RecentTermsResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.TermAgreementsByUserResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.TermVersionRepository;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.TermsRepository;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.UserTermAgreementsRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Term;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.TermVersion;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-950: 약관 다국어 — 네이티브 SQL(최신 게시 버전·동의 상태·재동의 목록)이 번역 칸을 정해진 순서로 읽는지 실제 SQL 로 확인한다.
 *
 * <p>컬럼 순서는 {@code Object[]} 인덱스로 읽어 Mockito 단위 테스트로는 검증되지 않는다. H2 는 TEXT 칸을 CLOB 으로 돌려주므로 그 읽기도 함께
 * 확인된다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "userTransactionManager")
class TermsLocalizationQueryIntegrationTest {

    private static final long TERM_ID = 950_001L;
    private static final String CODE = "LUT950_TERMS";

    @Autowired private TermsService termsService;
    @Autowired private UserTermsService userTermsService;
    @Autowired private TermsRepository termsRepository;
    @Autowired private TermVersionRepository termVersionRepository;
    @Autowired private UserTermAgreementsRepository userTermAgreementsRepository;
    @Autowired private UserRepository userRepository;

    private Long publishedVersionId;

    @BeforeEach
    void setUp() {
        Term term =
                termsRepository.saveAndFlush(
                        Term.builder()
                                .id(TERM_ID)
                                .code(CODE)
                                .title("서비스 이용약관")
                                .titleEn("Terms of Service")
                                .titleJa("利用規約")
                                .type("REQUIRED")
                                .isRequired(true)
                                .build());

        TermVersion published =
                TermVersion.builder()
                        .terms(term)
                        .version("2.0")
                        .content("한국어 정본")
                        .contentEn("English text")
                        .contentJa("日本語の本文")
                        .build();
        published.publish();
        publishedVersionId = termVersionRepository.saveAndFlush(published).getId();

        // 게시 전 버전은 목록에 나오지 않는다
        termVersionRepository.saveAndFlush(
                TermVersion.builder()
                        .terms(term)
                        .version("3.0-draft")
                        .content("초안")
                        .contentEn("Draft")
                        .build());
    }

    private RecentTermsResponseDto recent(String locale) {
        return termsService.getRecentAllTerms(locale).stream()
                .filter(t -> CODE.equals(t.getCode()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("최신 게시 버전을 요청 언어로 — 번역이 없으면 영어, 정본은 늘 한국어")
    void recentTerms_localized() {
        RecentTermsResponseDto ja = recent("ja");
        assertThat(ja.getVersionId()).isEqualTo(String.valueOf(publishedVersionId));
        assertThat(ja.getContent()).isEqualTo("한국어 정본");
        assertThat(ja.getTermTitle()).isEqualTo("서비스 이용약관");
        assertThat(ja.getLocalizedTitle()).isEqualTo("利用規約");
        assertThat(ja.getLocalizedContent()).isEqualTo("日本語の本文");
        assertThat(ja.getContentLocale()).isEqualTo("ja");
        assertThat(ja.getIsTranslation()).isTrue();

        RecentTermsResponseDto zh = recent("zh");
        assertThat(zh.getLocalizedTitle()).isEqualTo("Terms of Service");
        assertThat(zh.getLocalizedContent()).isEqualTo("English text");
        assertThat(zh.getContentLocale()).isEqualTo("en");

        RecentTermsResponseDto ko = recent("ko");
        assertThat(ko.getLocalizedContent()).isEqualTo("한국어 정본");
        assertThat(ko.getIsTranslation()).isFalse();
    }

    @Test
    @DisplayName("재동의 목록·동의 상태의 제목도 요청 언어, 동의할 때 본 언어를 기록한다")
    void agreements_localizedAndLocaleRecorded() {
        String userId =
                userRepository
                        .saveAndFlush(
                                Users.builder()
                                        .nickname("lut950")
                                        .email("lut950-" + System.nanoTime() + "@test.com")
                                        .provider("google")
                                        .build())
                        .getId();

        List<TermAgreementsByUserResponseDto> pending =
                termsService.getPendingTermsByUser(userId, "ja").stream()
                        .filter(t -> String.valueOf(TERM_ID).equals(t.getTermId()))
                        .toList();
        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).getLocalizedTitle()).isEqualTo("利用規約");
        assertThat(pending.get(0).getTermTitle()).isEqualTo("서비스 이용약관");

        userTermsService.agreementTermsByUser(
                userId,
                AgreementTermsByUserRequestDto.builder()
                        .AgreementTermsList(
                                List.of(
                                        AgreementTerms.builder()
                                                .termVersionId(publishedVersionId)
                                                .isAgreed(true)
                                                .locale("ja")
                                                .build()))
                        .build());

        assertThat(
                        userTermAgreementsRepository
                                .findAllByUserIdAndTermVersionId(userId, publishedVersionId)
                                .orElseThrow()
                                .getAgreedLocale())
                .isEqualTo("ja");
        TermAgreementsByUserResponseDto agreed =
                termsService.getTermAgreementsByUser(userId, "en").stream()
                        .filter(t -> String.valueOf(TERM_ID).equals(t.getTermId()))
                        .findFirst()
                        .orElseThrow();
        assertThat(agreed.getIsAgreed()).isTrue();
        assertThat(agreed.getLocalizedTitle()).isEqualTo("Terms of Service");
        assertThat(termsService.getPendingTermsByUser(userId, "en"))
                .noneMatch(t -> String.valueOf(TERM_ID).equals(t.getTermId()));
    }
}
