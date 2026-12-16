package com.yq.travel.entity.domain.visitor;

import java.time.LocalDate;
import java.time.LocalTime;

/** 无绝对出发日期也保留 dayNo。精确坐标、来源 POI 和实查路线保存在行程快照中。 */
public record VisitorActivityDO(int dayNo, LocalDate date, int slot, int sequence,
                                LocalTime startTime, LocalTime endTime, String name,
                                String reason, String address) {
}
