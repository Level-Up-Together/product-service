package io.pinkspider.leveluptogethermvp.userservice.terms.application;

import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.TermVersionAdminRequest;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.TermVersionAdminResponse;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.TermsAdminPageResponse;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.TermsAdminRequest;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.TermsAdminResponse;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.UserAgreementSummaryAdminPageResponse;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.UserAgreementSummaryAdminResponse;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.UserTermAgreementAdminPageResponse;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin.UserTermAgreementAdminResponse;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.TermVersionRepository;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.TermsRepository;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.UserTermAgreementsRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Term;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.TermVersion;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.TermVersionStatus;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true, transactionManager = "userTransactionManager")
public class TermsAdminInternalService {

    private final TermsRepository termsRepository;
    private final TermVersionRepository termVersionRepository;
    private final UserTermAgreementsRepository userTermAgreementsRepository;

    // ==================== Terms CRUD ====================

    public List<TermsAdminResponse> getAllTerms() {
        return termsRepository.findAllByOrderByIdDesc().stream()
                .map(TermsAdminResponse::fromSimple)
                .collect(Collectors.toList());
    }

    public TermsAdminPageResponse searchTerms(String keyword, Pageable pageable) {
        Page<TermsAdminResponse> page =
                termsRepository
                        .searchByKeyword(keyword, pageable)
                        .map(TermsAdminResponse::fromSimple);
        return TermsAdminPageResponse.from(page);
    }

    public TermsAdminResponse getTerms(Long id) {
        Term term =
                termsRepository
                        .findByIdWithVersions(id)
                        .orElseThrow(() -> new CustomException("404", "error.terms.not_found"));
        return TermsAdminResponse.from(term);
    }

    public TermsAdminResponse getTermsByCode(String code) {
        Term term =
                termsRepository
                        .findByCode(code)
                        .orElseThrow(() -> new CustomException("404", "error.terms.not_found"));
        return TermsAdminResponse.fromSimple(term);
    }

    public List<TermsAdminResponse> getRequiredTerms() {
        return termsRepository.findByIsRequiredTrueOrderByIdAsc().stream()
                .map(TermsAdminResponse::fromSimple)
                .collect(Collectors.toList());
    }

    public List<TermsAdminResponse> getTermsByType(String type) {
        return termsRepository.findByTypeOrderByIdAsc(type).stream()
                .map(TermsAdminResponse::fromSimple)
                .collect(Collectors.toList());
    }

    public List<String> getAllTermTypes() {
        return termsRepository.findAllTypes();
    }

    @Transactional(transactionManager = "userTransactionManager")
    public TermsAdminResponse createTerms(TermsAdminRequest request) {
        if (termsRepository.existsByCode(request.code())) {
            throw new CustomException("400", "error.terms.duplicate_code");
        }

        Term term =
                Term.builder()
                        .code(request.code())
                        .title(request.title())
                        .description(request.description())
                        .type(request.type())
                        .isRequired(request.isRequired() != null ? request.isRequired() : false)
                        .titleEn(translation(request.titleEn()))
                        .titleJa(translation(request.titleJa()))
                        .titleAr(translation(request.titleAr()))
                        .titleZh(translation(request.titleZh()))
                        .build();

        Term saved = termsRepository.save(term);
        log.info("약관 생성: id={}, code={}", saved.getId(), saved.getCode());
        return TermsAdminResponse.fromSimple(saved);
    }

    @Transactional(transactionManager = "userTransactionManager")
    public TermsAdminResponse updateTerms(Long id, TermsAdminRequest request) {
        Term term =
                termsRepository
                        .findById(id)
                        .orElseThrow(() -> new CustomException("404", "error.terms.not_found"));

        if (!term.getCode().equals(request.code())
                && termsRepository.existsByCode(request.code())) {
            throw new CustomException("400", "error.terms.duplicate_code");
        }

        term.setCode(request.code());
        term.setTitle(request.title());
        term.setDescription(request.description());
        term.setType(request.type());
        term.setIsRequired(request.isRequired());
        // LUT-950: 번역은 null = 그대로(구 어드민 호환), 빈 문자열 = 지움
        term.setTitleEn(patched(term.getTitleEn(), request.titleEn()));
        term.setTitleJa(patched(term.getTitleJa(), request.titleJa()));
        term.setTitleAr(patched(term.getTitleAr(), request.titleAr()));
        term.setTitleZh(patched(term.getTitleZh(), request.titleZh()));

        Term saved = termsRepository.save(term);
        log.info("약관 수정: id={}, code={}", saved.getId(), saved.getCode());
        return TermsAdminResponse.fromSimple(saved);
    }

