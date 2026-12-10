package io.pinkspider.leveluptogethermvp.userservice.terms.application;

import io.pinkspider.leveluptogethermvp.userservice.terms.domain.policy.TermsLocalePolicy;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.RecentTermsResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.response.TermAgreementsByUserResponseDto;
import io.pinkspider.leveluptogethermvp.userservice.terms.infrastructure.TermsRepository;
import java.sql.Clob;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class TermsService {

    private final TermsRepository termsRepository;

    /** 최신 게시 약관 목록 — 번역은 한국어 정본으로 (가입 검증 등 서버 내부용) */
    public List<RecentTermsResponseDto> getRecentAllTerms() {
        return getRecentAllTerms(TermsLocalePolicy.ORIGINAL);
    }

    /**
     * 최신 게시 약관 목록 (LUT-950) — {@code locale} 언어의 제목·본문을 {@code localized_*} 에 싣는다(없으면 영어 → 한국어). 정본
     * {@code term_title}·{@code content} 는 늘 한국어.
     */
    public List<RecentTermsResponseDto> getRecentAllTerms(String locale) {
        List<Object[]> rawResults = termsRepository.getRecentAllTermsRaw();
        return rawResults.stream()
                .map(row -> mapToRecentTermsDto(row, locale))
                .collect(Collectors.toList());
    }

    /**
     * Object[] 결과를 RecentTermsResponseDto로 매핑 컬럼 순서: term_id(0), term_title(1), code(2), type(3),
     * is_required(4), version_id(5), version(6), created_at(7), content(8), title_en(9),
     * title_ja(10), title_ar(11), title_zh(12), content_en(13), content_ja(14), content_ar(15),
     * content_zh(16)
     */
    private RecentTermsResponseDto mapToRecentTermsDto(Object[] row, String locale) {
        RecentTermsResponseDto dto =
                new RecentTermsResponseDto(
                        (Number) row[0], // term_id
                        (String) row[1], // term_title
                        (String) row[2], // code
                        (String) row[3], // type
                        (Boolean) row[4], // is_required
                        (Number) row[5], // version_id
                        (String) row[6], // version
                        row[7], // created_at (Object - Timestamp 또는 null)
                        text(row, 8) // content (TEXT — 드라이버에 따라 Clob)
                        );
        dto.localize(
                TermsLocalePolicy.pick(
                        locale,
                        (String) row[1],
                        text(row, 9),
                        text(row, 10),
                        text(row, 11),
                        text(row, 12)),
                TermsLocalePolicy.pick(
                        locale,
                        dto.getContent(),
                        text(row, 13),
                        text(row, 14),
                        text(row, 15),
                        text(row, 16)));
        return dto;
    }

    public List<TermAgreementsByUserResponseDto> getTermAgreementsByUser(String userId) {
        return getTermAgreementsByUser(userId, TermsLocalePolicy.ORIGINAL);
    }

    /** 유저의 약관 동의 상태 (LUT-950 — {@code localized_title} 은 {@code locale} 언어) */
    public List<TermAgreementsByUserResponseDto> getTermAgreementsByUser(
            String userId, String locale) {
        List<Object[]> rawResults = termsRepository.getTermAgreementsByUserRaw(userId);
        return rawResults.stream()
                .map(row -> mapToTermAgreementDto(row, locale))
                .collect(Collectors.toList());
    }

    /** 사용자가 아직 동의하지 않은 약관 목록 조회 */
    public List<TermAgreementsByUserResponseDto> getPendingTermsByUser(String userId) {
        return getPendingTermsByUser(userId, TermsLocalePolicy.ORIGINAL);
    }

    /** 사용자가 아직 동의하지 않은 약관 목록 조회 (LUT-950 — {@code localized_title} 은 {@code locale} 언어) */
    public List<TermAgreementsByUserResponseDto> getPendingTermsByUser(
            String userId, String locale) {
        List<Object[]> rawResults = termsRepository.getPendingTermsByUserRaw(userId);
        return rawResults.stream()
                .map(row -> mapToTermAgreementDto(row, locale))
                .collect(Collectors.toList());
    }

    /**
     * Object[] 결과를 TermAgreementsByUserResponseDto로 매핑 컬럼 순서: term_id(0), term_title(1),
     * is_required(2), latest_version_id(3), version(4), is_agreed(5), agreed_at(6), title_en(7),
     * title_ja(8), title_ar(9), title_zh(10)
     */
    private TermAgreementsByUserResponseDto mapToTermAgreementDto(Object[] row, String locale) {
        TermAgreementsByUserResponseDto dto =
                new TermAgreementsByUserResponseDto(
                        (Number) row[0], // term_id
                        (String) row[1], // term_title
                        (Boolean) row[2], // is_required
                        (Number) row[3], // latest_version_id
                        (String) row[4], // version
                        (Boolean) row[5], // is_agreed
                        row[6] // agreed_at (Object - Timestamp 또는 null)
                        );
        dto.setLocalizedTitle(
                TermsLocalePolicy.pick(
                                locale,
                                (String) row[1],
                                text(row, 7),
                                text(row, 8),
                                text(row, 9),
                                text(row, 10))
                        .text());
        return dto;
    }

    /**
     * 번역 칸을 글자로 읽는다. 칸이 모자라면(번역 칸이 없는 행) 번역 없음. TEXT 칸은 DB 드라이버에 따라 {@link Clob} 으로 올 수 있다(H2 통합
     * 테스트).
     */
    private static String text(Object[] row, int index) {
        if (row.length <= index || row[index] == null) {
            return null;
        }
        Object value = row[index];
        if (value instanceof Clob clob) {
            try {
                return clob.getSubString(1, (int) clob.length());
            } catch (SQLException e) {
                throw new IllegalStateException("약관 번역 칸을 읽지 못했습니다", e);
            }
        }
        return value.toString();
    }
}
