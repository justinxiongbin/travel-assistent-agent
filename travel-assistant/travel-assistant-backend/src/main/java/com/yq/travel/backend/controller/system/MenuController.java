package com.yq.travel.backend.controller.system;

import java.util.List;
import java.util.Set;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.yq.travel.assembler.dtovsquery.system.MenuDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.common.annotation.RepeatSubmit;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.dto.system.MenuDTO;
import com.yq.travel.entity.query.system.MenuQuery;
import com.yq.travel.entity.vo.system.MenuVO;
import com.yq.travel.entity.vo.system.RouteVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.service.system.MenuService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 菜单控制层
 *
 * @author Ray.Hao
 * @since 2020/11/06
 */
@Tag(name = "04.菜单接口")
@RestController
@RequestMapping("/api/v1/menus")
@RequiredArgsConstructor
@Slf4j
public class MenuController {

    private final MenuService menuService;

    private final MenuDTOQueryConverterAssembler menuDTOQueryConverterAssembler;

    @Operation(summary = "菜单列表")
    @GetMapping
    @Log(value = "菜单列表", module = LogModuleEnum.MENU)
    public Result<List<MenuVO>> getMenus(MenuDTO menuDTO) {
        MenuQuery menuQuery = menuDTOQueryConverterAssembler.completeQuery(menuDTO);
        menuQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        List<MenuVO> menuList = menuService.listMenus(menuQuery);
        return Result.success(menuList);
    }

    @Operation(summary = "菜单下拉列表")
    @GetMapping("/options")
    public Result<List<Option<Long>>> getMenuOptions(
            @Parameter(description = "是否只查询父级菜单")
            @RequestParam(value = "onlyParent", required = false, defaultValue = "false") boolean onlyParent) {
        List<Option<Long>> menus = menuService.listMenuOptions(onlyParent);
        return Result.success(menus);
    }

    @Operation(summary = "当前用户菜单路由列表")
    @GetMapping("/routes")
    public Result<List<RouteVO>> getCurrentUserRoutes() {
        Set<String> roleCodes = SecurityUtils.getRoles();
        boolean isRoot = SecurityUtils.isRoot();
        List<RouteVO> routeList = menuService.listCurrentUserRoutes(roleCodes, isRoot);
        return Result.success(routeList);
    }

    @Operation(summary = "菜单表单数据")
    @GetMapping("/{id}/form")
    @PreAuthorize("@ss.hasPerm('sys:menu:update')")
    public Result<MenuVO> getMenuForm(
            @Parameter(description = "菜单ID") @PathVariable("id") Long id) {
        MenuVO menu = menuService.getMenuForm(id);
        return Result.success(menu);
    }

    @Operation(summary = "新增菜单")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:menu:create')")
    @RepeatSubmit
    public Result<?> addMenu(@RequestBody MenuDTO menuForm) {
        boolean result = menuService.saveMenu(menuForm);
        return Result.judge(result);
    }

    @Operation(summary = "修改菜单")
    @PutMapping(value = "/{id}")
    @PreAuthorize("@ss.hasPerm('sys:menu:update')")
    public Result<?> updateMenu(@RequestBody MenuDTO menuForm) {
        boolean result = menuService.saveMenu(menuForm);
        return Result.judge(result);
    }

    @Operation(summary = "删除菜单")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('sys:menu:delete')")
    public Result<?> deleteMenu(
            @Parameter(description = "菜单ID，多个以英文(,)分割") @PathVariable("id") Long id) {
        boolean result = menuService.deleteById(id).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "修改菜单显示状态")
    @PatchMapping("/{menuId}")
    @PreAuthorize("@ss.hasPerm('sys:menu:update')")
    public Result<?> updateMenuVisible(
            @Parameter(description = "菜单ID") @PathVariable("menuId") Long menuId,
            @Parameter(description = "显示状态(1:显示;0:隐藏)") @RequestParam("visible") Integer visible) {
        boolean result = menuService.updateMenuVisible(menuId, visible,SecurityUtils.getUserId());
        return Result.judge(result);
    }

}

