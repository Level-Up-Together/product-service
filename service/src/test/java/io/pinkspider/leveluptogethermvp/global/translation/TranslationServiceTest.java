package io.pinkspider.leveluptogethermvp.global.translation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.global.translation.ContentLanguageDetector;
import io.pinkspider.global.translation.GoogleTranslationConfig;
import io.pinkspider.global.translation.GoogleTranslationFeignClient;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.GoogleTranslationRequest;
import io.pinkspider.global.translation.dto.GoogleTranslationResponse;
import io.pinkspider.global.translation.dto.GoogleTranslationResponse.Translation;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.entity.ContentTranslation;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.enums.SupportedLocale;
import io.pinkspider.global.translation.repository.ContentTranslationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
@DisplayName("TranslationService 테스트")
class TranslationServiceTest {

    private static final String KO_CONTENT = "이것은 테스트 콘텐츠입니다.";
    private static final String KO_CONTENT_2 = "두 번째 피드 내용입니다.";
    private static final String EN_CONTENT = "This is already English text.";

    @Mock private GoogleTranslationFeignClient translationClient;

    @Mock private ContentTranslationRepository translationRepository;

    @Mock private RedisTemplate<String, Object> redisTemplate;

    @Mock private ValueOperations<String, Object> valueOperations;

    @InjectMocks private TranslationService translationService;

    @BeforeEach
    void setUp() {
        TestReflectionUtils.setField(translationService, "translationEnabled", true);
        TestReflectionUtils.setField(translationService, "apiKey", "test-api-key");
    }

    // ===== helpers =====

    private static String hash(String text) throws Exception {
        return HexFormat.of()
                .formatHex(
                        MessageDigest.getInstance("SHA-256")
                                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static GoogleTranslationResponse response(Translation... translations) {
        return new GoogleTranslationResponse(
                new GoogleTranslationResponse.TranslationData(List.of(translations)));
    }

    private void givenRedisMiss() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
    }

    private void givenGoogle(GoogleTranslationResponse response) {
        when(translationClient.translate(eq("test-api-key"), any(GoogleTranslationRequest.class)))
                .thenReturn(response);
    }

    /** 요청 텍스트마다 "T:" 를 붙이고 감지 언어를 정해 돌려준다 */
    private void givenGoogleEcho(String detected) {
        when(translationClient.translate(eq("test-api-key"), any(GoogleTranslationRequest.class)))
                .thenAnswer(
                        inv -> {
                            GoogleTranslationRequest req = inv.getArgument(1);
                            return new GoogleTranslationResponse(
                                    new GoogleTranslationResponse.TranslationData(
                                            req.getQueries().stream()
                                                    .map(q -> new Translation("T:" + q, detected))
                                                    .toList()));
                        });
    }

    private ContentTranslation row(
            Long contentId, String target, String source, String originalHash, String text) {
        return ContentTranslation.builder()
                .contentType(ContentType.FEED)
                .contentId(contentId)
                .fieldName("content")
                .sourceLocale(source)
                .targetLocale(target)
                .originalHash(originalHash)
                .translatedText(text)
                .build();
    }

    private ContentTranslation savedRow() {
        ArgumentCaptor<ContentTranslation> captor =
                ArgumentCaptor.forClass(ContentTranslation.class);
        verify(translationRepository).save(captor.capture());
        return captor.getValue();
    }

    private TranslationInfo translateOne(String content, String source, String target) {
        return translationService.translateContent(
                ContentType.FEED, 1L, null, content, source, target);
    }

    @Nested
    @DisplayName("번역하지 않는 경우")
    class NotTranslated {

        @Test
        @DisplayName("번역이 꺼져 있으면 모든 항목을 원문 언어만 담아 돌려준다")
        void disabled() {
            TestReflectionUtils.setField(translationService, "translationEnabled", false);

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, KO_CONTENT, "ko"),
                                    new BatchItem(2L, null, KO_CONTENT_2)),
                            "en");

