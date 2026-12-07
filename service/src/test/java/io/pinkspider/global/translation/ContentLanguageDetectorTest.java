package io.pinkspider.global.translation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("ContentLanguageDetector — 문자 종류로 원문 언어 판정 (LUT-892)")
class ContentLanguageDetectorTest {

    @Nested
    @DisplayName("detect")
    class Detect {

        @Test
        @DisplayName("한글 → ko")
        void korean() {
            assertThat(ContentLanguageDetector.detect("오늘도 미션을 완료했어요!")).isEqualTo("ko");
        }

        @Test
        @DisplayName("한글 자모만(ㅋㅋㅋ)도 한글로 센다")
        void koreanJamo() {
            assertThat(ContentLanguageDetector.detect("ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ")).isEqualTo("ko");
        }

        @Test
        @DisplayName("라틴 문자만이면 영어로 단정하지 않는다 → null")
        void latinOnlyIsUnknown() {
            assertThat(ContentLanguageDetector.detect("Finished my morning run today!")).isNull();
            assertThat(ContentLanguageDetector.detect("Hoy terminé mi entrenamiento")).isNull();
        }

        @Test
        @DisplayName("한글·영어 섞임 — 한글이 많으면 ko")
        void mixedKoreanDominant() {
            assertThat(ContentLanguageDetector.detect("오늘 running 30분 완료했어요")).isEqualTo("ko");
        }

        @Test
        @DisplayName("한글·영어 섞임 — 영어가 많으면 null (Google 판단)")
        void mixedLatinDominant() {
            assertThat(ContentLanguageDetector.detect("lol that was so funny today ㅋㅋㅋ")).isNull();
        }

        @Test
        @DisplayName("한글과 라틴 글자 수가 같으면 null")
        void tieWithUnknownIsNull() {
            assertThat(ContentLanguageDetector.detect("가나다라 abcd!!")).isNull();
        }

        @Test
        @DisplayName("이모지·숫자·기호만 → null")
        void noLetters() {
            assertThat(ContentLanguageDetector.detect("😀😀😀😀😀😀😀😀😀😀")).isNull();
            assertThat(ContentLanguageDetector.detect("1234567890 42")).isNull();
            assertThat(ContentLanguageDetector.detect("!!!!!!!!!!??")).isNull();
        }

        @Test
        @DisplayName("일본어 한자+가나 → ja")
        void japanese() {
            assertThat(ContentLanguageDetector.detect("今日も朝のランニングを頑張りました")).isEqualTo("ja");
        }

        @Test
        @DisplayName("한자가 많아도 가나가 10% 이상이면 ja")
        void kanjiHeavyJapanese() {
            assertThat(ContentLanguageDetector.detect("日本経済新聞社長が辞任へ")).isEqualTo("ja");
        }

        @Test
        @DisplayName("장음 부호(ー)는 세지 않는다 — 가타카나 글은 ja")
        void katakanaWithProlongedSoundMark() {
            assertThat(ContentLanguageDetector.detect("コーヒー コーヒー ラーメン")).isEqualTo("ja");
        }

        @Test
        @DisplayName("중국어 한자만(가나 없음) → null")
        void chineseHanOnly() {
            assertThat(ContentLanguageDetector.detect("今天我完成了早上的跑步训练")).isNull();
        }

        @Test
        @DisplayName("한자 글에 가나가 10% 미만이면 일본어로 보지 않는다 → null")
        void strayKanaIsNotJapanese() {
            assertThat(ContentLanguageDetector.detect("我的最愛の店真的很好吃啊朋友們")).isNull();
        }

        @Test
        @DisplayName("한자가 섞인 한국어 — 한글이 많으면 ko")
        void koreanWithHanja() {
            assertThat(ContentLanguageDetector.detect("大韓民國 만세 만세 만세")).isEqualTo("ko");
        }