    @Transactional(transactionManager = "userTransactionManager")
    public void deleteTerms(Long id) {
        if (!termsRepository.existsById(id)) {
            throw new CustomException("404", "error.terms.not_found");
        }
        if (termVersionRepository.existsByTermsIdAndStatus(id, TermVersionStatus.PUBLISHED)) {
            throw new CustomException("400", "error.terms.has_published_version");
        }
        termsRepository.deleteById(id);
        log.info("약관 삭제: id={}", id);
    }

    // ==================== Term Version CRUD ====================

    public List<TermVersionAdminResponse> getTermVersions(Long termsId) {
        if (!termsRepository.existsById(termsId)) {
            throw new CustomException("404", "error.terms.not_found");
        }
        return termVersionRepository.findByTermsIdOrderByIdDesc(termsId).stream()
                .map(TermVersionAdminResponse::from)
                .collect(Collectors.toList());
    }

    public TermVersionAdminResponse getTermVersion(Long versionId) {
        TermVersion version =
                termVersionRepository
                        .findByIdWithTerms(versionId)
                        .orElseThrow(
                                () -> new CustomException("404", "error.terms.version.not_found"));
        return TermVersionAdminResponse.from(version);
    }

    public TermVersionAdminResponse getLatestTermVersion(Long termsId) {
        TermVersion version =
                termVersionRepository
                        .findTopByTermsIdOrderByIdDesc(termsId)
                        .orElseThrow(
                                () -> new CustomException("404", "error.terms.version.not_found"));
        return TermVersionAdminResponse.from(version);
    }

    @Transactional(transactionManager = "userTransactionManager")
    public TermVersionAdminResponse createTermVersion(
            Long termsId, TermVersionAdminRequest request) {
        Term term =
                termsRepository
                        .findById(termsId)
                        .orElseThrow(() -> new CustomException("404", "error.terms.not_found"));

        if (termVersionRepository.existsByTermsIdAndVersion(termsId, request.version())) {
            throw new CustomException("400", "error.terms.version.duplicate");
        }

        TermVersion version =
                TermVersion.builder()
                        .terms(term)
                        .version(request.version())
                        .content(request.content())
                        .contentEn(translation(request.contentEn()))
                        .contentJa(translation(request.contentJa()))
                        .contentAr(translation(request.contentAr()))
                        .contentZh(translation(request.contentZh()))
                        .build();

        TermVersion saved = termVersionRepository.save(version);
        log.info(
                "약관 버전 생성: termsId={}, versionId={}, version={}",
                termsId,
                saved.getId(),
                saved.getVersion());
        return TermVersionAdminResponse.from(saved);
    }

    @Transactional(transactionManager = "userTransactionManager")
    public TermVersionAdminResponse updateTermVersion(
            Long versionId, TermVersionAdminRequest request) {
        TermVersion version =
                termVersionRepository
                        .findByIdWithTerms(versionId)
                        .orElseThrow(
                                () -> new CustomException("404", "error.terms.version.not_found"));

        if (version.isPublished()) {
            throw new CustomException("400", "error.terms.version.published_immutable");
        }

        if (!version.getVersion().equals(request.version())
                && termVersionRepository.existsByTermsIdAndVersion(
                        version.getTerms().getId(), request.version())) {
            throw new CustomException("400", "error.terms.version.duplicate");
        }

        version.setVersion(request.version());
        version.setContent(request.content());
        // LUT-950: 번역은 null = 그대로(구 어드민 호환), 빈 문자열 = 지움
        version.setContentEn(patched(version.getContentEn(), request.contentEn()));
        version.setContentJa(patched(version.getContentJa(), request.contentJa()));
        version.setContentAr(patched(version.getContentAr(), request.contentAr()));
        version.setContentZh(patched(version.getContentZh(), request.contentZh()));

        TermVersion saved = termVersionRepository.save(version);
        log.info("약관 버전 수정: versionId={}, version={}", versionId, saved.getVersion());
        return TermVersionAdminResponse.from(saved);
    }

    @Transactional(transactionManager = "userTransactionManager")
    public void deleteTermVersion(Long versionId) {
        TermVersion version =
                termVersionRepository
                        .findById(versionId)
                        .orElseThrow(
                                () -> new CustomException("404", "error.terms.version.not_found"));

        if (version.isPublished()) {
            throw new CustomException("400", "error.terms.version.published_immutable");
        }

        termVersionRepository.delete(version);
        log.info("약관 버전 삭제: versionId={}", versionId);
    }

