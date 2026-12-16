package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.DeptDO;
import com.yq.travel.entity.query.system.DeptQuery;

public interface DeptDAO {

    List<DeptDO> queryList(DeptQuery deptQuery);

    int queryCount(DeptQuery deptQuery);

    List<DeptDO> queryForPage(DeptQuery deptQuery);
    
    int insert(DeptDO deptDO);

    int updateById(DeptDO deptDO);
    
    int deleteById(DeptDO deptDO);
	
}
