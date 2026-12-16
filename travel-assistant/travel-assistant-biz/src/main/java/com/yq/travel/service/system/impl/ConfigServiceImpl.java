package com.yq.travel.service.system.impl;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import cn.hutool.core.lang.Assert;
import com.yq.travel.framework.biz.constants.RedisConstants;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.ConfigDTODOConverterAssembler;
import com.yq.travel.dao.system.ConfigDAO;
import com.yq.travel.entity.dto.system.ConfigDTO;
import com.yq.travel.entity.domain.system.ConfigDO;
import com.yq.travel.entity.query.system.ConfigQuery;
import com.yq.travel.service.system.ConfigService;

@Service
@RequiredArgsConstructor
public class ConfigServiceImpl implements ConfigService {

    private final ConfigDAO configDAO;

    private final ConfigDTODOConverterAssembler configDTODOConverterAssembler;

    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * 获取系统配置
     *
     * @param key 配置键
     * @return 配置值
     */
    @Override
    public Object getSystemConfig(String key) {
        if (StringUtils.isNotBlank(key)) {
            return redisTemplate.opsForHash().get(RedisConstants.System.CONFIG, key);
        }
        return null;
    }

    @Override
    public boolean refreshCache() {
        redisTemplate.delete(RedisConstants.System.CONFIG);
        List<ConfigDO> list = queryList(new ConfigQuery());
        if (list != null) {
            Map<String, String> map = list.stream().collect(Collectors.toMap(ConfigDO::getConfigKey, ConfigDO::getConfigValue));
            redisTemplate.opsForHash().putAll(RedisConstants.System.CONFIG, map);
            return true;
        }
        return false;
    }

    @Override
    public ConfigDO queryById(Long id) {
        ConfigQuery configQuery = new ConfigQuery();
        configQuery.setId(id);
        List<ConfigDO> configDOS = queryList(configQuery);
        if (CollectionUtils.isNotEmpty(configDOS)) {
            return configDOS.get(0);
        }
        return null;
    }

    @Override
    public List<ConfigDO> queryList(ConfigQuery configQuery) {
        return configDAO.queryList(configQuery);
    }

    @Override
    public PagedResponse<ConfigDO> queryForPage(ConfigQuery configQuery) {
        int total = configDAO.queryCount(configQuery);
        List<ConfigDO> doList = configDAO.queryForPage(configQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, configQuery));
    }

    @Override
    public Response<ConfigDO> insert(ConfigDTO configDTO) {
        ConfigQuery query = new ConfigQuery();
        query.setConfigKey(configDTO.getConfigKey());
        List<ConfigDO> configDOS = queryList(query);
        Assert.isTrue(CollectionUtils.isEmpty(configDOS), "配置键已存在");

        ConfigDO configDO = configDTODOConverterAssembler.dtoToDO(configDTO);
        if (configDAO.insert(configDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<ConfigDO> updateById(ConfigDTO configDTO) {
        ConfigQuery query = new ConfigQuery();
        query.setConfigKey(configDTO.getConfigKey());
        List<ConfigDO> configDOS = queryList(query);
        if (CollectionUtils.isNotEmpty(configDOS)) {
            ConfigDO configDO = configDOS.get(0);
            Assert.isTrue(configDO.getConfigKey().equals(configDTO.getConfigKey()), "配置键已存在");
        }

        ConfigDO configDO = configDTODOConverterAssembler.dtoToDO(configDTO);
        if (configDAO.updateById(configDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<ConfigDO> deleteById(ConfigDTO configDTO) {
        ConfigDO configDO = configDTODOConverterAssembler.dtoToDO(configDTO);
        if (configDAO.deleteById(configDO) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

}