package com.yq.travel.entity.query.system;

import java.time.LocalDateTime;
import java.util.List;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("UserNoticeQuery")
public class UserNoticeQuery extends BaseQuery {

	private Long noticeId;

	private List<Long> noticeIdList;

	private Long userId;

	private Integer isRead;

	private LocalDateTime readTime;

}