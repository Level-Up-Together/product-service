package io.pinkspider.global.translation.message;

/**
 * LUT-894: 번역할 메시지 한 건.
 *
 * @param id 화면이 가리키는 메시지 ID (요청의 {@code ids} 와 같은 문자열)
 * @param cacheId 번역 캐시({@code content_translation.content_id}·Redis 키)에 쓰는 ID — DB 메시지는 그 ID, 탑 채팅은
 *     메시지 ID 에서 만든 값
 * @param content 번역할 글 — 그 메시지를 보는 사람에게 보이는 그대로(탑 채팅은 금칙어를 가린 처리된 문장, 원문 로그 아님)
 */
public record TranslatableMessage(String id, Long cacheId, String content) {}
