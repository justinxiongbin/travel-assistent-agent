package com.yq.travel.service.system;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.ConfigQuery;
import com.yq.travel.entity.domain.system.ConfigDO;
import com.yq.travel.entity.dto.system.ConfigDTO;

public interface ConfigService {

	Object getSystemConfig(String key);

	boolean refreshCache();

    ConfigDO queryById(Long id);

    List<ConfigDO> queryList(ConfigQuery configQuery);

	PagedResponse<ConfigDO> queryForPage(ConfigQuery configQuery);

	Response<ConfigDO> insert(ConfigDTO configDTO);

	Response<ConfigDO> updateById(ConfigDTO configDTO);

	Response<ConfigDO> deleteById(ConfigDTO configDTO);

}
