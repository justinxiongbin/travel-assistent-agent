package com.yq.travel.entity.vo.operation;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 与心同行动态视图对象
 *
 * @author xb
 * @since 2026-04-29
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Schema(description = "与心同行动态VO")
public class MomentVO extends BaseVO {

    @Schema(description = "动态标题")
    private String title;

    @Schema(description = "内容类型：0-图文，1-视频，2-链接")
    private Integer contentType;

    @Schema(description = "正文内容（图文类型使用）")
    private String content;

    @Schema(description = "视频链接")
    private String videoUrl;

    @Schema(description = "外部链接")
    private String externalUrl;

    @Schema(description = "封面图URL")
    private String coverImage;

    @Schema(description = "是否置顶：0-否，1-是")
    private Integer isTop;

    @Schema(description = "发布状态：0-草稿，1-已发布，2-下架")
    private Integer publishStatus;

    @Schema(description = "发布时间")
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    @JsonSerialize(using = LocalDateTimeSerializer.class)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", locale = "zh", timezone = "GMT+8")
    private LocalDateTime publishTime;

}
