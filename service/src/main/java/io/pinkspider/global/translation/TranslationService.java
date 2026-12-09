package io.pinkspider.global.translation;

import io.pinkspider.global.translation.GoogleTranslationConfig.GoogleTranslationException;
import io.pinkspider.global.translation.dto.GoogleTranslationRequest;
import io.pinkspider.global.translation.dto.GoogleTranslationResponse;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.entity.ContentTranslation;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.enums.SupportedLocale;
import io.pinkspider.global.translation.repository.ContentTranslationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사용자 글 번역 — Google Cloud Translation API v2(NMT) + 캐시 3단계(Redis 7일 → meta_db {@code
 * content_translation} → Google).
 *
 * <p>LUT-892 판단 규칙 (피드·피드 댓글·길드 글·길드 댓글 공통):
 *
 * <ol>
 *   <li>글에 저장된 원문 언어({@code source_locale}, {@link ContentLanguageDetector} 가 저장 때 판정)가 읽는 사람 언어와
 *       같으면 캐시도 Google 도 보지 않고 "번역 안 됨"
 *   <li>다르면 캐시 → Google
 *   <li>모르면(NULL) 번역 캐시에서 같은 원문(해시)의 감지값을 찾아 쓰고, 그것도 없으면 Google 을 부른 뒤 응답의 {@code
 *       detectedSourceLanguage} 를 {@code content_translation.source_locale} 에 남긴다 — 다음부터는 그 값으로
 *       건너뛴다. 조회 경로라 피드·길드 표에는 쓰지 않는다
 * </ol>
 *
 * <p>응답 {@code translation.source_locale} 은 실제 원문 언어(모르면 없음). 영어 독자도 다른 언어와 똑같이 번역한다.
 *
 * <p>LUT-895 대상 언어: 4개 언어(Accept-Language)에 더해 기기·브라우저 언어({@code X-Content-Language}, {@link
 * ContentLocaleResolver} 가 정규화)도 받는다. 원문 언어 비교·같은 언어 건너뛰기는 주 언어로 한다({@code zh-TW} 독자 ↔ {@code
 * zh-CN} 글도 같은 언어). 캐시 키·DB 행은 대상 언어별이라 그대로다.
 *
 * <p>LUT-893 번역 대상: 본문 또는 제목에 글자(유니코드 letter)가 {@value ContentLanguageDetector#MIN_LETTERS}개 이상인 글
 * ({@link ContentLanguageDetector#hasEnoughLetters}, 예전엔 본문 길이 10자 이상만). 본문이 기준을 넘으면 지금처럼 본문을 번역하고
 * 제목은 있는 대로 번역한다. 본문은 미달이고 제목만 넘으면 <b>제목만</b> 번역하고 응답 {@code translation.content} 에는 원문 본문을 그대로
 * 싣는다(웹은 {@code is_translated} 면 {@code content} 를 본문으로 쓴다). 이때 원문 언어 감지는 제목 번역에서 얻는다.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TranslationService {

    private final GoogleTranslationFeignClient translationClient;
    private final ContentTranslationRepository translationRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${google.translation.api.key:}")
    private String apiKey;

    @Value("${google.translation.enabled:false}")
    private boolean translationEnabled;

    /** Redis 캐시 TTL (7일) */
    private static final Duration REDIS_CACHE_TTL = Duration.ofDays(7);

    /**
     * Redis 캐시 키 프리픽스 — LUT-892 부터 값에 원문 해시·원문 언어를 함께 담는다({@code 해시|원문언어|번역문}). 옛 키({@value
     * #LEGACY_CACHE_KEY_PREFIX})는 번역문만 담았고 원문이 바뀌어도 7일간 옛 번역을 돌려줬다 — 새 코드는 읽지 않고 TTL 로 사라진다.
     */
    private static final String CACHE_KEY_PREFIX = "translation:v2:";

    private static final String LEGACY_CACHE_KEY_PREFIX = "translation:";

    private static final char CACHE_VALUE_SEPARATOR = '|';

    private static final String FIELD_TITLE = "title";
    private static final String FIELD_CONTENT = "content";

    /** {@code content_translation.source_locale} 길이 */
    private static final int MAX_SOURCE_LOCALE_LENGTH = 10;

    /** LUT-947: 번역 캐시를 지울 때 한 번에 다루는 글 수 (IN 절·Redis 키 수 상한) */
    static final int DELETE_CHUNK_SIZE = 500;

    /** Google API v2 요청당 최대 텍스트 세그먼트 수 (API 한도 128, 여유분 확보) */
    private static final int MAX_BATCH_SEGMENTS = 100;

    /**
     * 번역 요청 항목.
     *
     * @param title 제목 (nullable)
     * @param sourceLocale 글에 저장된 원문 언어 (모르면 null)
     */
    public record BatchItem(Long contentId, String title, String content, String sourceLocale) {

        /** 원문 언어를 모르는 항목 */
        public BatchItem(Long contentId, String title, String content) {
            this(contentId, title, content, null);
        }
    }

    /**
     * 콘텐츠 하나 번역 (제목 nullable). 제목·내용 미스는 Google 1회로 묶는다.
     *
     * @param sourceLocale 글에 저장된 원문 언어 (모르면 null)
     * @param targetLocale 읽는 사람 언어
     */
    public TranslationInfo translateContent(
            ContentType contentType,
            Long contentId,
            String title,
            String content,
            String sourceLocale,
            String targetLocale) {
        Map<Long, TranslationInfo> result =
                translateContents(
                        contentType,
                        List.of(new BatchItem(contentId, title, content, sourceLocale)),
                        targetLocale);
        return result.getOrDefault(contentId, TranslationInfo.notTranslated(sourceLocale));
    }

    /**
     * 여러 콘텐츠 일괄 번역.
     *
     * <p>같은 언어 항목은 바로 걸러 내고, 나머지의 항목별 캐시(Redis → DB)를 확인한 뒤 미스된 필드만 모아 Google API 를 청크당 1회 호출한다(목록당
     * 1~2회).
     *
     * @param targetLocale 읽는 사람 언어 — 4개 언어 또는 기기·브라우저 언어(LUT-895, {@link
     *     ContentLocaleContextHolder#targetLocale(String)} 로 정한 값)
     * @return contentId → 번역 결과 (모든 항목). 번역 비활성·Google 지원 목록 밖 대상 언어·제목도 본문도 글자가 {@value
     *     ContentLanguageDetector#MIN_LETTERS}개 미만인 글은 "번역 안 됨"(원문 언어 = 항목의 값). Google 이 대상 언어를
     *     거절하면(400) 그 요청은 "번역 안 됨"으로 둔다(오류 없음)
     */
    public Map<Long, TranslationInfo> translateContents(
            ContentType contentType, List<BatchItem> items, String targetLocale) {
        Map<Long, TranslationInfo> result = new HashMap<>();
        if (items == null || items.isEmpty()) {
            return result;
        }
        // LUT-895: 대상 언어는 4개 밖 언어도 된다(기기·브라우저 언어, ContentLocaleContextHolder) — Google 지원 목록 안이면 번역
        boolean active = translationEnabled && ContentLocaleResolver.isTranslatable(targetLocale);

        List<Work> works = new ArrayList<>();
        for (BatchItem item : items) {
            boolean contentEligible = ContentLanguageDetector.hasEnoughLetters(item.content());
            if (!active
                    || (!contentEligible && !ContentLanguageDetector.hasEnoughLetters(item.title()))
                    || ContentLanguageDetector.isSameLanguage(item.sourceLocale(), targetLocale)) {
                result.put(item.contentId(), TranslationInfo.notTranslated(item.sourceLocale()));
                continue;
            }
            works.add(new Work(item, contentEligible));
        }
        if (works.isEmpty()) {
            return result;
        }

        for (Work work : works) {
            lookupCache(contentType, work, targetLocale);
        }
        resolveStoredDetections(contentType, works);

        List<PendingField> misses = new ArrayList<>();
        for (Work work : works) {
            if (work.isSameLanguage(targetLocale)) {
                continue;
            }
            if (work.hasTitle() && work.translatedTitle == null) {
                misses.add(new PendingField(work, FIELD_TITLE, work.item.title()));
            }
            if (work.translatesContent && work.translatedContent == null) {
                misses.add(new PendingField(work, FIELD_CONTENT, work.item.content()));
            }
        }
        if (!misses.isEmpty()) {
            translateMisses(contentType, misses, targetLocale);
        }

        for (Work work : works) {
            result.put(work.item.contentId(), work.toInfo(targetLocale));
        }
        return result;
    }

    /** 항목 하나의 번역 진행 상태 */
    private final class Work {

        private final BatchItem item;

        /** 본문을 번역하는가 — 아니면 제목만 번역한다 (본문은 기준 미달, 제목만 기준을 넘는 글, LUT-893) */
        private final boolean translatesContent;

        /** 본문 해시 (본문을 번역할 때만) */
        private final String contentHash;

        /** 제목 해시 (제목이 있을 때만) */
        private final String titleHash;

        private String translatedTitle;
        private String translatedContent;

        /** 글에 저장된 값이 없을 때 번역 캐시·Google 에서 알아낸 원문 언어 */
        private String detectedSource;

        private Work(BatchItem item, boolean translatesContent) {
            this.item = item;
            this.translatesContent = translatesContent;
            this.contentHash = translatesContent ? computeHash(item.content()) : null;
            this.titleHash = hasTitle() ? computeHash(item.title()) : null;
        }

        /** 제목을 번역하는가 — 본문을 번역하면 제목은 있는 대로(빈 제목 제외), 아니면 제목만(기준을 넘었으니 늘 있다) */
        private boolean hasTitle() {
            return item.title() != null && !item.title().isBlank();
        }

        /** 원문 언어 감지를 가져오는 필드 — 번역하는 본문, 본문을 번역하지 않으면 제목 */
        private String primaryField() {
            return translatesContent ? FIELD_CONTENT : FIELD_TITLE;
        }

        private String primaryHash() {
            return translatesContent ? contentHash : titleHash;
        }

        /** 실제 원문 언어 — 글에 저장된 값이 우선 */
        private String source() {
            return item.sourceLocale() != null ? item.sourceLocale() : detectedSource;
        }

        private boolean isSameLanguage(String targetLocale) {
            return ContentLanguageDetector.isSameLanguage(source(), targetLocale);
        }

        private TranslationInfo toInfo(String targetLocale) {
            if (isSameLanguage(targetLocale)) {
                return TranslationInfo.notTranslated(source());
            }
            if (translatesContent) {
                if (translatedContent == null || translatedContent.equals(item.content())) {
                    return TranslationInfo.notTranslated(source());
                }
                return TranslationInfo.translated(
                        translatedTitle, translatedContent, source(), targetLocale);
            }
            // 제목만 번역 — 본문은 원문 그대로 싣는다 (null 이면 null 그대로)
            if (translatedTitle == null || translatedTitle.equals(item.title())) {
                return TranslationInfo.notTranslated(source());
            }
            return TranslationInfo.translated(
                    translatedTitle, item.content(), source(), targetLocale);
        }
    }

    /** 번역 캐시 한 건 (번역문 + 그때 기록한 원문 언어 — 모르면 null) */
    private record CachedTranslation(String translatedText, String sourceLocale) {}

    /** 배치 번역 대기 필드 */
    private record PendingField(Work work, String fieldName, String text) {}

    private void lookupCache(ContentType contentType, Work work, String targetLocale) {
        Long contentId = work.item.contentId();
        if (work.hasTitle()) {
            CachedTranslation title =
                    findCachedTranslation(
                            contentType, contentId, FIELD_TITLE, work.titleHash, targetLocale);
            if (title != null) {
                work.translatedTitle = title.translatedText();
                if (!work.translatesContent) {
                    work.detectedSource = title.sourceLocale();
                }
            }
        }
        if (!work.translatesContent) {
            return;
        }
        CachedTranslation content =
                findCachedTranslation(
                        contentType, contentId, FIELD_CONTENT, work.contentHash, targetLocale);
        if (content != null) {
            work.translatedContent = content.translatedText();
            work.detectedSource = content.sourceLocale();
        }
    }

    /**
     * 원문 언어를 아직 모르는 항목은 다른 대상 언어 행에 Google 이 감지해 둔 값을 쓴다 (같은 원문 해시인 행만). 감지를 가져오는 필드(본문, 제목만 번역하는
     * 글은 제목)별로 쿼리 1번씩 본다.
     */
    private void resolveStoredDetections(ContentType contentType, List<Work> works) {
        for (String fieldName : List.of(FIELD_CONTENT, FIELD_TITLE)) {
            Map<Long, Work> unknown = new HashMap<>();
            for (Work work : works) {
                if (work.source() == null && fieldName.equals(work.primaryField())) {
                    unknown.put(work.item.contentId(), work);
                }
            }
            if (!unknown.isEmpty()) {
                resolveStoredDetections(contentType, fieldName, unknown);
            }
        }
    }

    private void resolveStoredDetections(
            ContentType contentType, String fieldName, Map<Long, Work> unknown) {
        try {
            for (ContentTranslation row :
                    translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    contentType, fieldName, unknown.keySet())) {
                Work work = unknown.get(row.getContentId());
                if (work != null
                        && work.detectedSource == null
                        && work.primaryHash().equals(row.getOriginalHash())) {
                    work.detectedSource = row.getSourceLocale();
                }
            }
        } catch (Exception e) {
            log.warn(
                    "번역 캐시 원문 언어 조회 실패: contentType={}, field={}, error={}",
                    contentType,
                    fieldName,
                    e.getMessage());
        }
    }

    /** 미스된 필드를 Google 에 청크당 1회 보내고 결과·감지된 원문 언어를 캐시에 남긴다 */
    private void translateMisses(
            ContentType contentType, List<PendingField> misses, String targetLocale) {
        try {
            if (apiKey == null || apiKey.isBlank()) {
                throw new GoogleTranslationException("Google Translation API Key가 설정되지 않았습니다.");
            }
            for (int start = 0; start < misses.size(); start += MAX_BATCH_SEGMENTS) {
                List<PendingField> chunk =
                        misses.subList(start, Math.min(start + MAX_BATCH_SEGMENTS, misses.size()));
                List<String> texts = chunk.stream().map(PendingField::text).toList();
                GoogleTranslationResponse response =
                        translationClient.translate(
                                apiKey, GoogleTranslationRequest.of(texts, targetLocale));
                List<GoogleTranslationResponse.Translation> translations =
                        response.getAllTranslations();
                log.debug(
                        "Google Translation 호출: target={}, segments={}, translated={}",
                        targetLocale,
                        chunk.size(),
                        translations.size());
                for (int i = 0; i < chunk.size() && i < translations.size(); i++) {
                    applyTranslation(contentType, chunk.get(i), translations.get(i), targetLocale);
                }
            }
        } catch (Exception e) {
            log.error(
                    "배치 번역 실패: contentType={}, targetLocale={}, missCount={}, error={}",
                    contentType,
                    targetLocale,
                    misses.size(),
                    e.getMessage());
        }
    }

    private void applyTranslation(
            ContentType contentType,
            PendingField field,
            GoogleTranslationResponse.Translation translation,
            String targetLocale) {
        if (translation == null || translation.getTranslatedText() == null) {
            return;
        }
        Work work = field.work();
        String translatedText = translation.getTranslatedText();
        String detected = normalizeDetected(translation.getDetectedSourceLanguage());
        if (FIELD_TITLE.equals(field.fieldName())) {
            work.translatedTitle = translatedText;
        } else {
            work.translatedContent = translatedText;
        }
        // 원문 언어 감지는 본문에서 — 제목만 번역하는 글은 제목에서 (LUT-893)
        if (detected != null && field.fieldName().equals(work.primaryField())) {
            work.detectedSource = detected;
        }
        saveTranslationCache(
                contentType,
                work.item.contentId(),
                field.fieldName(),
                targetLocale,
                computeHash(field.text()),
                detected != null ? detected : work.source(),
                translatedText);
    }

    /** Google 감지값 정리 — 비었거나 {@code und}(판정 불가)면 null, 컬럼 길이를 넘으면 자른다. 지역 표기({@code zh-TW})는 그대로 */
    private static String normalizeDetected(String detected) {
        if (detected == null || detected.isBlank()) {
            return null;
        }
        String value = detected.strip();
        if ("und".equalsIgnoreCase(value)) {
            return null;
        }
        return value.length() > MAX_SOURCE_LOCALE_LENGTH
                ? value.substring(0, MAX_SOURCE_LOCALE_LENGTH)
                : value;
    }

    /** 캐시 조회 (Redis → DB, DB 히트 시 Redis 백필). 미스 시 null */
    private CachedTranslation findCachedTranslation(
            ContentType contentType,
            Long contentId,
            String fieldName,
            String originalHash,
            String targetLocale) {
        CachedTranslation cached =
                getCachedTranslation(contentType, contentId, fieldName, targetLocale, originalHash);
        if (cached != null) {
            return cached;
        }

        Optional<ContentTranslation> dbCache =
                translationRepository
                        .findByContentTypeAndContentIdAndFieldNameAndTargetLocaleAndOriginalHash(
                                contentType, contentId, fieldName, targetLocale, originalHash);
        if (dbCache.isEmpty()) {
            return null;
        }
        ContentTranslation row = dbCache.get();
        cacheTranslation(
                contentType,
                contentId,
                fieldName,
                targetLocale,
                originalHash,
                row.getSourceLocale(),
                row.getTranslatedText());
        return new CachedTranslation(row.getTranslatedText(), row.getSourceLocale());
    }

    /** Redis 캐시에서 번역 조회 — 원문 해시가 지금 글과 다르면(글이 고쳐짐) 미스 */
    private CachedTranslation getCachedTranslation(
            ContentType contentType,
            Long contentId,
            String fieldName,
            String targetLocale,
            String originalHash) {
        String cacheKey = buildCacheKey(contentType, contentId, fieldName, targetLocale);
        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                CachedTranslation decoded = decodeCacheValue(cached.toString(), originalHash);
                if (decoded != null) {
                    log.debug("Redis 캐시 히트: key={}", cacheKey);
                }
                return decoded;
            }
        } catch (Exception e) {
            log.warn("Redis 캐시 조회 실패: key={}, error={}", cacheKey, e.getMessage());
        }
        return null;
    }

    /** Redis 캐시에 번역 저장 */
    private void cacheTranslation(
            ContentType contentType,
            Long contentId,
            String fieldName,
            String targetLocale,
            String originalHash,
            String sourceLocale,
            String translatedText) {
        String cacheKey = buildCacheKey(contentType, contentId, fieldName, targetLocale);
        try {
            redisTemplate
                    .opsForValue()
                    .set(
                            cacheKey,
                            encodeCacheValue(originalHash, sourceLocale, translatedText),
                            REDIS_CACHE_TTL);
            log.debug("Redis 캐시 저장: key={}", cacheKey);
        } catch (Exception e) {
            log.warn("Redis 캐시 저장 실패: key={}, error={}", cacheKey, e.getMessage());
        }
    }

    /** Redis 값: {@code 원문해시|원문언어(모르면 빈 값)|번역문} */
    private static String encodeCacheValue(
            String originalHash, String sourceLocale, String translatedText) {
        return originalHash
                + CACHE_VALUE_SEPARATOR
                + (sourceLocale == null ? "" : sourceLocale)
                + CACHE_VALUE_SEPARATOR
                + translatedText;
    }

    /** Redis 값 해석. 형식이 다르거나 원문 해시가 다르면 null */
    private static CachedTranslation decodeCacheValue(String value, String originalHash) {
        int first = value.indexOf(CACHE_VALUE_SEPARATOR);
        int second = first < 0 ? -1 : value.indexOf(CACHE_VALUE_SEPARATOR, first + 1);
        if (second < 0 || !value.substring(0, first).equals(originalHash)) {
            return null;
        }
        String source = value.substring(first + 1, second);
        return new CachedTranslation(value.substring(second + 1), source.isEmpty() ? null : source);
    }

    /**
     * 번역 캐시 저장 (Redis + DB). DB 는 (콘텐츠, 필드, 대상 언어) 당 1행 — 있으면 원문 해시·원문 언어·번역문을 바꾼다. 같은 글을 동시에 처음
     * 번역하면 한쪽 insert 가 유니크 제약에 걸리는데, 다른 쪽 행이 남으므로 무시한다(번역은 이미 응답에 담겼다).
     */
    private void saveTranslationCache(
            ContentType contentType,
            Long contentId,
            String fieldName,
            String targetLocale,
            String originalHash,
            String sourceLocale,
            String translatedText) {
        cacheTranslation(
                contentType,
                contentId,
                fieldName,
                targetLocale,
                originalHash,
                sourceLocale,
                translatedText);
        try {
            Optional<ContentTranslation> existing =
                    translationRepository.findByContentTypeAndContentIdAndFieldNameAndTargetLocale(
                            contentType, contentId, fieldName, targetLocale);
            ContentTranslation row;
            if (existing.isPresent()) {
                row = existing.get();
                row.updateTranslation(originalHash, sourceLocale, translatedText);
            } else {
                row =
                        ContentTranslation.builder()
                                .contentType(contentType)
                                .contentId(contentId)
                                .fieldName(fieldName)
                                .sourceLocale(sourceLocale)
                                .targetLocale(targetLocale)
                                .originalHash(originalHash)
                                .translatedText(translatedText)
                                .build();
            }
            // 호출부가 meta 트랜잭션 밖이라(조회 서비스) 갱신도 명시적으로 저장한다
            translationRepository.save(row);
        } catch (DataIntegrityViolationException e) {
            log.debug(
                    "번역 캐시 동시 저장 — 다른 요청의 행 유지: contentType={}, contentId={}, field={},"
                            + " target={}",
                    contentType,
                    contentId,
                    fieldName,
                    targetLocale);
        } catch (Exception e) {
            log.warn(
                    "번역 캐시 DB 저장 실패: contentType={}, contentId={}, field={}, target={}, error={}",
                    contentType,
                    contentId,
                    fieldName,
                    targetLocale,
                    e.getMessage());
        }
    }

    /** 콘텐츠 하나의 번역 캐시 삭제 — {@link #deleteTranslationCaches(ContentType, Collection)} 와 같다. */
    @Transactional(
            transactionManager = "metaTransactionManager",
            propagation = Propagation.REQUIRES_NEW)
    public void deleteTranslationCache(ContentType contentType, Long contentId) {
        deleteTranslationCaches(contentType, List.of(contentId));
    }

    /**
     * LUT-947: 여러 글의 번역 캐시를 지운다 (DB 행 + Redis 키, 옛 키 포함). Redis 키는 기본 언어 5개(LUT-918 — 중국어는 번역 대상 코드
     * {@code zh-CN}) + 그 글들의 DB 행에 있는 대상 언어(LUT-895 — 기본 언어 밖 기기·브라우저 언어로 번역해 둔 것)를 지운다.
     *
     * <p>원문을 지우거나 고친 뒤({@link TranslationInvalidationListener} — 원문 트랜잭션 커밋 뒤라 다른 트랜잭션 매니저)와 원문 없는
     * 번역문 정리({@code TranslationOrphanCleanupService})가 부른다. 그래서 항상 새 트랜잭션을 연다. Redis 삭제 실패는 삼킨다 —
     * 사본은 7일 뒤 스스로 사라지고, 원문 해시가 다르면 쓰이지 않는다.
     *
     * @return 지운 DB 행 수
     */
    @Transactional(
            transactionManager = "metaTransactionManager",
            propagation = Propagation.REQUIRES_NEW)
    public int deleteTranslationCaches(ContentType contentType, Collection<Long> contentIds) {
        if (contentType == null || contentIds == null) {
            return 0;
        }
        List<Long> ids = contentIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return 0;
        }
        Set<String> defaultTargets = new LinkedHashSet<>();
        for (SupportedLocale locale : SupportedLocale.values()) {
            defaultTargets.add(ContentLocaleResolver.translationTarget(locale.getCode()));
        }

        int deletedRows = 0;
        for (int from = 0; from < ids.size(); from += DELETE_CHUNK_SIZE) {
            List<Long> chunk = ids.subList(from, Math.min(from + DELETE_CHUNK_SIZE, ids.size()));
            Map<Long, Set<String>> targetsById = new LinkedHashMap<>();
            for (Long id : chunk) {
                targetsById.put(id, new LinkedHashSet<>(defaultTargets));
            }
            for (ContentTranslation row :
                    translationRepository.findByContentTypeAndContentIdIn(contentType, chunk)) {
                Set<String> targets = targetsById.get(row.getContentId());
                if (targets != null) {
                    targets.add(row.getTargetLocale());
                }
            }
            deletedRows +=
                    translationRepository.deleteByContentTypeAndContentIdIn(contentType, chunk);
            deleteRedisKeys(contentType, targetsById);
        }
        return deletedRows;
    }

    /**
     * LUT-947: 이 종류에서 {@code before} 보다 먼저 만든 번역문 행을 지운다 — 원문을 확인할 수 없는 탑 채팅 번역문 정리용(Redis 사본은 7일
     * TTL 로 이미 사라진 뒤다).
     *
     * @return 지운 DB 행 수
     */
    @Transactional(transactionManager = "metaTransactionManager")
    public int deleteTranslationsCreatedBefore(ContentType contentType, LocalDateTime before) {
        return translationRepository.deleteByContentTypeAndCreatedAtBefore(contentType, before);
    }

    private void deleteRedisKeys(ContentType contentType, Map<Long, Set<String>> targetsById) {
        List<String> keys = new ArrayList<>();
        targetsById.forEach(
                (contentId, targetLocales) -> {
                    for (String targetLocale : targetLocales) {
                        for (String fieldName : List.of(FIELD_TITLE, FIELD_CONTENT)) {
                            keys.add(
                                    buildCacheKey(contentType, contentId, fieldName, targetLocale));
                            keys.add(
                                    LEGACY_CACHE_KEY_PREFIX
                                            + keySuffix(
                                                    contentType,
                                                    contentId,
                                                    fieldName,
                                                    targetLocale));
                        }
                    }
                });
        try {
            redisTemplate.delete(keys);
        } catch (Exception e) {
            log.warn(
                    "Redis 캐시 삭제 실패: contentType={}, contentIds={}, error={}",
                    contentType,
                    targetsById.keySet(),
                    e.getMessage());
        }
    }

    /** Redis 캐시 키: translation:v2:{contentType}:{contentId}:{fieldName}:{targetLocale} */
    private String buildCacheKey(
            ContentType contentType, Long contentId, String fieldName, String targetLocale) {
        return CACHE_KEY_PREFIX + keySuffix(contentType, contentId, fieldName, targetLocale);
    }

    private static String keySuffix(
            ContentType contentType, Long contentId, String fieldName, String targetLocale) {
        return contentType.name() + ":" + contentId + ":" + fieldName + ":" + targetLocale;
    }

    /** SHA-256 해시 계산 */
    private String computeHash(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 알고리즘을 사용할 수 없습니다.", e);
        }
    }
}
