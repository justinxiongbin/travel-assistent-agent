package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 我的通知分页查询条件
 *
 * @author system
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Alias("MyUserNoticePageQuery")
@Schema(description = "我的通知分页查询")
public class MyUserNoticePageQuery extends BaseQuery {

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "通知标题（模糊）")
    private String title;

    @Schema(description = "是否已读 0-未读 1-已读")
    private Integer isRead;
}
