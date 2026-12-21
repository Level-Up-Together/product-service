package io.pinkspider.leveluptogethermvp.supportservice.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InquiryCreateRequest {

    @NotBlank(message = "제목은 필수입니다.")
    @Size(max = 200, message = "제목은 200자를 초과할 수 없습니다.")
    private String title;

    @NotBlank(message = "내용은 필수입니다.")
    private String content;

    @NotNull(message = "문의 유형은 필수입니다.")
    private InquiryType inquiryType;

    /** 답변 받을 이메일 — 비로그인 접수에서만 쓴다(그때는 필수, 형식은 서비스가 본다). 로그인 유저가 보내면 무시하고 계정 이메일을 쓴다. */
    @Size(max = 254, message = "이메일은 254자를 초과할 수 없습니다.")
    private String email;
}
