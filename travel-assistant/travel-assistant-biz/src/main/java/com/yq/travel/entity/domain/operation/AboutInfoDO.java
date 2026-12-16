package com.yq.travel.entity.domain.operation;

import com.yq.travel.framework.arch.contract.BaseDO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 关于我们 DO
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Alias("AboutInfoDO")
public class AboutInfoDO extends BaseDO {

    /**
     * 富文本内容
     */
    private String content;

}
