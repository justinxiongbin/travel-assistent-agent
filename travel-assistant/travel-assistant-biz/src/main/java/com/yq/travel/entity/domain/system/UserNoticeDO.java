package com.yq.travel.entity.domain.system;

import java.time.LocalDateTime;
import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("UserNoticeDO")
public class UserNoticeDO extends BaseDO {

	private Long noticeId;

	private Long userId;

	private Integer isRead;

	private LocalDateTime readTime;


}