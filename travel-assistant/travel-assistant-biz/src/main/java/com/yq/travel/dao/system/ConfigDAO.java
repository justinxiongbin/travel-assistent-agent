package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.ConfigDO;
import com.yq.travel.entity.query.system.ConfigQuery;

public interface ConfigDAO {

    List<ConfigDO> queryList(ConfigQuery configQuery);

    int queryCount(ConfigQuery configQuery);

    List<ConfigDO> queryForPage(ConfigQuery configQuery);
    
    int insert(ConfigDO configDO);

    int updateById(ConfigDO configDO);
    
    int deleteById(ConfigDO configDO);
	
}
