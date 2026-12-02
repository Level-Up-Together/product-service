package io.pinkspider.global.translation.backfill;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;
import io.pinkspider.global.translation.dto.SourceTextRow;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

@DisplayName("SourceLocaleBackfill — 원문 언어 백필 순서 (LUT-892)")
class SourceLocaleBackfillTest {

    /** 표 하나를 흉내 낸다: id → (제목, 본문, 원문 언어) */
    private static final class FakeTable
            implements SourceLocaleBackfill.Reader, SourceLocaleBackfill.Writer {

        private final Map<Long, String[]> rows = new TreeMap<>();
        private final List<Long> readAfterIds = new ArrayList<>();

        void add(long id, String title, String content) {
            rows.put(id, new String[] {title, content, null});
        }

        String sourceLocale(long id) {
            return rows.get(id)[2];
        }

        @Override
        public List<SourceTextRow> read(Long afterId, Pageable pageable) {
            readAfterIds.add(afterId);
            return rows.entrySet().stream()
                    .filter(e -> e.getKey() > afterId && e.getValue()[2] == null)
                    .limit(pageable.getPageSize())
                    .map(e -> new SourceTextRow(e.getKey(), e.getValue()[0], e.getValue()[1]))
                    .toList();
        }

        @Override
        public int fill(String sourceLocale, List<Long> ids) {
            int changed = 0;
            for (Long id : ids) {
                String[] row = rows.get(id);
                if (row[2] == null) {
                    row[2] = sourceLocale;
                    changed++;
                }
            }
            return changed;
        }
    }

    @Test
    @DisplayName("ID 순 500건씩 읽어 문자 종류로 채우고, 판정할 수 없는 글은 비워 둔 채 지나간다")
    void fillsAcrossPages() {
        FakeTable table = new FakeTable();
        for (long id = 1; id <= 600; id++) {
            if (id % 3 == 0) {
                table.add(id, "아침 운동", "오늘도 30분 달리기 완료");
            } else if (id % 3 == 1) {
                table.add(id, null, "今日も朝のランニングを頑張りました");
            } else {
                table.add(id, "Morning run", "Finished my run today");
            }
        }

        SourceLocaleBackfillTally tally = SourceLocaleBackfill.run(table, table);

        assertThat(tally.read()).isEqualTo(600);
        assertThat(tally.filled()).isEqualTo(400);
        assertThat(tally.byLocale()).containsExactly(Map.entry("ja", 200L), Map.entry("ko", 200L));
        assertThat(table.sourceLocale(3)).isEqualTo("ko");
        assertThat(table.sourceLocale(4)).isEqualTo("ja");
        assertThat(table.sourceLocale(5)).isNull();
        assertThat(table.readAfterIds).containsExactly(0L, 500L, 600L);
    }

    @Test
    @DisplayName("다시 돌려도 결과가 같다 — 채운 행은 다시 읽지 않고 filled 0")
    void idempotent() {
        FakeTable table = new FakeTable();
        table.add(1, null, "한국어 댓글을 남겨요");
        table.add(2, null, "An English comment here");

        SourceLocaleBackfillTally first = SourceLocaleBackfill.run(table, table);
        SourceLocaleBackfillTally second = SourceLocaleBackfill.run(table, table);

        assertThat(first.filled()).isEqualTo(1);
        assertThat(second.read()).isEqualTo(1);
        assertThat(second.filled()).isZero();
        assertThat(second.byLocale()).isEmpty();
        assertThat(table.sourceLocale(1)).isEqualTo("ko");
    }

    @Test
    @DisplayName("그사이 다른 경로가 채운 행은 덮지 않고 바뀐 행 수만 센다")
    void countsOnlyChangedRows() {
        SourceLocaleBackfill.Reader reader =
                (afterId, pageable) ->
                        afterId == 0L ? List.of(new SourceTextRow(1L, "한국어 댓글을 남겨요")) : List.of();

        SourceLocaleBackfillTally tally = SourceLocaleBackfill.run(reader, (locale, ids) -> 0);

        assertThat(tally.read()).isEqualTo(1);
        assertThat(tally.filled()).isZero();
        assertThat(tally.byLocale()).containsExactly(Map.entry("ko", 0L));
    }

    @Test
    @DisplayName("빈 표는 아무것도 하지 않는다")
    void emptyTable() {
        SourceLocaleBackfillTally tally =
                SourceLocaleBackfill.run(
                        (afterId, pageable) -> List.of(),
                        (locale, ids) -> {
                            throw new AssertionError("쓰기 없음");
                        });

        assertThat(tally.read()).isZero();
        assertThat(tally.filled()).isZero();
    }
}
