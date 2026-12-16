package com.yq.travel.entity.query.operation;

import com.yq.travel.framework.arch.contract.BaseQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 关于我们 Query
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Alias("AboutInfoQuery")
public class AboutInfoQuery extends BaseQuery {

    /**
     * 富文本内容
     */
    private String content;

}
