package com.yq.travel.service.system.impl;

import java.util.List;
import java.util.Set;

import cn.hutool.core.collection.CollectionUtil;
import com.yq.travel.entity.domain.system.RolePermsDO;
import com.yq.travel.framework.biz.constants.RedisConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.RoleMenuDTODOConverterAssembler;
import com.yq.travel.dao.system.RoleMenuDAO;
import com.yq.travel.entity.dto.system.RoleMenuDTO;
import com.yq.travel.entity.domain.system.RoleMenuDO;
import com.yq.travel.entity.query.system.RoleMenuQuery;
import org.apache.commons.collections4.CollectionUtils;

import com.yq.travel.service.system.RoleMenuService;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoleMenuServiceImpl implements RoleMenuService {

    private final RoleMenuDAO roleMenuDAO;

    private final RoleMenuDTODOConverterAssembler roleMenuDTODOConverterAssembler;

    private final RedisTemplate<String, Object> redisTemplate;

    @Override
    public RoleMenuDO queryById(Long id) {
        RoleMenuQuery roleMenuQuery = new RoleMenuQuery();
        roleMenuQuery.setId(id);
        List<RoleMenuDO> roleMenuDOS = queryList(roleMenuQuery);
        if (CollectionUtils.isNotEmpty(roleMenuDOS)) {
            return roleMenuDOS.get(0);
        }
        return null;
    }

    @Override
    public List<RoleMenuDO> queryList(RoleMenuQuery roleMenuQuery) {
        return roleMenuDAO.queryList(roleMenuQuery);
    }

    /**
     * 启动时初始化权限缓存
     */
    @Override
    public void initRolePermsCache() {
        log.info("开始初始化权限缓存...");

        List<RolePermsDO> allRolePermsList;
        try {
            allRolePermsList = getRolePermsList(null);
        } catch (Exception e) {
            log.warn("查询权限数据失败（可能数据库未就绪），跳过缓存初始化: {}", e.getMessage());
            return;
        }

        if (CollectionUtil.isEmpty(allRolePermsList)) {
            log.warn("权限数据为空，跳过缓存初始化");
            return;
        }

        // 所有数据统一缓存
        String cacheKey = RedisConstants.System.ROLE_PERMS;
        try {
            allRolePermsList.forEach(rolePerms -> {
                String roleCode = rolePerms.getRoleCode();
                Set<String> perms = rolePerms.getPerms();

                if (CollectionUtil.isNotEmpty(perms)) {
                    redisTemplate.opsForHash().put(cacheKey, roleCode, perms);
                }
            });
            log.info("权限缓存初始化完成，共{}条数据", allRolePermsList.size());
        } catch (Exception e) {
            log.warn("Redis 连接失败，权限缓存初始化跳过（运行时将从数据库加载）: {}", e.getMessage());
        }
    }

    /**
     * 刷新权限缓存
     */
    @Override
    public void refreshRolePermsCache() {
        try {
            String cacheKey = RedisConstants.System.ROLE_PERMS;
            redisTemplate.delete(cacheKey);
            List<RolePermsDO> list = getRolePermsList(null);
            if (CollectionUtil.isNotEmpty(list)) {
                list.forEach(item -> {
                    String roleCode = item.getRoleCode();
                    Set<String> perms = item.getPerms();
                    if (CollectionUtil.isNotEmpty(perms)) {
                        redisTemplate.opsForHash().put(cacheKey, roleCode, perms);
                    }
                });
            }
            log.info("权限缓存刷新完成");
        } catch (Exception e) {
            log.warn("Redis 操作失败，权限缓存刷新跳过: {}", e.getMessage());
        }
    }

    /**
     * 刷新单个角色权限缓存
     */
    @Override
    public void refreshRolePermsCache(String roleCode) {
        try {
            String cacheKey = RedisConstants.System.ROLE_PERMS;
            redisTemplate.opsForHash().delete(cacheKey, roleCode);
            List<RolePermsDO> list = getRolePermsList(roleCode);
            if (CollectionUtil.isNotEmpty(list)) {
                RolePermsDO rolePerms = list.get(0);
                if (rolePerms != null) {
                    Set<String> perms = rolePerms.getPerms();
                    if (CollectionUtil.isNotEmpty(perms)) {
                        redisTemplate.opsForHash().put(cacheKey, roleCode, perms);
                    }
                }
            }
            log.info("角色[{}]权限缓存刷新完成", roleCode);
        } catch (Exception e) {
            log.warn("Redis 操作失败，角色[{}]权限缓存刷新跳过: {}", e.getMessage(), roleCode);
        }
    }

    /**
     * 刷新权限缓存（角色编码变更时调用）
     */
    @Override
    public void refreshRolePermsCache(String oldRoleCode, String newRoleCode) {
        String cacheKey = RedisConstants.System.ROLE_PERMS;

        // 清理旧角色权限缓存
        redisTemplate.opsForHash().delete(cacheKey, oldRoleCode);

        // 添加新角色权限缓存
        List<RolePermsDO> list = getRolePermsList(newRoleCode);
        if (CollectionUtil.isNotEmpty(list)) {
            RolePermsDO rolePerms = list.get(0);
            if (rolePerms != null) {
                Set<String> perms = rolePerms.getPerms();
                if (CollectionUtil.isNotEmpty(perms)) {
                    redisTemplate.opsForHash().put(cacheKey, newRoleCode, perms);
                }
            }
        }

        log.info("角色编码变更: {} -> {}，权限缓存已更新", oldRoleCode, newRoleCode);
    }

    /**
     * 获取角色权限集合
     *
     * @param roles 角色编码集合
     * @return 权限集合
     */
    @Override
    public Set<String> getRolePermsByRoleCodes(Set<String> roles) {
        // 直接查询数据库（保持原有逻辑）
        return listRolePerms(roles);
    }

    @Override
    public PagedResponse<RoleMenuDO> queryForPage(RoleMenuQuery roleMenuQuery) {
        int total = roleMenuDAO.queryCount(roleMenuQuery);
        List<RoleMenuDO> doList = roleMenuDAO.queryForPage(roleMenuQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, roleMenuQuery));
    }

    @Override
    public Response<?> insert(RoleMenuDTO roleMenuDTO) {
        RoleMenuDO roleMenuDO = roleMenuDTODOConverterAssembler.dtoToDO(roleMenuDTO);
        if (roleMenuDAO.insert(roleMenuDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> batchInsert(List<RoleMenuDTO> list) {
        if (list == null || list.isEmpty()) {
            return Response.writeSuccess("无数据需插入");
        }
        List<RoleMenuDO> doList = list.stream()
                .map(roleMenuDTODOConverterAssembler::dtoToDO)
                .toList();
        int rows = roleMenuDAO.batchInsert(doList);
        return rows > 0 ? Response.writeSuccess("批量新增成功，共 " + rows + " 条") : Response.writeError("批量新增失败");
    }

    @Override
    public Response<?> updateById(RoleMenuDTO roleMenuDTO) {
        RoleMenuDO roleMenuDO = roleMenuDTODOConverterAssembler.dtoToDO(roleMenuDTO);
        if (roleMenuDAO.updateById(roleMenuDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteByRoleId(Long roleId) {
        if (roleMenuDAO.deleteByRoleId(roleId) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    /**
     * 获取权限和拥有权限的角色列表
     */
    @Override
    public List<RolePermsDO> getRolePermsList(String roleCode) {
        return roleMenuDAO.getRolePermsList(roleCode);
    }


    /**
     * 获取角色权限集合
     *
     * @param roles
     * @return
     */
    @Override
    public Set<String> listRolePerms(Set<String> roles) {
        return roleMenuDAO.listRolePerms(roles);
    }

    @Override
    public List<Long> listMenuIdsByRoleId(Long roleId) {
        return roleMenuDAO.listMenuIdsByRoleId(roleId);
    }
}