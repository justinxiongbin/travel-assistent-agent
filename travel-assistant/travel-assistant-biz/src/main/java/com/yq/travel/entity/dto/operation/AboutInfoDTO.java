package com.yq.travel.entity.dto.operation;

import com.yq.travel.framework.arch.contract.BaseDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

/**
 * 关于我们 DTO
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AboutInfoDTO extends BaseDTO {

    @Serial
    private static final long serialVersionUID = 5938472610345L;

    /**
     * 富文本内容
     */
    private String content;

}