        @Test
        @DisplayName("아랍어 → ar")
        void arabic() {
            assertThat(ContentLanguageDetector.detect("أكملت مهمتي اليوم بنجاح")).isEqualTo("ar");
        }

        @Test
        @DisplayName("페르시아어 전용 글자가 섞이면 아랍어로 단정하지 않는다 → null")
        void persianIsUnknown() {
            // ی(U+06CC)·ک(U+06A9) 는 페르시아어 자판 글자 — 아랍어는 ي(U+064A)·ك(U+0643)
            assertThat(ContentLanguageDetector.detect("امروز ماموریتم را کامل کردم")).isNull();
            assertThat(ContentLanguageDetector.detect("امروز ماموريتم را كامل كردم"))
                    .isEqualTo("ar");
        }

        @Test
        @DisplayName("그 밖의 문자(키릴 등)가 가장 많으면 null")
        void otherScriptIsUnknown() {
            assertThat(ContentLanguageDetector.detect("Сегодня я закончил миссию")).isNull();
        }

        @Test
        @DisplayName("한글과 가나 글자 수가 같으면 null")
        void tieBetweenSupportedIsNull() {
            assertThat(ContentLanguageDetector.detect("가나다라마 あいうえお")).isNull();
        }

        @Test
        @DisplayName("빈 값·공백·null → null")
        void empty() {
            assertThat(ContentLanguageDetector.detect("")).isNull();
            assertThat(ContentLanguageDetector.detect("          ")).isNull();
            assertThat(ContentLanguageDetector.detect((String) null)).isNull();
            assertThat(ContentLanguageDetector.detect((String[]) null)).isNull();
            assertThat(ContentLanguageDetector.detect()).isNull();
        }

        @Test
        @DisplayName("LUT-893: 글자 1개는 판정하지 않고, 2개면 짧아도 판정한다")
        void shortText() {
            assertThat(ContentLanguageDetector.detect("가")).isNull();
            assertThat(ContentLanguageDetector.detect("  가!! 👍  ")).isNull();
            assertThat(ContentLanguageDetector.detect("가나")).isEqualTo("ko");
            assertThat(ContentLanguageDetector.detect("  좋아요  ")).isEqualTo("ko");
        }

        @Test
        @DisplayName("LUT-893: ㅋㅋ(한글 호환 자모 2개)도 letter·한글이라 ko, ㅋ 하나는 null")
        void koreanJamoTwo() {
            assertThat(Character.isLetter('ㅋ')).isTrue();
            assertThat(Character.UnicodeScript.of('ㅋ')).isEqualTo(Character.UnicodeScript.HANGUL);
            assertThat(ContentLanguageDetector.detect("ㅋㅋ")).isEqualTo("ko");
            assertThat(ContentLanguageDetector.detect("ㅎㅎ!")).isEqualTo("ko");
            assertThat(ContentLanguageDetector.detect("ㅋ")).isNull();
        }

        @Test
        @DisplayName("LUT-893: 가나·아랍 문자도 2글자면 판정한다")
        void twoLetterKanaAndArabic() {
            assertThat(ContentLanguageDetector.detect("はい")).isEqualTo("ja");
            assertThat(ContentLanguageDetector.detect("ハイ!")).isEqualTo("ja");
            assertThat(ContentLanguageDetector.detect("لا")).isEqualTo("ar");
        }

        @Test
        @DisplayName("LUT-893: 2글자라도 라틴만·한자만은 지금처럼 null, 한글 1 + 라틴 1 은 동률이라 null")
        void twoLetterLatinOrHanIsUnknown() {
            assertThat(ContentLanguageDetector.detect("ok")).isNull();
            assertThat(ContentLanguageDetector.detect("今日")).isNull();
            assertThat(ContentLanguageDetector.detect("가a")).isNull();
        }