            assertThat(result.get(1L).isTranslated()).isFalse();
            assertThat(result.get(1L).getSourceLocale()).isEqualTo("ko");
            assertThat(result.get(2L).getSourceLocale()).isNull();
            verifyNoInteractions(translationClient, redisTemplate, translationRepository);
        }

        @Test
        @DisplayName("Google 지원 목록 밖·정규화되지 않은 대상 언어 (LUT-895 — 4개 밖이어도 목록 안이면 번역한다)")
        void unsupportedTarget() {
            TranslationInfo result = translateOne(KO_CONTENT, "ko", "xx");
            assertThat(translateOne(KO_CONTENT, "ko", "es-MX").isTranslated()).isFalse();
            assertThat(translateOne(KO_CONTENT, "ko", null).isTranslated()).isFalse();

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            verifyNoInteractions(translationClient);
        }

        @Test
        @DisplayName("LUT-893: 제목도 본문도 글자가 2개 미만이면(1글자·이모지만·숫자만·기호만·공백·없음) 번역하지 않는다")
        void notEnoughLetters() {
            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, "가"),
                                    new BatchItem(2L, null, "😀😀😀"),
                                    new BatchItem(3L, null, "1234567890"),
                                    new BatchItem(4L, "!!??", null),
                                    new BatchItem(5L, "😀", "ㅎ", "ko"),
                                    new BatchItem(6L, "   ", "   "),
                                    new BatchItem(7L, null, null)),
                            "en");

            assertThat(result).hasSize(7);
            assertThat(result.values()).noneMatch(TranslationInfo::isTranslated);
            assertThat(result.get(5L).getSourceLocale()).isEqualTo("ko");
            verifyNoInteractions(translationClient, redisTemplate, translationRepository);
        }

        @Test
        @DisplayName("항목이 비었거나 null 이면 빈 Map")
        void emptyItems() {
            assertThat(translationService.translateContents(ContentType.FEED, List.of(), "en"))
                    .isEmpty();
            assertThat(translationService.translateContents(ContentType.FEED, null, "en"))
                    .isEmpty();
        }

        @Test
        @DisplayName("원문 언어 = 읽는 사람 언어 → 캐시도 Google 도 보지 않는다 (한국어 글 → 한국어 독자)")
        void sameLanguageSkipsEverything() {
            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, "제목입니다", KO_CONTENT, "ko"),
                                    new BatchItem(2L, null, KO_CONTENT_2, "ko-KR")),
                            "ko");

            assertThat(result.get(1L).isTranslated()).isFalse();
            assertThat(result.get(1L).getSourceLocale()).isEqualTo("ko");
            assertThat(result.get(2L).getSourceLocale()).isEqualTo("ko-KR");
            verify(translationClient, times(0)).translate(anyString(), any());
            verifyNoInteractions(redisTemplate, translationRepository);
        }
    }

    @Nested
    @DisplayName("짧은 글 — 글자 2개 이상이면 번역 (LUT-893)")
    class ShortText {

        private static final String TITLE = "아침 운동";

        private ContentTranslation titleRow(Long contentId, String source, String originalHash) {
            return ContentTranslation.builder()
                    .contentType(ContentType.FEED)
                    .contentId(contentId)
                    .fieldName("title")
                    .sourceLocale(source)
                    .targetLocale("en")
                    .originalHash(originalHash)
                    .translatedText("Morning workout")
                    .build();
        }

        @Test
        @DisplayName("2글자 한국어 댓글·ㅋㅋ 도 번역한다")
        void twoLetterContentIsTranslated() {
            givenRedisMiss();
            givenGoogleEcho("ko");

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED_COMMENT,
                            List.of(
                                    new BatchItem(1L, null, "좋아", "ko"),
                                    new BatchItem(2L, null, "ㅋㅋ")),
                            "en");

            assertThat(result.get(1L).isTranslated()).isTrue();
            assertThat(result.get(1L).getContent()).isEqualTo("T:좋아");
            assertThat(result.get(2L).isTranslated()).isTrue();
            assertThat(result.get(2L).getSourceLocale()).isEqualTo("ko");
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getQueries()).containsExactly("좋아", "ㅋㅋ");
        }

        @Test
        @DisplayName("짧은 한국어 + 한국어 독자 → 저장 때 ko 로 판정돼 캐시도 Google 도 보지 않는다 (Google 0회)")
        void shortKoreanForKoreanReaderSkipsGoogle() {
            String commentSource = ContentLanguageDetector.detect("좋아요");
            String feedSource = ContentLanguageDetector.detect(TITLE, "👍");
            assertThat(commentSource).isEqualTo("ko");
            assertThat(feedSource).isEqualTo("ko");

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, "좋아요", commentSource),
                                    new BatchItem(2L, TITLE, "👍", feedSource)),
                            "ko");

            assertThat(result.values()).noneMatch(TranslationInfo::isTranslated);
            verify(translationClient, times(0)).translate(anyString(), any());
            verifyNoInteractions(redisTemplate, translationRepository);
        }

        @Test
        @DisplayName("제목만 기준을 넘으면 제목만 번역하고 content 는 원문 본문 그대로 (이모지·없음·빈 문자열)")
        void titleOnlyTranslatesTitleAndKeepsOriginalContent() throws Exception {
            givenRedisMiss();
            givenGoogleEcho("ko");

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, TITLE, "👍", "ko"),
                                    new BatchItem(2L, TITLE, null, "ko"),
                                    new BatchItem(3L, TITLE, "", "ko")),
                            "en");

            TranslationInfo emoji = result.get(1L);
            assertThat(emoji.isTranslated()).isTrue();
            assertThat(emoji.getTitle()).isEqualTo("T:" + TITLE);
            assertThat(emoji.getContent()).isEqualTo("👍");
            assertThat(emoji.getSourceLocale()).isEqualTo("ko");
            assertThat(emoji.getTargetLocale()).isEqualTo("en");
            assertThat(result.get(2L).isTranslated()).isTrue();
            assertThat(result.get(2L).getContent()).isNull();
            assertThat(result.get(3L).getContent()).isEmpty();

            // 본문은 Google 에도 캐시에도 보내지 않는다
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getQueries()).containsExactly(TITLE, TITLE, TITLE);
            verify(valueOperations, never()).get("translation:v2:FEED:1:content:en");
            verify(valueOperations)
                    .set(
                            eq("translation:v2:FEED:1:title:en"),
                            eq(hash(TITLE) + "|ko|T:" + TITLE),
                            any(Duration.class));
            ArgumentCaptor<ContentTranslation> saved =
                    ArgumentCaptor.forClass(ContentTranslation.class);
            verify(translationRepository, times(3)).save(saved.capture());
            assertThat(saved.getAllValues()).allMatch(row -> "title".equals(row.getFieldName()));
        }

        @Test
        @DisplayName("제목만 번역하는 글의 원문 언어를 모르면 Google 이 제목에서 감지한 값을 쓴다")
        void titleOnlyUnknownSourceUsesTitleDetection() {
            givenRedisMiss();
            givenGoogleEcho("ko");

            TranslationInfo result =
                    translationService.translateContent(
                            ContentType.FEED, 1L, TITLE, "👍", null, "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            assertThat(savedRow().getSourceLocale()).isEqualTo("ko");
            verify(translationRepository)
                    .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                            eq(ContentType.FEED), eq("title"), anyCollection());
            verify(translationRepository, never())
                    .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                            any(), eq("content"), anyCollection());
        }

        @Test
        @DisplayName("원문 언어를 모르는 글이 섞이면 본문 행·제목 행에서 감지값을 따로 찾고, 같은 언어면 Google 없이 건너뛴다")
        void storedDetectionPerPrimaryField() throws Exception {
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    eq(ContentType.FEED), eq("content"), anyCollection()))
                    .thenReturn(List.of(row(1L, "en", "ko", hash(KO_CONTENT), "This is...")));
            when(translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    eq(ContentType.FEED), eq("title"), anyCollection()))
                    .thenReturn(
                            List.of(
                                    titleRow(2L, "ja", "otherhash"),
                                    titleRow(2L, "ko", hash(TITLE))));

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, KO_CONTENT),
                                    new BatchItem(2L, TITLE, "👍")),
                            "ko");

            assertThat(result.get(1L).isTranslated()).isFalse();
            assertThat(result.get(1L).getSourceLocale()).isEqualTo("ko");
            assertThat(result.get(2L).isTranslated()).isFalse();
            assertThat(result.get(2L).getSourceLocale()).isEqualTo("ko");
            verifyNoInteractions(translationClient);
        }

        @Test
        @DisplayName("제목만 번역하는 글의 제목 캐시 히트 → Google 없음, 원문 언어는 제목 캐시 값")
        void titleOnlyCacheHit() throws Exception {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get("translation:v2:FEED:1:title:en"))
                    .thenReturn(hash(TITLE) + "|ko|Morning workout");

            TranslationInfo result =
                    translationService.translateContent(
                            ContentType.FEED, 1L, TITLE, "👍", null, "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getTitle()).isEqualTo("Morning workout");
            assertThat(result.getContent()).isEqualTo("👍");
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            verifyNoInteractions(translationClient, translationRepository);
        }

        @Test
        @DisplayName("제목만 번역하는데 결과가 원문과 같거나 Google 결과가 없으면 번역 안 됨")
        void titleOnlyNotTranslated() {
            givenRedisMiss();
            givenGoogle(response(new Translation(TITLE, null)));

            TranslationInfo same =
                    translationService.translateContent(
                            ContentType.FEED, 1L, TITLE, "👍", "ja", "en");

            assertThat(same.isTranslated()).isFalse();
            assertThat(same.getSourceLocale()).isEqualTo("ja");

            givenGoogle(response());
            TranslationInfo missing =
                    translationService.translateContent(
                            ContentType.FEED, 2L, TITLE, "👍", "ja", "en");
            assertThat(missing.isTranslated()).isFalse();
        }

        @Test
        @DisplayName("본문만 기준을 넘으면 지금처럼 본문을 번역하고 제목은 있는 대로 함께 번역한다")
        void contentOnlyEligibleKeepsTitleBehavior() {
            givenRedisMiss();
            givenGoogleEcho("ko");

            TranslationInfo result =
                    translationService.translateContent(
                            ContentType.GUILD_POST, 1L, "🔥", "좋아요", "ko", "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getTitle()).isEqualTo("T:🔥");
            assertThat(result.getContent()).isEqualTo("T:좋아요");
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getQueries()).containsExactly("🔥", "좋아요");
        }
    }

    @Nested
    @DisplayName("원문 언어를 아는 글")
    class KnownSource {

        @Test
        @DisplayName("한국어 글 → 영어 독자: Google 을 불러 번역하고 실제 원문 언어(ko)를 담는다")
        void englishReaderGetsTranslation() throws Exception {
            givenRedisMiss();
            givenGoogle(response(new Translation("This is a test content.", "ko")));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getContent()).isEqualTo("This is a test content.");
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            assertThat(result.getTargetLocale()).isEqualTo("en");
            ContentTranslation saved = savedRow();
            assertThat(saved.getSourceLocale()).isEqualTo("ko");
            assertThat(saved.getTargetLocale()).isEqualTo("en");
            assertThat(saved.getOriginalHash()).isEqualTo(hash(KO_CONTENT));
            verify(valueOperations)
                    .set(
                            eq("translation:v2:FEED:1:content:en"),
                            eq(hash(KO_CONTENT) + "|ko|This is a test content."),
                            any(Duration.class));
        }

        @Test
        @DisplayName("Google 감지값이 없으면 글에 저장된 원문 언어로 캐시 행을 남긴다")
        void fallsBackToKnownSourceWhenGoogleDetectsNothing() {
            givenRedisMiss();
            givenGoogle(response(new Translation("This is a test content.", null)));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.getSourceLocale()).isEqualTo("ko");
            assertThat(savedRow().getSourceLocale()).isEqualTo("ko");
        }

        @Test
        @DisplayName("Redis 캐시(원문 해시 일치) → Google 호출 없음")
        void redisHit() throws Exception {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get("translation:v2:FEED:1:content:en"))
                    .thenReturn(hash(KO_CONTENT) + "|ko|Cached.");

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getContent()).isEqualTo("Cached.");
            verifyNoInteractions(translationClient, translationRepository);
        }

        @Test
        @DisplayName("Redis 값의 원문 해시가 다르면(글이 고쳐짐) 미스 → DB → Google")
        void redisStaleHashIsMiss() {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(anyString())).thenReturn("oldhash|ko|Old translation.");
            givenGoogle(response(new Translation("New translation.", "ko")));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.getContent()).isEqualTo("New translation.");
            verify(translationClient).translate(anyString(), any());
        }

        @Test
        @DisplayName("구분자가 없는 Redis 값(옛 형식)은 미스")
        void redisMalformedIsMiss() {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(anyString())).thenReturn("Just text", "only|one");
            givenGoogleEcho("ko");

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, KO_CONTENT, "ko"),
                                    new BatchItem(2L, null, KO_CONTENT_2, "ko")),
                            "en");

            assertThat(result.get(1L).getContent()).isEqualTo("T:" + KO_CONTENT);
            assertThat(result.get(2L).getContent()).isEqualTo("T:" + KO_CONTENT_2);
        }

        @Test
        @DisplayName("DB 캐시 히트 → Redis 를 새 형식으로 채우고 Google 호출 없음")
        void dbHitBackfillsRedis() throws Exception {
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndContentIdAndFieldNameAndTargetLocaleAndOriginalHash(
                                    ContentType.FEED, 1L, "content", "en", hash(KO_CONTENT)))
                    .thenReturn(Optional.of(row(1L, "en", "ko", hash(KO_CONTENT), "From DB.")));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.getContent()).isEqualTo("From DB.");
            verify(valueOperations)
                    .set(
                            eq("translation:v2:FEED:1:content:en"),
                            eq(hash(KO_CONTENT) + "|ko|From DB."),
                            any(Duration.class));
            verifyNoInteractions(translationClient);
        }

        @Test
        @DisplayName("원문 언어를 알면 번역 캐시의 감지값을 찾지 않는다")
        void knownSourceDoesNotLookUpDetections() {
            givenRedisMiss();
            givenGoogleEcho("ko");

            translateOne(KO_CONTENT, "ko", "ja");

            verify(translationRepository, never())
                    .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                            any(), any(), anyCollection());
        }

        @Test
        @DisplayName("제목과 내용 미스는 Google 1회로 묶는다")
        void titleAndContentInOneCall() {
            givenRedisMiss();
            givenGoogleEcho("ko");

            TranslationInfo result =
                    translationService.translateContent(
                            ContentType.GUILD_POST, 1L, "제목입니다", KO_CONTENT, "ko", "en");

            assertThat(result.getTitle()).isEqualTo("T:제목입니다");
            assertThat(result.getContent()).isEqualTo("T:" + KO_CONTENT);
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getQueries()).containsExactly("제목입니다", KO_CONTENT);
            verify(translationRepository, times(2)).save(any(ContentTranslation.class));
        }

        @Test
        @DisplayName("제목이 캐시에 있으면 내용만 Google 에 보낸다, 공백 제목은 무시")
        void cachedTitleAndBlankTitle() throws Exception {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get("translation:v2:GUILD_POST:1:title:en"))
                    .thenReturn(hash("제목입니다") + "||Cached title");
            when(valueOperations.get("translation:v2:GUILD_POST:1:content:en")).thenReturn(null);
            when(valueOperations.get("translation:v2:GUILD_POST:2:content:en")).thenReturn(null);
            givenGoogleEcho("ko");

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.GUILD_POST,
                            List.of(
                                    new BatchItem(1L, "제목입니다", KO_CONTENT, "ko"),
                                    new BatchItem(2L, "   ", KO_CONTENT_2, "ko")),
                            "en");

            assertThat(result.get(1L).getTitle()).isEqualTo("Cached title");
            assertThat(result.get(1L).getContent()).isEqualTo("T:" + KO_CONTENT);
            assertThat(result.get(2L).getTitle()).isNull();
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getQueries()).containsExactly(KO_CONTENT, KO_CONTENT_2);
        }

        @Test
        @DisplayName("번역 결과가 원문과 같으면 notTranslated")
        void sameAsOriginal() throws Exception {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(anyString()))
                    .thenReturn(hash(KO_CONTENT) + "|ko|" + KO_CONTENT);

            TranslationInfo result = translateOne(KO_CONTENT, "ja", "en");

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("ja");
        }

        @Test
        @DisplayName("미스가 100건을 넘으면 청크 단위로 Google 을 여러 번 부른다")
        void chunksLargeBatches() {
            givenRedisMiss();
            givenGoogleEcho("ko");
            List<BatchItem> items = new ArrayList<>();
            for (long i = 1; i <= 101; i++) {
                items.add(new BatchItem(i, null, "피드 내용 번호 " + i + " 입니다.", "ko"));
            }

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(ContentType.FEED, items, "en");

            assertThat(result).hasSize(101);
            assertThat(result.get(101L).getContent()).isEqualTo("T:피드 내용 번호 101 입니다.");
            verify(translationClient, times(2))
                    .translate(eq("test-api-key"), any(GoogleTranslationRequest.class));
        }
    }

    @Nested
    @DisplayName("원문 언어를 모르는 글")
    class UnknownSource {

        @Test
        @DisplayName("Google 감지값을 응답·번역 캐시 행(source_locale)에 남긴다")
        void storesDetectedSource() {
            givenRedisMiss();
            givenGoogle(response(new Translation("This is a test content.", "ko")));

            TranslationInfo result = translateOne(KO_CONTENT, null, "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            assertThat(savedRow().getSourceLocale()).isEqualTo("ko");
        }

        @Test
        @DisplayName("두 번째부터는 저장된 감지값이 읽는 사람 언어와 같으면 Google 없이 건너뛴다")
        void storedDetectionSameLanguageSkipsGoogle() throws Exception {
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    eq(ContentType.FEED), eq("content"), anyCollection()))
                    .thenReturn(List.of(row(1L, "en", "ko", hash(KO_CONTENT), "This is...")));

            TranslationInfo result = translateOne(KO_CONTENT, null, "ko");

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            verifyNoInteractions(translationClient);
            verify(translationRepository, never()).save(any());
        }

        @Test
        @DisplayName("저장된 감지값이 다른 언어면 Google 을 부르고 그 값을 원문 언어로 쓴다")
        void storedDetectionOtherLanguageTranslates() throws Exception {
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    eq(ContentType.FEED), eq("content"), anyCollection()))
                    .thenReturn(List.of(row(1L, "en", "ko", hash(KO_CONTENT), "This is...")));
            givenGoogle(response(new Translation("これはテストです。", null)));

            TranslationInfo result = translateOne(KO_CONTENT, null, "ja");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            // Google 이 감지값을 주지 않으면 알고 있던 값(저장된 감지값)으로 남긴다
            assertThat(savedRow().getSourceLocale()).isEqualTo("ko");
        }

        @Test
        @DisplayName("원문 해시가 다른 감지 행·다른 글의 행은 쓰지 않고, 같은 글의 첫 행만 쓴다")
        void ignoresStaleOrForeignDetections() throws Exception {
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    eq(ContentType.FEED), eq("content"), anyCollection()))
                    .thenReturn(
                            List.of(
                                    row(1L, "ja", "ja", "otherhash", "..."),
                                    row(99L, "ja", "en", hash(KO_CONTENT), "..."),
                                    row(2L, "ja", "ko", hash(KO_CONTENT_2), "..."),
                                    row(2L, "ar", "en", hash(KO_CONTENT_2), "...")));
            givenGoogleEcho("ko");

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, KO_CONTENT),
                                    new BatchItem(2L, null, KO_CONTENT_2)),
                            "ko");

            // 1: 감지 행이 옛 원문 → Google 이 ko 로 감지 → 같은 언어라 번역 안 됨
            assertThat(result.get(1L).isTranslated()).isFalse();
            assertThat(result.get(1L).getSourceLocale()).isEqualTo("ko");
            // 2: 같은 글의 첫 행(ko) → Google 없이 건너뜀
            assertThat(result.get(2L).getSourceLocale()).isEqualTo("ko");
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getQueries()).containsExactly(KO_CONTENT);
        }

        @Test
        @DisplayName("Google 이 읽는 사람 언어로 감지하면 결과 글자가 조금 달라도 번역 안 됨 (영어 글 → 영어 독자)")
        void googleDetectsTargetLanguage() {
            givenRedisMiss();
            givenGoogle(response(new Translation("This is already English text!", "en")));

            TranslationInfo result = translateOne(EN_CONTENT, null, "en");

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("en");
            assertThat(savedRow().getSourceLocale()).isEqualTo("en");
        }

        @Test
        @DisplayName("캐시 행의 원문 언어가 읽는 사람 언어와 같으면 번역 안 됨")
        void cachedSourceSameAsTarget() throws Exception {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(anyString())).thenReturn(hash(EN_CONTENT) + "|en|Changed.");

            TranslationInfo result = translateOne(EN_CONTENT, null, "en");

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("en");
            verifyNoInteractions(translationClient, translationRepository);
        }

        @Test
        @DisplayName("원문 언어가 없는 옛 DB 행 → 감지값을 찾아 보고, 없으면 번역문만 쓴다")
        void legacyRowWithoutSource() throws Exception {
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndContentIdAndFieldNameAndTargetLocaleAndOriginalHash(
                                    any(), any(), any(), any(), any()))
                    .thenReturn(Optional.of(row(1L, "en", null, hash(KO_CONTENT), "From DB.")));

            TranslationInfo result = translateOne(KO_CONTENT, null, "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getSourceLocale()).isNull();
            verify(translationRepository)
                    .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                            eq(ContentType.FEED), eq("content"), anyCollection());
            verify(valueOperations)
                    .set(anyString(), eq(hash(KO_CONTENT) + "||From DB."), any(Duration.class));
            verifyNoInteractions(translationClient);
        }

        @Test
        @DisplayName("감지값 조회가 실패해도 Google 로 번역한다")
        void detectionLookupFailure() {
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    any(), any(), anyCollection()))
                    .thenThrow(new RuntimeException("db down"));
            givenGoogle(response(new Translation("Translated.", "ko")));

            TranslationInfo result = translateOne(KO_CONTENT, null, "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
        }

        @Test
        @DisplayName("Google 감지값 정리 — und·공백은 모름, 10자 초과는 자르고, 지역 표기는 그대로")
        void normalizesDetectedValue() {
            givenRedisMiss();
            givenGoogle(
                    response(
                            new Translation("One.", "und"),
                            new Translation("Two.", "  "),
                            new Translation("Three.", "abcdefghijkl"),
                            new Translation("Four.", "zh-TW")));

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, "첫 번째 피드 내용입니다."),
                                    new BatchItem(2L, null, KO_CONTENT_2),
                                    new BatchItem(3L, null, "세 번째 피드 내용입니다."),
                                    new BatchItem(4L, null, "我今天完成了跑步训练")),
                            "en");

            assertThat(result.get(1L).getSourceLocale()).isNull();
            assertThat(result.get(2L).getSourceLocale()).isNull();
            assertThat(result.get(3L).getSourceLocale()).isEqualTo("abcdefghij");
            assertThat(result.get(4L).getSourceLocale()).isEqualTo("zh-TW");
            assertThat(result.get(4L).isTranslated()).isTrue();
        }
    }

    @Nested
    @DisplayName("4개 밖 대상 언어 — 기기·브라우저 언어 (LUT-895)")
    class ForeignTarget {

        @Test
        @DisplayName("한국어 글 → 스페인어 독자: Google 에 es 로 보내고 캐시도 es 로 남긴다")
        void spanishReader() throws Exception {
            givenRedisMiss();
            givenGoogle(response(new Translation("Este es un contenido de prueba.", "ko")));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "es");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getContent()).isEqualTo("Este es un contenido de prueba.");
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            assertThat(result.getTargetLocale()).isEqualTo("es");
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getTargetLanguage()).isEqualTo("es");
            assertThat(savedRow().getTargetLocale()).isEqualTo("es");
            verify(valueOperations)
                    .set(
                            eq("translation:v2:FEED:1:content:es"),
                            eq(hash(KO_CONTENT) + "|ko|Este es un contenido de prueba."),
                            any(Duration.class));
        }

        @Test
        @DisplayName("번체 중국어 독자는 zh-TW 그대로 보낸다")
        void traditionalChineseReader() {
            givenRedisMiss();
            givenGoogleEcho("ko");

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "zh-TW");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getTargetLocale()).isEqualTo("zh-TW");
            ArgumentCaptor<GoogleTranslationRequest> captor =
                    ArgumentCaptor.forClass(GoogleTranslationRequest.class);
            verify(translationClient).translate(eq("test-api-key"), captor.capture());
            assertThat(captor.getValue().getTargetLanguage()).isEqualTo("zh-TW");
        }

        @Test
        @DisplayName("원문이 스페인어(번역 캐시의 Google 감지값 es)인 글 + 스페인어 독자 → Google 을 부르지 않는다")
        void spanishPostForSpanishReaderSkipsGoogle() throws Exception {
            String spanish = "Hoy corrí cinco kilómetros con mis amigos.";
            givenRedisMiss();
            when(translationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    eq(ContentType.FEED), eq("content"), anyCollection()))
                    .thenReturn(List.of(row(1L, "en", "es", hash(spanish), "Today I ran 5 km.")));

            TranslationInfo result = translateOne(spanish, null, "es");

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("es");
            verifyNoInteractions(translationClient);
            verify(translationRepository, never()).save(any());
        }

        @Test
        @DisplayName("Google 이 대상 언어를 거절하면(400) 그 요청은 번역 안 됨 — 예외를 내지 않는다")
        void googleRejectsTarget() {
            givenRedisMiss();
            when(translationClient.translate(anyString(), any(GoogleTranslationRequest.class)))
                    .thenThrow(
                            new GoogleTranslationConfig.GoogleTranslationException(
                                    "잘못된 요청입니다. 번역할 텍스트 또는 언어 코드를 확인하세요."));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "haw");

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
            verify(translationRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("실패 처리")
    class Failures {

        @Test
        @DisplayName("API Key 가 비었거나 null 이면 Google 없이 notTranslated")
        void missingApiKey() {
            givenRedisMiss();
            TestReflectionUtils.setField(translationService, "apiKey", "  ");
            assertThat(translateOne(KO_CONTENT, "ko", "en").isTranslated()).isFalse();

            TestReflectionUtils.setField(translationService, "apiKey", null);
            assertThat(translateOne(KO_CONTENT, "ko", "en").isTranslated()).isFalse();

            verifyNoInteractions(translationClient);
        }

        @Test
        @DisplayName("Google API 예외 → notTranslated (원문 언어는 유지)")
        void googleException() {
            givenRedisMiss();
            when(translationClient.translate(anyString(), any(GoogleTranslationRequest.class)))
                    .thenThrow(new RuntimeException("API 오류"));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.isTranslated()).isFalse();
            assertThat(result.getSourceLocale()).isEqualTo("ko");
        }

        @Test
        @DisplayName("Google 결과가 없거나 null·개수 부족이면 그 항목은 notTranslated, 저장 없음")
        void missingTranslations() {
            givenRedisMiss();
            List<Translation> translations = new ArrayList<>();
            translations.add(null);
            translations.add(new Translation(null, "ko"));
            when(translationClient.translate(anyString(), any(GoogleTranslationRequest.class)))
                    .thenReturn(
                            new GoogleTranslationResponse(
                                    new GoogleTranslationResponse.TranslationData(translations)),
                            new GoogleTranslationResponse(null));

            Map<Long, TranslationInfo> result =
                    translationService.translateContents(
                            ContentType.FEED,
                            List.of(
                                    new BatchItem(1L, null, KO_CONTENT, "ko"),
                                    new BatchItem(2L, null, KO_CONTENT_2, "ko"),
                                    new BatchItem(3L, null, "세 번째 피드 내용입니다.", "ko")),
                            "en");
            TranslationInfo second = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.values()).noneMatch(TranslationInfo::isTranslated);
            assertThat(second.isTranslated()).isFalse();
            verify(translationRepository, never()).save(any());
        }

        @Test
        @DisplayName("Redis 조회·저장 예외는 삼키고 DB 로 진행")
        void redisFailures() throws Exception {
            when(redisTemplate.opsForValue()).thenThrow(new RuntimeException("redis down"));
            when(translationRepository
                            .findByContentTypeAndContentIdAndFieldNameAndTargetLocaleAndOriginalHash(
                                    any(), any(), any(), any(), any()))
                    .thenReturn(Optional.of(row(1L, "en", "ko", hash(KO_CONTENT), "From DB.")));

            TranslationInfo result = translateOne(KO_CONTENT, "ko", "en");

            assertThat(result.getContent()).isEqualTo("From DB.");
        }
    }

    @Nested
    @DisplayName("번역 캐시 저장")
    class SaveCache {

        @Test
        @DisplayName("같은 (글, 필드, 대상 언어) 행이 있으면 원문 해시·원문 언어·번역문을 바꿔 명시적으로 저장한다")
        void updatesExistingRow() throws Exception {
            givenRedisMiss();
            ContentTranslation existing = row(1L, "en", null, "old", "Old.");
            when(translationRepository.findByContentTypeAndContentIdAndFieldNameAndTargetLocale(
                            ContentType.FEED, 1L, "content", "en"))
                    .thenReturn(Optional.of(existing));
            givenGoogle(response(new Translation("New.", "ko")));

            translateOne(KO_CONTENT, null, "en");

            assertThat(existing.getOriginalHash()).isEqualTo(hash(KO_CONTENT));
            assertThat(existing.getSourceLocale()).isEqualTo("ko");
            assertThat(existing.getTranslatedText()).isEqualTo("New.");
            verify(translationRepository).save(existing);
        }

        @Test
        @DisplayName("동시 저장(유니크 위반)·그 밖의 DB 실패는 삼키고 번역은 돌려준다")
        void swallowsSaveFailures() {
            givenRedisMiss();
            when(translationRepository.save(any(ContentTranslation.class)))
                    .thenThrow(new DataIntegrityViolationException("dup"))
                    .thenThrow(new RuntimeException("db down"));
            givenGoogleEcho("ko");

            TranslationInfo result =
                    translationService.translateContent(
                            ContentType.GUILD_POST, 1L, "제목입니다", KO_CONTENT, "ko", "en");

            assertThat(result.isTranslated()).isTrue();
            assertThat(result.getTitle()).isEqualTo("T:제목입니다");
            verify(translationRepository, times(2)).save(any(ContentTranslation.class));
        }
    }

    @Nested
    @DisplayName("deleteTranslationCache / deleteTranslationCaches (LUT-947)")
    class DeleteCache {

        @Test
        @DisplayName("글 하나: DB 와 모든 언어의 Redis 키(새·옛 형식)를 지운다")
        @SuppressWarnings("unchecked")
        void deletesDbAndRedisKeys() {
            translationService.deleteTranslationCache(ContentType.FEED, 7L);

            verify(translationRepository)
                    .deleteByContentTypeAndContentIdIn(ContentType.FEED, List.of(7L));
            ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
            verify(redisTemplate).delete(captor.capture());
            assertThat(captor.getValue())
                    .hasSize(SupportedLocale.values().length * 4)
                    .contains(
                            "translation:v2:FEED:7:title:en",
                            "translation:v2:FEED:7:content:ja",
                            "translation:FEED:7:content:ko");
        }

        @Test
        @DisplayName("LUT-895: DB 행에 있는 기본 언어 밖 대상 언어(es·zh-TW)의 Redis 키도 지운다")
        @SuppressWarnings("unchecked")
        void deletesForeignTargetKeys() {
            when(translationRepository.findByContentTypeAndContentIdIn(
                            ContentType.FEED, List.of(7L)))
                    .thenReturn(
                            List.of(
                                    row(7L, "es", "ko", "h", "Hola."),
                                    row(7L, "zh-TW", "ko", "h", "你好。"),
                                    row(7L, "en", "ko", "h", "Hello.")));

            translationService.deleteTranslationCache(ContentType.FEED, 7L);

            ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
            verify(redisTemplate).delete(captor.capture());
            assertThat(captor.getValue())
                    .hasSize((SupportedLocale.values().length + 2) * 4)
                    .contains(
                            "translation:v2:FEED:7:content:es",
                            "translation:v2:FEED:7:title:zh-TW",
                            "translation:FEED:7:content:es");
        }

        @Test
        @DisplayName("여러 글: 글마다 그 글의 대상 언어 키만 더하고, 지운 행 수를 돌려준다")
        @SuppressWarnings("unchecked")
        void deletesSeveralContents() {
            when(translationRepository.findByContentTypeAndContentIdIn(
                            ContentType.GUILD_POST, List.of(1L, 2L)))
                    .thenReturn(List.of(row(2L, "es", "ko", "h", "Hola.")));
            when(translationRepository.deleteByContentTypeAndContentIdIn(
                            ContentType.GUILD_POST, List.of(1L, 2L)))
                    .thenReturn(3);

            int deleted =
                    translationService.deleteTranslationCaches(
                            ContentType.GUILD_POST, Arrays.asList(1L, null, 2L, 1L));

            assertThat(deleted).isEqualTo(3);
            ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
            verify(redisTemplate).delete(captor.capture());
            assertThat(captor.getValue())
                    .hasSize((SupportedLocale.values().length * 2 + 1) * 4)
                    .contains("translation:v2:GUILD_POST:2:content:es")
                    .doesNotContain("translation:v2:GUILD_POST:1:content:es");
        }

        @Test
        @DisplayName("500개씩 나눠 지운다")
        void deletesInChunks() {
            List<Long> ids = LongStream.rangeClosed(1, 501).boxed().toList();
            when(translationRepository.deleteByContentTypeAndContentIdIn(
                            eq(ContentType.FEED), anyCollection()))
                    .thenReturn(1);

            int deleted = translationService.deleteTranslationCaches(ContentType.FEED, ids);

            assertThat(deleted).isEqualTo(2);
            verify(translationRepository)
                    .deleteByContentTypeAndContentIdIn(ContentType.FEED, ids.subList(0, 500));
            verify(translationRepository)
                    .deleteByContentTypeAndContentIdIn(ContentType.FEED, List.of(501L));
        }

        @Test
        @DisplayName("종류·목록이 비었으면 아무것도 하지 않는다")
        void ignoresEmptyInput() {
            assertThat(translationService.deleteTranslationCaches(null, List.of(1L))).isZero();
            assertThat(translationService.deleteTranslationCaches(ContentType.FEED, null)).isZero();
            assertThat(
                            translationService.deleteTranslationCaches(
                                    ContentType.FEED, Arrays.asList((Long) null)))
                    .isZero();

            verifyNoInteractions(translationRepository, redisTemplate);
        }

        @Test
        @DisplayName("Redis 삭제 실패는 삼킨다")
        @SuppressWarnings("unchecked")
        void swallowsRedisFailure() {
            when(redisTemplate.delete(any(Collection.class)))
                    .thenThrow(new RuntimeException("redis down"));

            translationService.deleteTranslationCache(ContentType.FEED, 7L);

            verify(translationRepository)
                    .deleteByContentTypeAndContentIdIn(ContentType.FEED, List.of(7L));
        }

        @Test
        @DisplayName("기간이 지난 번역문 행을 종류별로 지운다 (탑 채팅 정리)")
        void deletesRowsCreatedBefore() {
            LocalDateTime before = LocalDateTime.of(2026, 12, 2, 0, 0);
            when(translationRepository.deleteByContentTypeAndCreatedAtBefore(
                            ContentType.TOWER_CHAT, before))
                    .thenReturn(4);

            assertThat(
                            translationService.deleteTranslationsCreatedBefore(
                                    ContentType.TOWER_CHAT, before))
                    .isEqualTo(4);
        }
    }

    @Nested
    @DisplayName("SupportedLocale")
    class SupportedLocaleTest {

        @Test
        @DisplayName("지원하는 언어 코드를 올바르게 확인")
        void shouldCheckSupportedLocale() {
            assertThat(SupportedLocale.isSupported("ko")).isTrue();
            assertThat(SupportedLocale.isSupported("en")).isTrue();
            assertThat(SupportedLocale.isSupported("ar")).isTrue();
            assertThat(SupportedLocale.isSupported("ja")).isTrue();
            assertThat(SupportedLocale.isSupported("zh")).isTrue(); // LUT-918: 5번째 기본 언어(간체)
            assertThat(SupportedLocale.isSupported("es")).isFalse();
        }

        @Test
        @DisplayName("Accept-Language 헤더에서 언어 코드 추출")
        void shouldExtractLanguageFromHeader() {
            assertThat(SupportedLocale.extractLanguageCode("ko-KR,ko;q=0.9,en;q=0.8"))
                    .isEqualTo("ko");
            assertThat(SupportedLocale.extractLanguageCode("en-US,en;q=0.9")).isEqualTo("en");
            assertThat(SupportedLocale.extractLanguageCode("ar-SA,ar;q=0.9")).isEqualTo("ar");
            assertThat(SupportedLocale.extractLanguageCode("ja-JP,ja;q=0.9")).isEqualTo("ja");
            assertThat(SupportedLocale.extractLanguageCode(null)).isEqualTo("en");
            assertThat(SupportedLocale.extractLanguageCode("")).isEqualTo("en");
        }
    }
}
