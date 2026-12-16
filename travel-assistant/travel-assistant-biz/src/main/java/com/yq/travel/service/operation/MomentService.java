package com.yq.travel.service.operation;

import com.yq.travel.entity.domain.operation.MomentDO;
import com.yq.travel.entity.dto.operation.MomentDTO;
import com.yq.travel.entity.query.operation.MomentQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;

import java.util.List;

/**
 * 与心同行动态 服务接口
 *
 * @author xb
 * @since 2026-04-29
 */
public interface MomentService {

    List<MomentDO> queryList(MomentQuery momentQuery);

    PagedResponse<MomentDO> queryForPage(MomentQuery momentQuery);

    Response<MomentDO> insert(MomentDTO momentDTO);

    Response<MomentDO> updateById(MomentDTO momentDTO);

    Response<MomentDO> deleteById(MomentDTO momentDTO);

    Response<MomentDO> publish(Long id, Integer publishStatus);

    Response<MomentDO> toggleTop(Long id, Integer isTop);

}
