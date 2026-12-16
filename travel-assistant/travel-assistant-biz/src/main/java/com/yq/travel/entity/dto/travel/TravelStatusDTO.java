package com.yq.travel.entity.dto.travel;

import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;
import lombok.Getter;
import lombok.Setter;

/** 启停请求只接收目标状态，不接受客户端指定操作人。 */
@Getter
@Setter
public class TravelStatusDTO {
    private Integer status;

    public int requireStatus() {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR,
                    "状态必须是 0（启用）或 1（停用）");
        }
        return status;
    }
}
