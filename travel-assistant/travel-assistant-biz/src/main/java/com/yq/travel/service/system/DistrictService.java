package com.yq.travel.service.system;

import com.yq.travel.entity.domain.system.DistrictDO;
import com.yq.travel.entity.dto.system.DistrictDTO;
import com.yq.travel.entity.query.system.DistrictQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;

import java.util.List;

/**
 * 行政区域表 Service
 */
public interface DistrictService {

    /**
     * 根据ID查询
     */
    DistrictDO queryById(Long id);

    /**
     * 查询列表
     */
    List<DistrictDO> queryList(DistrictQuery query);

    /**
     * 查询分页列表
     */
    PagedResponse<DistrictDO> queryForPage(DistrictQuery query);

    /**
     * 新增，返回新增记录的主键ID
     */
    Response<Long> insert(DistrictDTO dto);

    /**
     * 根据ID更新
     */
    Response<Long> updateById(DistrictDTO dto);

    /**
     * 批量删除
     */
    Response deleteByIds(List<Long> ids);

}
