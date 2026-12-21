package io.pinkspider.leveluptogethermvp.notificationservice.messaging;

/**
 * 푸시 스트림 이름 모음 — 적재(product {@code AppPushMessageProducer}·admin {@code
 * InquiryReplyPushPublisher})와 소비·지표·다시 처리가 같은 값을 쓴다(ADR-012).
 */
public final class AppPushStream {

    /** Redis Stream 키 */
    public static final String STREAM_KEY = "stream:app-push";

    /** 소비자 그룹 */
    public static final String GROUP_NAME = "app-push-group";

    private AppPushStream() {}
}
