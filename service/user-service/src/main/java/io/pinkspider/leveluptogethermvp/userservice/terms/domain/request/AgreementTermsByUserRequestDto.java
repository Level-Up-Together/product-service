package io.pinkspider.leveluptogethermvp.userservice.terms.domain.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(SnakeCaseStrategy.class)
public class AgreementTermsByUserRequestDto {

    private List<AgreementTerms> AgreementTermsList;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonNaming(SnakeCaseStrategy.class)
    public static class AgreementTerms {

        private Long termVersionId;

        @JsonProperty("is_agreed")
        private boolean isAgreed;

        /**
         * LUT-950 (선택): 동의할 때 화면에 보여 준 약관 언어 — 약관 목록 응답의 {@code content_locale}. 화면 언어
         * 5개(ko·en·ja·ar·zh) 밖이면 기록하지 않는다. 구 웹·구 앱은 보내지 않는다.
         */
        private String locale;
    }
}
