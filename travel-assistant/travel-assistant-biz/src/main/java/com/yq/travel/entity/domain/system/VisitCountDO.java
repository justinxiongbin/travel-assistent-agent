package com.yq.travel.entity.domain.system;

import lombok.Data;
import org.apache.ibatis.type.Alias;

@Data
@Alias("VisitCountDO")
public class VisitCountDO {

    /**
     * 日期 yyyy-MM-dd
     */
    private String date;

    /**
     * 访问次数
     */
    private Integer count;


}
