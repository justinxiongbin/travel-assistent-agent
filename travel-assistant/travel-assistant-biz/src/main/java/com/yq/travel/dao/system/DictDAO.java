package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.DictDO;
import com.yq.travel.entity.query.system.DictQuery;

public interface DictDAO {

    List<DictDO> queryList(DictQuery dictQuery);

    int queryCount(DictQuery dictQuery);

    List<DictDO> queryForPage(DictQuery dictQuery);
    
    int insert(DictDO dictDO);

    int updateById(DictDO dictDO);
    
    int deleteById(Long id);

    int deleteByIds(DictQuery dictQuery);
	
}