        @Test
        @DisplayName("LUT-893: 짧은 페르시아어도 전용 글자가 섞이면 null")
        void shortPersianIsUnknown() {
            // ی(U+06CC) 는 페르시아어 자판 글자
            assertThat(ContentLanguageDetector.detect("بی")).isNull();
        }

        @Test
        @DisplayName("제목과 본문을 합쳐 판정한다 (빈 조각은 무시) — 제목만 있어도 글자 2개면 판정")
        void joinsParts() {
            assertThat(ContentLanguageDetector.detect("운동 완료", null, "  ", "오늘도 힘냈다"))
                    .isEqualTo("ko");
            assertThat(ContentLanguageDetector.detect("운동 완료", null)).isEqualTo("ko");
            assertThat(ContentLanguageDetector.detect("👍", "가")).isNull();
        }
    }

    @Nested
    @DisplayName("hasEnoughLetters — 번역·판정 대상 기준 (LUT-893)")
    class EnoughLetters {

        @ParameterizedTest
        @CsvSource({
            "가나,true",
            "ㅋㅋ,true",
            "'a b',true",
            "はい,true",
            "لا,true",
            "'  좋아요  ',true",
            "가,false",
            "'가 👍',false",
            "😀😀😀,false",
            "1234567890,false",
            "'!!?? ...',false",
            "'   ',false",
            "'',false"
        })
        @DisplayName("글자(유니코드 letter) 2개 이상만 true — 이모지·숫자·기호·공백은 글자가 아니다")
        void counts(String text, boolean expected) {
            assertThat(ContentLanguageDetector.hasEnoughLetters(text)).isEqualTo(expected);
        }

        @Test
        @DisplayName("null 은 false, 보조 평면 글자도 코드포인트 하나를 한 글자로 센다")
        void nullAndSupplementary() {
            assertThat(ContentLanguageDetector.hasEnoughLetters(null)).isFalse();
            // 𝐀(U+1D400) 는 서로게이트 쌍이지만 한 글자 — 하나만 있으면 false
            assertThat(ContentLanguageDetector.hasEnoughLetters("𝐀")).isFalse();
            assertThat(ContentLanguageDetector.hasEnoughLetters("𝐀𝐁")).isTrue();
        }
    }

    @Nested
    @DisplayName("언어 코드 비교")
    class LanguageCode {

        @ParameterizedTest
        @CsvSource({
            "ko-KR,ko",
            "zh_TW,zh",
            "zh_Hant-TW,zh",
            "sr-Latn_RS,sr",
            "'  EN ',en",
            "haw,haw",
            "ja,ja"
        })
        @DisplayName("지역 표기를 떼고 소문자 주 언어만")
        void primaryLanguage(String code, String expected) {
            assertThat(ContentLanguageDetector.primaryLanguage(code)).isEqualTo(expected);
        }

        @Test
        @DisplayName("비었거나 주 언어가 없으면 null")
        void primaryLanguageEmpty() {
            assertThat(ContentLanguageDetector.primaryLanguage(null)).isNull();
            assertThat(ContentLanguageDetector.primaryLanguage(" ")).isNull();
            assertThat(ContentLanguageDetector.primaryLanguage("-KR")).isNull();
        }

        @Test
        @DisplayName("같은 언어 판정 — 지역 표기 무시, 한쪽이라도 모르면 false")
        void isSameLanguage() {
            assertThat(ContentLanguageDetector.isSameLanguage("ko", "ko-KR")).isTrue();
            assertThat(ContentLanguageDetector.isSameLanguage("zh-CN", "zh_TW")).isTrue();
            assertThat(ContentLanguageDetector.isSameLanguage("en", "ko")).isFalse();
            assertThat(ContentLanguageDetector.isSameLanguage(null, "ko")).isFalse();
            assertThat(ContentLanguageDetector.isSameLanguage("ko", null)).isFalse();
            assertThat(ContentLanguageDetector.isSameLanguage(null, null)).isFalse();
        }
    }
}
