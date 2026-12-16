package com.yq.travel.entity.vo.operation;

import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

/**
 * 关于我们 VO
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AboutInfoVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 7162039485710L;

    @Schema(description = "富文本内容")
    private String content;

}
