package io.pinkspider.global.translation.dto;

/**
 * LUT-892 원문 언어 백필: 원문 언어가 비어 있는 글 한 건 (판정에 쓰는 글자만).
 *
 * @param id 글 ID (다음 페이지의 시작점)
 * @param title 제목 (피드·길드 글만, 댓글은 null)
 * @param content 본문 (피드는 설명)
 */
public record SourceTextRow(Long id, String title, String content) {

    /** 제목 없는 글 (댓글) */
    public SourceTextRow(Long id, String content) {
        this(id, null, content);
    }
}
