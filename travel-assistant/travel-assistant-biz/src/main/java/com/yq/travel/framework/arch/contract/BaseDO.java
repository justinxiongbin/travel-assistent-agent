package com.yq.travel.framework.arch.contract;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public abstract class BaseDO {

    private Long id;

    private Long createBy;

    private LocalDateTime createAt;
    private Long updateBy;

    private LocalDateTime updateAt;

    private Integer isDelete;

}