    /**
     * 약관 버전 게시. DRAFT → PUBLISHED 단방향 전환이며 되돌릴 수 없다. 게시 시점부터 공개 약관 목록과 유저 재동의(pending) 판정에 반영된다.
     * (LUT-364)
     *
     * <p>LUT-950: 영어 제목(약관)과 영어 본문(버전)이 있어야 게시할 수 있다 — 번역이 없는 언어는 영어로 보이므로 영어가 마지막 대체 언어다. 일본어·
     * 아랍어·중국어는 선택. 번역도 게시와 함께 고정된다.
     */
    @Transactional(transactionManager = "userTransactionManager")
    public TermVersionAdminResponse publishTermVersion(Long versionId) {
        TermVersion version =
                termVersionRepository
                        .findByIdWithTerms(versionId)
                        .orElseThrow(
                                () -> new CustomException("404", "error.terms.version.not_found"));

        if (version.isPublished()) {
            throw new CustomException("400", "error.terms.version.already_published");
        }
        if (translation(version.getTerms().getTitleEn()) == null
                || translation(version.getContentEn()) == null) {
            throw new CustomException("400", "error.terms.version.english_required");
        }

        version.publish();

        TermVersion saved = termVersionRepository.save(version);
        log.info(
                "약관 버전 게시: versionId={}, version={}, publishedAt={}",
                versionId,
                saved.getVersion(),
                saved.getPublishedAt());
        return TermVersionAdminResponse.from(saved);
    }

    // ==================== User Term Agreements ====================

    public List<UserTermAgreementAdminResponse> getUserAgreements(String userId) {
        return userTermAgreementsRepository.findByUserIdWithTerms(userId).stream()
                .map(UserTermAgreementAdminResponse::from)
                .collect(Collectors.toList());
    }

    public List<UserTermAgreementAdminResponse> getUserAgreementsByTerms(
            String userId, Long termsId) {
        if (!termsRepository.existsById(termsId)) {
            throw new CustomException("404", "error.terms.not_found");
        }
        return userTermAgreementsRepository.findByUserIdAndTermsId(userId, termsId).stream()
                .map(UserTermAgreementAdminResponse::from)
                .collect(Collectors.toList());
    }

    public Long getAgreementCountByTermVersion(Long termVersionId) {
        if (!termVersionRepository.existsById(termVersionId)) {
            throw new CustomException("404", "error.terms.version.not_found");
        }
        return userTermAgreementsRepository.countAgreedByTermVersionId(termVersionId);
    }

    public Long getAgreementCountByTerms(Long termsId) {
        if (!termsRepository.existsById(termsId)) {
            throw new CustomException("404", "error.terms.not_found");
        }
        return userTermAgreementsRepository.countDistinctUsersByTermsIdAndAgreed(termsId);
    }

    public UserTermAgreementAdminPageResponse searchAllAgreements(
            String userId, Long termsId, Boolean isAgreed, Pageable pageable) {
        Page<UserTermAgreementAdminResponse> page =
                userTermAgreementsRepository
                        .searchAgreementsWithFetch(userId, termsId, isAgreed, pageable)
                        .map(UserTermAgreementAdminResponse::from);
        return UserTermAgreementAdminPageResponse.from(page);
    }

    public UserAgreementSummaryAdminPageResponse getUserAgreementSummaries(
            String keyword, Pageable pageable) {
        Page<String> userIds = userTermAgreementsRepository.findDistinctUserIds(keyword, pageable);

        Page<UserAgreementSummaryAdminResponse> summaryPage =
                userIds.map(
                        userId ->
                                new UserAgreementSummaryAdminResponse(
                                        userId,
                                        userTermAgreementsRepository.countByUsersId(userId),
                                        userTermAgreementsRepository.countAgreedByUsersId(userId),
                                        userTermAgreementsRepository.countRequiredTermsByUsersId(
                                                userId),
                                        userTermAgreementsRepository.countRequiredAgreedByUsersId(
                                                userId),
                                        userTermAgreementsRepository.findLastAgreedAtByUsersId(
                                                userId)));

        return UserAgreementSummaryAdminPageResponse.from(summaryPage);
    }

    // ==================== LUT-950 번역 ====================

    /** 저장할 번역 — 비었거나 공백뿐이면 번역 없음(null) */
    private static String translation(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /** 수정 요청의 번역 — null 이면 지금 값 그대로(구 어드민 호환), 빈 문자열이면 지움 */
    private static String patched(String current, String requested) {
        return requested == null ? current : translation(requested);
    }
}
