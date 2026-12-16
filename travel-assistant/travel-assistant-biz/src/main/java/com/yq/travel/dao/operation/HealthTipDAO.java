package com.yq.travel.dao.operation;

import java.util.List;

import com.yq.travel.entity.domain.operation.HealthTipDO;
import com.yq.travel.entity.query.operation.HealthTipQuery;

public interface HealthTipDAO {

    List<HealthTipDO> queryList(HealthTipQuery healthTipQuery);

    int queryCount(HealthTipQuery healthTipQuery);

    List<HealthTipDO> queryForPage(HealthTipQuery healthTipQuery);

    int insert(HealthTipDO healthTipDO);

    int updateById(HealthTipDO healthTipDO);

    int deleteById(HealthTipDO healthTipDO);

}
