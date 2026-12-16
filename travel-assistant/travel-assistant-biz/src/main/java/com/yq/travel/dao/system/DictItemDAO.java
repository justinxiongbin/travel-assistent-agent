package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.DictItemDO;
import com.yq.travel.entity.query.system.DictItemQuery;

public interface DictItemDAO {

    List<DictItemDO> queryList(DictItemQuery dictItemQuery);

    int queryCount(DictItemQuery dictItemQuery);

    List<DictItemDO> queryForPage(DictItemQuery dictItemQuery);
    
    int insert(DictItemDO dictItemDO);

    int updateById(DictItemDO dictItemDO);

    int updateByIds(DictItemQuery dictItemQuery);
    
    int deleteById(Long id);

    int deleteByCondition(DictItemQuery dictItemQuery);
	
}
