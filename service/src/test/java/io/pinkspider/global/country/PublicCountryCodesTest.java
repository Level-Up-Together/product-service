package io.pinkspider.global.country;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.UserQueryFacade;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PublicCountryCodesTest {

    private final UserQueryFacade facade = mock(UserQueryFacade.class);

    @Test
    @DisplayName("국기를 켠 유저만 코드가 있고, 숨긴 유저·모르는 유저·null 은 null")
    void loadsCodes() {
        when(facade.getPublicCountryCodes(anyCollection())).thenReturn(Map.of("u1", "KR"));

        PublicCountryCodes codes = PublicCountryCodes.load(facade, List.of("u1", "u2"));

        assertThat(codes.of("u1")).isEqualTo("KR");
        assertThat(codes.of("u2")).isNull();
        assertThat(codes.of(null)).isNull();
    }

    @Test
    @DisplayName("null ID 는 빼고 중복 없이 한 번에 묻는다")
    @SuppressWarnings("unchecked")
    void filtersNullIdsBeforeQuery() {
        when(facade.getPublicCountryCodes(anyCollection())).thenReturn(Map.of());

        PublicCountryCodes.load(facade, Arrays.asList("u1", null, "u1", "u2"));

        ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(facade).getPublicCountryCodes(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder("u1", "u2");
    }

    @Test
    @DisplayName("묻을 유저가 없으면(null·빈 목록·null 만) 조회하지 않는다")
    void skipsQueryWhenNoIds() {
        assertThat(PublicCountryCodes.load(facade, null).of("u1")).isNull();
        assertThat(PublicCountryCodes.load(facade, List.of()).of("u1")).isNull();
        assertThat(PublicCountryCodes.load(facade, Arrays.asList(null, null)).of("u1")).isNull();
        assertThat(PublicCountryCodes.empty().of("u1")).isNull();

        verifyNoInteractions(facade);
    }

    @Test
    @DisplayName("조회 결과가 null 이거나 조회가 실패하면 국기 없이 돌려준다")
    void fallsBackToEmpty() {
        when(facade.getPublicCountryCodes(anyCollection())).thenReturn(null);
        assertThat(PublicCountryCodes.load(facade, List.of("u1")).of("u1")).isNull();

        when(facade.getPublicCountryCodes(anyCollection()))
                .thenThrow(new IllegalStateException("user_db down"));
        assertThat(PublicCountryCodes.load(facade, List.of("u1")).of("u1")).isNull();
    }

    @Test
    @DisplayName("loadOne: 한 명의 공개 국가, null ID 는 조회 없이 null")
    void loadOne() {
        when(facade.getPublicCountryCodes(any())).thenReturn(Map.of("u1", "JP"));

        assertThat(PublicCountryCodes.loadOne(facade, "u1")).isEqualTo("JP");
        assertThat(PublicCountryCodes.loadOne(facade, null)).isNull();
        verify(facade).getPublicCountryCodes(Set.of("u1"));
    }
}
