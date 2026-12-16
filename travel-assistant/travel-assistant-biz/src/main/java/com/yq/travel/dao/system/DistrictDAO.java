package com.yq.travel.dao.system;

import com.yq.travel.entity.domain.system.DistrictDO;
import com.yq.travel.entity.query.system.DistrictQuery;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 行政区域表 DAO
 */
public interface DistrictDAO {

    /**
     * 查询列表
     */
    List<DistrictDO> queryList(DistrictQuery query);

    /**
     * 查询分页列表
     */
    List<DistrictDO> queryForPage(DistrictQuery query);

    /**
     * 查询总数
     */
    int queryCount(DistrictQuery query);

    /**
     * 根据ID查询
     */
    DistrictDO queryById(@Param("id") Long id);

    List<DistrictDO> lockByIds(@Param("ids") List<Long> ids);

    boolean referencedByKnowledgeBase(@Param("ids") List<Long> ids);

    /**
     * 新增
     */
    int insert(DistrictDO districtDO);

    /**
     * 根据ID更新
     */
    int updateById(DistrictDO districtDO);

    /**
     * 批量删除
     */
    int deleteByIds(@Param("ids") List<Long> ids);

}
