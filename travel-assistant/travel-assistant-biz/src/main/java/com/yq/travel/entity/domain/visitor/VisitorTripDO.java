package com.yq.travel.entity.domain.visitor;

import java.time.LocalDate;

/** 写入行程主表的确认快照，revision 与数据库保持相同的 1 起始口径。 */
public record VisitorTripDO(String publicId, String name, String destination,
                            LocalDate startDate, LocalDate endDate, int travelers, int dayCount,
                            Integer budgetAmount, Integer budgetBasis, String constraints, int revision) {
}
