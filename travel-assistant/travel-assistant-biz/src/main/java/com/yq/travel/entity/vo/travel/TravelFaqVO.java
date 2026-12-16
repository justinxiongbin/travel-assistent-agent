package com.yq.travel.entity.vo.travel;

import com.yq.travel.entity.domain.travel.TravelFaqDO;

import java.time.LocalDateTime;
import java.util.List;

public record TravelFaqVO(
        String id, String category, String question, String answer, List<String> variants,
        Integer status, Integer indexRevision, Integer indexState, String failureReason,
        LocalDateTime createAt, LocalDateTime updateAt) {

    public static TravelFaqVO from(TravelFaqDO faq, List<String> variants) {
        return new TravelFaqVO(faq.getId().toString(), faq.getCategory(), faq.getQuestion(),
                faq.getAnswer(), variants, faq.getStatus(), faq.getIndexRevision(), faq.getIndexState(),
                faq.getFailureReason(), faq.getCreateAt(), faq.getUpdateAt());
    }
}
