package com.yq.travel.entity.dto.operation;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.yq.travel.framework.arch.contract.BaseDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.time.LocalDateTime;

/**
 * 与心同行动态DTO
 *
 * @author xb
 * @since 2026-04-29
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MomentDTO extends BaseDTO {

    @Serial
    private static final long serialVersionUID = 1L;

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
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    @JsonSerialize(using = LocalDateTimeSerializer.class)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", locale = "zh", timezone = "GMT+8")
    private LocalDateTime publishTime;

}
