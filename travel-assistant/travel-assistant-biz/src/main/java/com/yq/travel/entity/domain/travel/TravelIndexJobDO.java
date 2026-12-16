package com.yq.travel.entity.domain.travel;

import org.apache.ibatis.type.Alias;

/** 待处理记录的批次快照；写入人沿用登记本批任务的管理员。 */
@Alias("TravelIndexJobDO")
public record TravelIndexJobDO(Long id, Integer indexRevision, Long updateBy) {
}
