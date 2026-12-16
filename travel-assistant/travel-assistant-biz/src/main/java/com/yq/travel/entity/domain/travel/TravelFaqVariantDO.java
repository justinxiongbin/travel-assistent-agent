package com.yq.travel.entity.domain.travel;

import org.apache.ibatis.type.Alias;

@Alias("TravelFaqVariantDO")
public record TravelFaqVariantDO(Long faqId, String question, Long id) {
}
