package com.yq.travel.entity.query.operation;

import com.yq.travel.framework.arch.contract.BaseQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

import java.time.LocalDateTime;

/**
 * 与心同行动态查询对象
 *
 * @author xb
 * @since 2026-04-29
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Alias("MomentQuery")
public class MomentQuery extends BaseQuery {

    /** 动态标题 */
    private String title;

    /** 内容类型：0-图文，1-视频，2-链接 */
    private Integer contentType;

    /** 正文内容（图文类型使用） */
    private String content;

    /** 视频链接 */
    private String videoUrl;

    /** 外部链接 */
    private String externalUrl;

    /** 封面图URL */
    private String coverImage;

    /** 是否置顶：0-否，1-是 */
    private Integer isTop;

    /** 发布状态：0-草稿，1-已发布，2-下架 */
    private Integer publishStatus;

    /** 发布时间 */
    private LocalDateTime publishTime;

}
