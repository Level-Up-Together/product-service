package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 아바타 상점 목록. 읽어서 응답으로 조립하는 일은 {@link AvatarCatalogReader} 가 맡는다.
 *
 * <p>로그인한 사람이 목록을 열면 <b>읽기 전에</b> 빠진 레벨 보상을 채운다({@link AvatarLevelRewardService#fillOnRead}) — 이미
 * 넘은 레벨의 부위가 "레벨 3 에 받아요"로 보이지 않게. 채우기는 목록의 읽기 전용 트랜잭션 밖에서 따로 커밋하므로 이 클래스에는 트랜잭션을 걸지 않는다(읽기 전용
 * 트랜잭션에 합류한 쓰기는 오류 없이 사라진다).
 */
@Service
@RequiredArgsConstructor
public class AvatarShopService {

    private final AvatarCatalogReader reader;
    private final AvatarLevelRewardService levelRewardService;

    /**
     * @param viewerId 요청한 사람(비로그인이면 null — 기본 제공 부위만 가진 것으로, 레벨 1 로 본다)
     * @param slot 그 슬롯의 부위만(null = 전체). 성별별 기본 구성은 슬롯과 상관없이 전체다
     * @param acceptLanguage 이름·설명의 언어(없으면 한국어)
     */
    public AvatarCatalogResponse getCatalog(
            String viewerId, AvatarSlot slot, String acceptLanguage) {
        levelRewardService.fillOnRead(viewerId);
        return reader.read(viewerId, slot, acceptLanguage);
    }
}
