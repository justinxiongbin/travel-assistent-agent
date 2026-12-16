package com.yq.travel.entity.dto.travel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 仅允许编辑问答内容。启停、审计和索引状态均由独立流程维护。 */
public record TravelFaqDTO(
        @NotBlank @Size(max = 50) String category,
        @NotBlank @Size(max = 500) String question,
        @NotBlank String answer,
        List<@NotBlank @Size(max = 500) String> variants) {
}
