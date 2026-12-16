package com.yq.travel.service.operation;

import com.yq.travel.entity.domain.operation.AboutInfoDO;
import com.yq.travel.entity.dto.operation.AboutInfoDTO;
import com.yq.travel.entity.query.operation.AboutInfoQuery;
import com.yq.travel.framework.arch.contract.Response;

import java.util.List;

/**
 * 关于我们 Service
 */
public interface AboutInfoService {

    List<AboutInfoDO> queryList(AboutInfoQuery query);

    Response<Long> insert(AboutInfoDTO dto);

    Response<Long> updateById(AboutInfoDTO dto);

}
