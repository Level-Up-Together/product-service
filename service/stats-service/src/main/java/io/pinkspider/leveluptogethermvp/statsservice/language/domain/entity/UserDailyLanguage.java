package io.pinkspider.leveluptogethermvp.statsservice.language.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/**
 * LUT-900: 유저 × KST 날짜 × 언어 1행 — 그날 그 언어로 인증된 요청을 1건 이상 보냈다는 뜻. 4개 밖 언어 수요 측정의 원천.
 *
 * <p>언어는 유효한 {@code X-Content-Language} 를 정규화한 값({@code es}·{@code zh-TW} …), 없으면 화면
 * 언어(ko·en·ja·ar). 하루에 언어가 둘일 수 있다(웹·앱 기기 언어가 다를 때) — 그래서 유니크가 (user_id, activity_date, language)
 * 다. Redis {@code active:lang:{날짜}:{언어}} 를 매일 00:20 KST 활동 flush 와 함께 옮겨 만든다(멱등).
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "user_daily_language",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_user_daily_language",
                        columnNames = {"user_id", "activity_date", "language"}),
        indexes = @Index(name = "idx_user_daily_language_date", columnList = "activity_date"))
@Comment("유저 일별 요청 언어 (LUT-900)")
public class UserDailyLanguage {

    /** 정규화된 코드는 최대 5자({@code zh-TW}) — 여유 */
    public static final int LANGUAGE_MAX_LENGTH = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 36)
    @Comment("사용자 ID")
    private String userId;

    @Column(name = "activity_date", nullable = false)
    @Comment("활동 날짜 (KST)")
    private LocalDate activityDate;

    @Column(name = "language", nullable = false, length = LANGUAGE_MAX_LENGTH)
    @Comment("요청 언어 — X-Content-Language 정규화 값, 없으면 화면 언어")
    private String language;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Comment("생성 일시")
    private LocalDateTime createdAt;

    public static UserDailyLanguage create(String userId, LocalDate activityDate, String language) {
        UserDailyLanguage row = new UserDailyLanguage();
        row.userId = userId;
        row.activityDate = activityDate;
        row.language = language;
        row.createdAt = LocalDateTime.now();
        return row;
    }

    /** 저장할 수 있는 언어 코드인가 — 비어 있지 않고 컬럼 길이 안 */
    public static boolean isStorableLanguage(String language) {
        return language != null && !language.isBlank() && language.length() <= LANGUAGE_MAX_LENGTH;
    }
}
