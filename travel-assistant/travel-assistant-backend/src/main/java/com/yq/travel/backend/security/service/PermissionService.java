package com.yq.travel.backend.security.service;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.yq.travel.entity.domain.system.RolePermsDO;
import com.yq.travel.framework.biz.constants.RedisConstants;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.service.system.RoleMenuService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.PatternMatchUtils;

import java.util.*;

/**
 * SpringSecurity 权限校验
 *
 * @author Ray.Hao
 * @since 0.0.1
 */
@Component("ss")
@Slf4j
public class PermissionService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final RoleMenuService roleMenuService;

    public PermissionService(RedisTemplate<String, Object> redisTemplate, RoleMenuService roleMenuService) {
        this.redisTemplate = redisTemplate;
        this.roleMenuService = roleMenuService;
    }

    /**
     * 判断当前登录用户是否拥有操作权限
     *
     * @param requiredPerm 所需权限
     * @return 是否有权限
     */
    public boolean hasPerm(String requiredPerm) {

        if (StrUtil.isBlank(requiredPerm)) {
            return false;
        }
        // 超级管理员放行
        if (SecurityUtils.isRoot()) {
            return true;
        }

        // 获取当前登录用户的角色编码集合
        Set<String> roleCodes = SecurityUtils.getRoles();
        if (CollectionUtil.isEmpty(roleCodes)) {
            return false;
        }

        // 获取当前登录用户的所有角色的权限列表
        Set<String> rolePerms = this.getRolePermsFormCache(roleCodes);
        if (CollectionUtil.isEmpty(rolePerms)) {
            return false;
        }
        // 判断当前登录用户的所有角色的权限列表中是否包含所需权限
        boolean hasPermission = rolePerms.stream()
                .anyMatch(rolePerm ->
                        PatternMatchUtils.simpleMatch(rolePerm, requiredPerm)
                );

        if (!hasPermission) {
            log.error("用户无操作权限：{}", requiredPerm);
        }
        return hasPermission;
    }


    /**
     * 从缓存中获取角色权限列表，Redis 不可用时 fallback 到数据库
     */
    public Set<String> getRolePermsFormCache(Set<String> roleCodes) {
        if (CollectionUtil.isEmpty(roleCodes)) {
            return Collections.emptySet();
        }

        String cacheKey = RedisConstants.System.ROLE_PERMS;
        Set<String> perms = new HashSet<>();

        try {
            Collection<Object> roleCodesAsObjects = new ArrayList<>(roleCodes);
            List<Object> rolePermsList = redisTemplate.opsForHash().multiGet(cacheKey, roleCodesAsObjects);

            for (Object rolePermsObj : rolePermsList) {
                if (rolePermsObj instanceof Set) {
                    @SuppressWarnings("unchecked")
                    Set<String> rolePerms = (Set<String>) rolePermsObj;
                    perms.addAll(rolePerms);
                } else if (rolePermsObj instanceof Collection) {
                    @SuppressWarnings("unchecked")
                    Collection<String> rolePerms = (Collection<String>) rolePermsObj;
                    perms.addAll(rolePerms);
                }
            }
        } catch (Exception e) {
            log.warn("Redis 读取权限缓存失败，fallback 到数据库: {}", e.getMessage());
            perms = getRolePermsFromDb(roleCodes);
        }

        return perms;
    }

    /**
     * 从数据库直接查询角色权限（Redis 不可用时的 fallback）
     */
    private Set<String> getRolePermsFromDb(Set<String> roleCodes) {
        Set<String> perms = new HashSet<>();
        try {
            for (String roleCode : roleCodes) {
                List<RolePermsDO> list = roleMenuService.getRolePermsList(roleCode);
                if (CollectionUtil.isNotEmpty(list)) {
                    RolePermsDO rolePerms = list.get(0);
                    if (rolePerms != null && rolePerms.getPerms() != null) {
                        perms.addAll(rolePerms.getPerms());
                    }
                }
            }
        } catch (Exception e) {
            log.error("数据库查询权限也失败: {}", e.getMessage());
        }
        return perms;
    }

}
