package io.pinkspider.leveluptogethermvp.userservice.mypage.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.TranslationCacheIds;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-937: 자기소개의 원문 확인 (원문 없는 번역문 정리용) */
@ExtendWith(MockitoExtension.class)
class UserBioTranslationOriginLookupTest {

    @Mock private UserRepository userRepository;

    @InjectMocks private UserBioTranslationOriginLookup lookup;

    @Test
    @DisplayName("자기소개가 있는 활성 유저의 캐시 ID 만 원문이 있다")
    void liveIds() {
        long alive = TranslationCacheIds.ofString("user-a");
        long gone = TranslationCacheIds.ofString("user-b");
        when(userRepository.findIdsWithBio()).thenReturn(List.of("user-a", "user-c"));

        assertThat(lookup.contentTypes()).containsExactly(ContentType.USER_BIO);
        assertThat(lookup.findLiveIds(ContentType.USER_BIO, List.of(alive, gone)))
                .containsExactly(alive);
    }

    @Test
    @DisplayName("빈 목록이면 저장소를 부르지 않고, 다른 종류는 거절한다")
    void emptyAndOtherType() {
        assertThat(lookup.findLiveIds(ContentType.USER_BIO, List.of())).isEmpty();
        assertThat(lookup.findLiveIds(ContentType.USER_BIO, null)).isEmpty();
        verifyNoInteractions(userRepository);
        assertThatThrownBy(() -> lookup.findLiveIds(ContentType.FEED, List.of(1L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
