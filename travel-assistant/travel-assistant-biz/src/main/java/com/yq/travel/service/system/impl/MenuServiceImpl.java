package com.yq.travel.service.system.impl;

import java.util.*;
import java.util.stream.Collectors;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.Sets;
import com.yq.travel.assembler.dovsvo.system.MenuVODOConverterAssembler;
import com.yq.travel.entity.vo.system.MenuVO;
import com.yq.travel.entity.vo.system.RouteVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.biz.constants.SystemConstants;
import com.yq.travel.framework.biz.enums.MenuTypeEnum;
import com.yq.travel.framework.biz.enums.StatusEnum;
import com.yq.travel.framework.biz.model.KeyValue;
import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.RoleMenuService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.MenuDTODOConverterAssembler;
import com.yq.travel.dao.system.MenuDAO;
import com.yq.travel.dao.system.RoleMenuDAO;
import com.yq.travel.entity.dto.system.MenuDTO;
import com.yq.travel.entity.domain.system.MenuDO;
import com.yq.travel.entity.query.system.MenuQuery;
import com.yq.travel.service.system.MenuService;

@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {

    private final MenuDAO menuDAO;

    private final RoleMenuDAO roleMenuDAO;

    private final RoleMenuService roleMenuService;

    private final MenuDTODOConverterAssembler menuDTODOConverterAssembler;

    private final MenuVODOConverterAssembler menuVODOConverterAssembler;

    @Override
    public MenuDO queryById(Long id) {
        MenuQuery menuQuery = new MenuQuery();
        menuQuery.setId(id);
        List<MenuDO> menuDOS = queryList(menuQuery);
        if (CollectionUtils.isNotEmpty(menuDOS)) {
            return menuDOS.get(0);
        }
        return null;
    }

    @Override
    public List<MenuDO> queryList(MenuQuery menuQuery) {
        return menuDAO.queryList(menuQuery);
    }

    @Override
    public PagedResponse<MenuDO> queryForPage(MenuQuery menuQuery) {
        int total = menuDAO.queryCount(menuQuery);
        List<MenuDO> doList = menuDAO.queryForPage(menuQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, menuQuery));
    }

    @Override
    public Response<?> insert(MenuDTO menuDTO) {
        MenuDO menuDO = menuDTODOConverterAssembler.dtoToDO(menuDTO);
        if (menuDAO.insert(menuDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(MenuDTO menuDTO) {
        MenuDO menuDO = menuDTODOConverterAssembler.dtoToDO(menuDTO);
        if (menuDAO.updateById(menuDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "menu", key = "'routes'")
    public Response<?> deleteById(Long id) {
        // 锁定实际待删除的子树，角色关联和菜单均按同一批 ID 删除。
        List<Long> menuIds = menuDAO.lockSubtreeIds(id);
        // 目标必须是真实菜单，不能只凭历史树路径或根节点占位值匹配到后代。
        if (!menuIds.contains(id)) {
            return Response.writeError("删除失败");
        }

        List<String> roleCodes = roleMenuDAO.listRoleCodesByMenuIds(menuIds);
        roleMenuDAO.deleteByMenuIds(menuIds);
        if (menuDAO.deleteByIds(menuIds) != menuIds.size()) {
            throw new BusinessException("菜单已发生变化，请刷新后重试");
        }

        if (!roleCodes.isEmpty()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    roleCodes.forEach(roleMenuService::refreshRolePermsCache);
                }
            });
        }
        return Response.writeSuccess("删除成功");
    }


    /**
     * 菜单列表
     *
     * @param menuQuery {@link MenuQuery}
     */
    @Override
    public List<MenuVO> listMenus(MenuQuery menuQuery) {
        List<MenuDO> menus = queryList(menuQuery);
        // 获取所有菜单ID
        Set<Long> menuIds = menus.stream()
                .map(MenuDO::getId)
                .collect(Collectors.toSet());

        // 获取所有父级ID
        Set<Long> parentIds = menus.stream()
                .map(MenuDO::getParentId)
                .collect(Collectors.toSet());

        // 获取根节点ID（递归的起点），即父节点ID中不包含在部门ID中的节点，注意这里不能拿顶级菜单 O 作为根节点，因为菜单筛选的时候 O 会被过滤掉
        List<Long> rootIds = parentIds.stream()
                .filter(id -> !menuIds.contains(id))
                .toList();

        // 使用递归函数来构建菜单树
        return rootIds.stream()
                .flatMap(rootId -> buildMenuTree(rootId, menus).stream())
                .collect(Collectors.toList());
    }

    @Override
    public List<Option<Long>> listMenuOptions(boolean onlyParent) {
        MenuQuery menuQuery = new MenuQuery();
        if (onlyParent) {
            Set<String> types = Sets.newHashSet();
            types.add(MenuTypeEnum.CATALOG.getValue());
            types.add(MenuTypeEnum.MENU.getValue());
            menuQuery.setTypes(types);
        }
        menuQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        List<MenuDO> menuList = queryList(menuQuery);
        return buildMenuOptions(SystemConstants.ROOT_NODE_ID, menuList);
    }

    @Override
    public List<RouteVO> listCurrentUserRoutes(Set<String> roleCodes, boolean isRoot) {
        if (CollectionUtil.isEmpty(roleCodes)) {
            return Collections.emptyList();
        }

        List<MenuDO> menuList;
        if (isRoot) {
            // 超级管理员获取所有菜单
            MenuQuery menuQuery = new MenuQuery();
            menuQuery.setNotType(MenuTypeEnum.BUTTON.getValue());
            menuQuery.orderBy("sort", BaseQuery.OrderType.Asc);
            menuList = queryList(menuQuery);
        } else {
            // 普通用户：通过角色获取菜单（权限控制已过滤）
            menuList = menuDAO.getMenusByRoleCodes(roleCodes);

            // 双重保障：动态查询"平台管理"目录，过滤其子菜单
            // 通过路由路径识别平台管理目录，避免硬编码

            MenuQuery menuQuery = new MenuQuery();
            menuQuery.setRoutePath("/platform");
            menuQuery.setParentId(SystemConstants.ROOT_NODE_ID);
            menuQuery.setType(MenuTypeEnum.CATALOG.getValue());
            List<MenuDO> platformMenuList = queryList(menuQuery);

            if (CollectionUtils.isNotEmpty(platformMenuList)) {
                final Long platformMenuId = platformMenuList.get(0).getId();
                menuList = menuList.stream()
                        .filter(menu -> {
                            String treePath = menu.getTreePath();
                            // 排除平台管理目录及其子菜单
                            // treePath 格式：0,1 或 0,1,110 等
                            return treePath == null ||
                                    (!treePath.startsWith("0," + platformMenuId + ",") &&
                                            !treePath.equals("0," + platformMenuId));
                        })
                        .collect(Collectors.toList());
            }
        }
        return buildRoutes(SystemConstants.ROOT_NODE_ID, menuList);
    }

    /**
     * 递归生成菜单路由层级列表
     *
     * @param parentId 父级ID
     * @param menuList 菜单列表
     * @return 路由层级列表
     */
    private List<RouteVO> buildRoutes(Long parentId, List<MenuDO> menuList) {
        List<RouteVO> routeList = new ArrayList<>();

        for (MenuDO menu : menuList) {
            if (menu.getParentId().equals(parentId)) {
                RouteVO routeVo = toRouteVo(menu);
                List<RouteVO> children = buildRoutes(menu.getId(), menuList);
                if (!children.isEmpty()) {
                    routeVo.setChildren(children);
                }
                routeList.add(routeVo);
            }
        }

        return routeList;
    }

    /**
     * 根据RouteBO创建RouteVo
     */
    private RouteVO toRouteVo(MenuDO menu) {
        RouteVO routeVo = new RouteVO();
        String routePath = menu.getRoutePath();
        boolean externalLink = StrUtil.startWithAny(routePath, "http://", "https://");

        // 获取路由名称
        String routeName = menu.getRouteName();
        if (StrUtil.isBlank(routeName)) {
            // 外链不做驼峰转换，使用唯一占位，避免 http:// 被解析异常
            routeName = externalLink
                    ? "ext-" + menu.getId()
                    : StringUtils.capitalize(StrUtil.toCamelCase(routePath, '-'));
        }
        // 根据name路由跳转 this.$router.push({name:xxx})
        routeVo.setName(routeName);

        // 根据path路由跳转 this.$router.push({path:xxx})
        routeVo.setPath(routePath);
        routeVo.setRedirect(menu.getRedirect());
        // 外链无组件
        routeVo.setComponent(externalLink ? null : menu.getComponent());

        RouteVO.Meta meta = new RouteVO.Meta();
        meta.setTitle(menu.getName());
        meta.setIcon(menu.getIcon());
        meta.setHidden(StatusEnum.DISABLE.getValue().equals(menu.getVisible()));
        // 仅内部页面默认缓存。历史空值视为开启，管理员显式关闭时必须下发 false。
        boolean internalPage = MenuTypeEnum.MENU.getValue().equals(menu.getType()) && !externalLink;
        meta.setKeepAlive(internalPage && (menu.getKeepAlive() == null || menu.getKeepAlive() == 1));
        meta.setAlwaysShow(ObjectUtil.equals(menu.getAlwaysShow(), 1));

        String paramsJson = menu.getParams();
        // 将 JSON 字符串转换为 Map<String, String>
        if (StrUtil.isNotBlank(paramsJson)) {
            ObjectMapper objectMapper = new ObjectMapper();
            try {
                Map<String, String> paramMap = objectMapper.readValue(paramsJson, new TypeReference<>() {
                });
                meta.setParams(paramMap);
            } catch (Exception e) {
                throw new RuntimeException("解析参数失败", e);
            }
        }
        routeVo.setMeta(meta);
        return routeVo;
    }

    /**
     * 递归生成菜单下拉层级列表
     *
     * @param parentId 父级ID
     * @param menuList 菜单列表
     * @return 菜单下拉列表
     */
    private List<Option<Long>> buildMenuOptions(Long parentId, List<MenuDO> menuList) {
        List<Option<Long>> menuOptions = new ArrayList<>();

        for (MenuDO menu : menuList) {
            if (menu.getParentId().equals(parentId)) {
                Option<Long> option = new Option<>(menu.getId(), menu.getName());
                List<Option<Long>> subMenuOptions = buildMenuOptions(menu.getId(), menuList);
                if (!subMenuOptions.isEmpty()) {
                    option.setChildren(subMenuOptions);
                }
                menuOptions.add(option);
            }
        }

        return menuOptions;
    }

    /**
     * 递归生成菜单列表
     *
     * @param parentId 父级ID
     * @param menuList 菜单列表
     * @return 菜单列表
     */
    private List<MenuVO> buildMenuTree(Long parentId, List<MenuDO> menuList) {
        return CollectionUtil.emptyIfNull(menuList)
                .stream()
                .filter(menu -> menu.getParentId().equals(parentId))
                .map(entity -> {
                    MenuVO menuVo = menuVODOConverterAssembler.completeVO(entity);
                    List<MenuVO> children = buildMenuTree(entity.getId(), menuList);
                    menuVo.setChildren(children);
                    return menuVo;
                }).toList();
    }

    /**
     * 获取菜单表单数据
     *
     * @param id 菜单ID
     * @return 菜单表单数据
     */
    @Override
    public MenuVO getMenuForm(Long id) {
        MenuQuery menuQuery = new MenuQuery();
        menuQuery.setId(id);
        List<MenuDO> menuDOS = menuDAO.queryList(menuQuery);
        Assert.isTrue(CollectionUtils.isNotEmpty(menuDOS), "菜单不存在");
        MenuDO entity = menuDOS.get(0);
        MenuVO formData = menuVODOConverterAssembler.completeVO(entity);
        // 路由参数字符串 {"id":"1","name":"张三"} 转换为 [{key:"id", value:"1"}, {key:"name", value:"张三"}]
        String params = entity.getParams();
        if (StrUtil.isNotBlank(params)) {
            ObjectMapper objectMapper = new ObjectMapper();
            try {
                // 解析 JSON 字符串为 Map<String, String>
                Map<String, String> paramMap = objectMapper.readValue(params, new TypeReference<>() {
                });

                // 转换为 List<KeyValue> 格式 [{key:"id", value:"1"}, {key:"name", value:"张三"}]
                List<KeyValue> transformedList = paramMap.entrySet().stream()
                        .map(entry -> new KeyValue(entry.getKey(), entry.getValue()))
                        .toList();

                // 将转换后的列表存入 MenuForm
                formData.setParams(transformedList);
            } catch (Exception e) {
                throw new RuntimeException("解析参数失败", e);
            }
        }

        return formData;
    }

    /**
     * 新增/修改菜单
     */
    @CacheEvict(cacheNames = "menu", key = "'routes'")
    @Override
    public boolean saveMenu(MenuDTO menuDTO) {

        String menuType = menuDTO.getType();
        boolean isExternalLink = MenuTypeEnum.MENU.getValue().equals(menuType)
                && StrUtil.startWithAny(menuDTO.getRoutePath(), "http://", "https://");

        if (MenuTypeEnum.CATALOG.getValue().equals(menuType)) {  // 如果是目录
            String path = menuDTO.getRoutePath();
            if (menuDTO.getParentId() == 0 && !path.startsWith("/")) {
                menuDTO.setRoutePath("/" + path); // 一级目录需以 / 开头
            }
            menuDTO.setComponent("Layout");
        } else if (isExternalLink) {
            // 外链菜单组件设置为 null，通过 routePath 判断外链
            menuDTO.setComponent(null);
        }
        if (Objects.equals(menuDTO.getParentId(), menuDTO.getId())) {
            throw new BusinessException("父级菜单不能为当前菜单");
        }
        MenuDO menuDO = menuDTODOConverterAssembler.dtoToDO(menuDTO);
        String treePath = generateMenuTreePath(menuDTO.getParentId());
        menuDO.setTreePath(treePath);

        List<KeyValue> params = menuDTO.getParams();
        // 路由参数 [{key:"id",value:"1"}，{key:"name",value:"张三"}] 转换为 [{"id":"1"},{"name":"张三"}]
        if (CollectionUtil.isNotEmpty(params)) {
            menuDO.setParams(JSONUtil.toJsonStr(params.stream()
                    .collect(Collectors.toMap(KeyValue::getKey, KeyValue::getValue))));
        } else {
            menuDO.setParams(null);
        }
        // 新增类型为菜单时候 路由名称唯一
        if (MenuTypeEnum.MENU.getValue().equals(menuType) && !isExternalLink) {
            MenuQuery menuQuery = new MenuQuery();
            menuQuery.setRouteName(menuDTO.getRouteName());
            List<MenuDO> menuDOS = queryList(menuQuery);
            if (CollectionUtil.isNotEmpty(menuDOS)) {
                if (!menuDOS.get(0).getId().equals(menuDTO.getId())) {
                    throw new BusinessException("路由名称已存在");
                }
            }
        } else {
            // 其他类型时 给路由名称赋值为空
            menuDO.setRouteName(null);
        }
        boolean result;
        if (menuDO.getId() != null) {
            result = menuDAO.updateById(menuDO) > 0;
        } else {
            result = menuDAO.insert(menuDO) > 0;
        }
        if (result) {
            // 刷新角色权限缓存（异步，避免 Redis 超时阻塞请求）
            new Thread(() -> roleMenuService.refreshRolePermsCache(), "cache-refresh").start();
        }
        // 修改菜单如果有子菜单，则更新子菜单的树路径
        updateChildrenTreePath(menuDO.getId(), treePath);
        return result;
    }

    /**
     * 部门路径生成
     *
     * @param parentId 父ID
     * @return 父节点路径以英文逗号(, )分割，eg: 1,2,3
     */
    private String generateMenuTreePath(Long parentId) {
        if (SystemConstants.ROOT_NODE_ID.equals(parentId)) {
            return String.valueOf(parentId);
        } else {
            MenuQuery menuQuery = new MenuQuery();
            menuQuery.setId(parentId);
            List<MenuDO> menuDOS = queryList(menuQuery);
//            MenuDO parent = this.getById(parentId);
            return CollectionUtils.isNotEmpty(menuDOS) ? menuDOS.get(0).getTreePath() + "," + menuDOS.get(0).getId() : null;
        }
    }

    /**
     * 更新子菜单树路径
     *
     * @param id       当前菜单ID
     * @param treePath 当前菜单树路径
     */
    private void updateChildrenTreePath(Long id, String treePath) {
        MenuQuery menuQuery = new MenuQuery();
        menuQuery.setParentId(id);
        List<MenuDO> children = queryList(menuQuery);
        if (CollectionUtil.isNotEmpty(children)) {
            // 子菜单的树路径等于父菜单的树路径加上父菜单ID
            String childTreePath = treePath + "," + id;
            MenuQuery menuUpdate = new MenuQuery();
            menuUpdate.setTreePath(childTreePath);
            menuUpdate.setParentId(id);
            menuDAO.updateByCondition(menuUpdate);
            for (MenuDO child : children) {
                // 递归更新子菜单
                updateChildrenTreePath(child.getId(), childTreePath);
            }
        }
    }

    /**
     * 修改菜单显示状态
     *
     * @param menuId  菜单ID
     * @param visible 是否显示(1->显示；2->隐藏)
     * @return 是否修改成功
     */
    @Override
    @CacheEvict(cacheNames = "menu", key = "'routes'")
    public boolean updateMenuVisible(Long menuId, Integer visible, Long userId) {
        MenuDO menuDO = new MenuDO();
        menuDO.setId(menuId);
        menuDO.setVisible(visible);
        menuDO.setUpdateBy(userId);
        return menuDAO.updateById(menuDO) > 0;
    }
}
