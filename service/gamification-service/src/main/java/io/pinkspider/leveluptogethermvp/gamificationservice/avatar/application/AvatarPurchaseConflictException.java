package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

/**
 * 구매를 쓰는 도중에 같은 유저의 다른 구매와 부딪혔다(묶음과 그 안의 낱개를 동시에 사서 보유 행의 유니크 제약에 걸림). 이 예외로 트랜잭션 전체를 되돌리고(차감도 복구)
 * {@link AvatarPurchaseService} 가 처음부터 다시 돌린다 — 다시 돌 때는 그사이 갖게 된 부위를 뺀 값으로 다시 계산한다.
 */
class AvatarPurchaseConflictException extends RuntimeException {

    AvatarPurchaseConflictException(Throwable cause) {
        super("avatar purchase conflicted with another purchase of the same user", cause);
    }
}
