package io.pinkspider.global.translation.backfill;

import io.pinkspider.global.translation.ContentLanguageDetector;
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;
import io.pinkspider.global.translation.dto.SourceTextRow;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/**
 * LUT-892: 기존 글의 원문 언어 채우기 — 피드·피드 댓글·길드 글·길드 댓글이 같은 순서를 쓴다. <b>운영자가 배포 뒤 내부 API 로 한 번 실행한다</b>(서버
 * 기동 때 자동 실행 없음).
 *
 * <p>원문 언어가 비어 있는 행을 ID 순으로 {@value #PAGE_SIZE}건씩 읽어 {@link ContentLanguageDetector} 로 판정하고, 언어별로
 * 묶어 "아직 비어 있는 행만" 채운다(그사이 글이 고쳐져 엔티티가 채운 값은 덮지 않는다). 판정할 수 없는 글은 NULL 그대로 두고 커서로 지나간다 — 여러 번 돌려도
 * 결과가 같다(다시 돌리면 {@code filled} 0). 트랜잭션을 통째로 묶지 않는다 — 묶음마다 따로 커밋되므로 도중에 실패하면 다시 돌리면 된다. 일괄 UPDATE 라
 * {@code modified_at} 은 바뀌지 않는다.
 */
public final class SourceLocaleBackfill {

    public static final int PAGE_SIZE = 500;

    /** 원문 언어가 비어 있는 행을 {@code afterId} 다음부터 ID 순으로 읽는다 */
    @FunctionalInterface
    public interface Reader {
        List<SourceTextRow> read(Long afterId, Pageable pageable);
    }

    /** 주어진 행들 중 아직 비어 있는 행에 원문 언어를 넣고, 바꾼 행 수를 돌려준다 */
    @FunctionalInterface
    public interface Writer {
        int fill(String sourceLocale, List<Long> ids);
    }

    private SourceLocaleBackfill() {}

    public static SourceLocaleBackfillTally run(Reader reader, Writer writer) {
        long read = 0;
        long filled = 0;
        Map<String, Long> byLocale = new TreeMap<>();
        long afterId = 0L;
        Pageable page = PageRequest.of(0, PAGE_SIZE);
        while (true) {
            List<SourceTextRow> rows = reader.read(afterId, page);
            if (rows.isEmpty()) {
                break;
            }
            Map<String, List<Long>> idsByLocale = new TreeMap<>();
            for (SourceTextRow row : rows) {
                String locale = ContentLanguageDetector.detect(row.title(), row.content());
                if (locale != null) {
                    idsByLocale.computeIfAbsent(locale, k -> new ArrayList<>()).add(row.id());
                }
            }
            for (Map.Entry<String, List<Long>> entry : idsByLocale.entrySet()) {
                int changed = writer.fill(entry.getKey(), entry.getValue());
                filled += changed;
                byLocale.merge(entry.getKey(), (long) changed, Long::sum);
            }
            read += rows.size();
            afterId = rows.get(rows.size() - 1).id();
        }
        return new SourceLocaleBackfillTally(read, filled, byLocale);
    }
}
