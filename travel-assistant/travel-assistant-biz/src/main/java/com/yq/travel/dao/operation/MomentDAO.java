package com.yq.travel.dao.operation;

import com.yq.travel.entity.domain.operation.MomentDO;
import com.yq.travel.entity.query.operation.MomentQuery;

import java.util.List;

/**
 * 与心同行动态 DAO 接口
 *
 * @author xb
 * @since 2026-04-29
 */
public interface MomentDAO {

    List<MomentDO> queryList(MomentQuery momentQuery);

    int queryCount(MomentQuery momentQuery);

    List<MomentDO> queryForPage(MomentQuery momentQuery);

    int insert(MomentDO momentDO);

    int updateById(MomentDO momentDO);

    int deleteById(MomentDO momentDO);

}
