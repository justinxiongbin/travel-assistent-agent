package com.yq.travel.backend.controller.system;

import com.yq.travel.assembler.dovsvo.system.RoleVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.RoleDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.common.annotation.RepeatSubmit;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.domain.system.RoleDO;
import com.yq.travel.entity.dto.system.RoleDTO;
import com.yq.travel.entity.query.system.RoleQuery;
import com.yq.travel.entity.vo.system.RoleVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.service.system.RoleMenuService;
import com.yq.travel.service.system.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 角色控制层
 *
 * @author Ray.Hao
 * @since 2022/10/16
 */
@Tag(name = "03.角色接口")
@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    private final RoleDTOQueryConverterAssembler roleDTOQueryConverterAssembler;

    private final RoleVODOConverterAssembler roleVODOConverterAssembler;

    private final RoleMenuService roleMenuService;

    @Operation(summary = "角色分页列表")
    @GetMapping
    @Log(value = "角色分页列表", module = LogModuleEnum.ROLE)
    public PageResult<RoleVO> getRolePage(RoleDTO roleDTO) {
        RoleQuery roleQuery = roleDTOQueryConverterAssembler.completeQuery(roleDTO);
        roleQuery.setRoot(SecurityUtils.isRoot());
        roleQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        roleQuery.orderBy("create_at", BaseQuery.OrderType.Desc);
        roleQuery.orderBy("update_at", BaseQuery.OrderType.Desc);
        PagedResponse<RoleDO> pagedResponse = roleService.queryForPage(roleQuery);
        return PageResult.success(roleVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "角色下拉列表")
    @GetMapping("/options")
    public Result<List<Option<Long>>> listRoleOptions() {
        RoleQuery roleQuery = new RoleQuery();
        roleQuery.setRoot(SecurityUtils.isRoot());
        roleQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        List<RoleDO> roleDOS = roleService.queryList(roleQuery);

        List<Option<Long>> list = roleDOS.stream()
                .map(role -> new Option<>(role.getId(), role.getName()))
                .collect(Collectors.toList());
        return Result.success(list);
    }

    @Operation(summary = "新增角色")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:role:create')")
    @RepeatSubmit
    public Result<?> addRole(@Valid @RequestBody RoleDTO roleDTO) {
        boolean result = roleService.saveRole(roleDTO);
        return Result.judge(result);
    }

    @Operation(summary = "获取角色表单数据")
    @GetMapping("/{roleId}/form")
    @PreAuthorize("@ss.hasPerm('sys:role:update')")
    public Result<RoleVO> getRoleForm(@Parameter(description = "角色ID") @PathVariable("roleId") Long roleId) {
        RoleQuery roleQuery = new RoleQuery();
        roleQuery.setId(roleId);
        List<RoleDO> roleDOS = roleService.queryList(roleQuery);
        if (CollectionUtils.isNotEmpty(roleDOS)) {
            return Result.success(roleVODOConverterAssembler.completeVO(roleDOS.get(0)));
        }
        return Result.failed("未查询到该角色表单数据");
    }

    @Operation(summary = "修改角色")
    @PutMapping(value = "/{id}")
    @PreAuthorize("@ss.hasPerm('sys:role:update')")
    public Result<?> updateRole(@Valid @RequestBody RoleDTO roleDTO) {
        boolean result = roleService.saveRole(roleDTO);
        return Result.judge(result);
    }

    @Operation(summary = "删除角色")
    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('sys:role:delete')")
    public Result<Void> deleteRoles(
            @Parameter(description = "删除角色，多个以英文逗号(,)拼接") @PathVariable("ids") String ids) {
        roleService.deleteRoles(ids);
        return Result.success();
    }

    @Operation(summary = "修改角色状态")
    @PutMapping(value = "/{roleId}/status")
    @PreAuthorize("@ss.hasPerm('sys:role:update')")
    public Result<?> updateRoleStatus(
            @Parameter(description = "角色ID") @PathVariable("roleId") Long roleId,
            @Parameter(description = "状态(0:启用;1:禁用)") @RequestParam("status") Integer status
    ) {
        boolean result = roleService.updateRoleStatus(roleId, status);
        return Result.judge(result);
    }

    @Operation(summary = "获取角色的菜单ID集合")
    @GetMapping("/{roleId}/menuIds")
    public Result<List<Long>> getRoleMenuIds(
            @Parameter(description = "角色ID") @PathVariable("roleId") Long roleId) {
        List<Long> menuIds = roleMenuService.listMenuIdsByRoleId(roleId);
        return Result.success(menuIds);
    }

    @Operation(summary = "角色分配菜单权限")
    @PutMapping("/{roleId}/menus")
    @PreAuthorize("@ss.hasPerm('sys:role:assign')")
    public Result<Void> assignMenusToRole(
            @PathVariable("roleId") Long roleId,
            @RequestBody List<Long> menuIds) {
        roleService.assignMenusToRole(roleId, menuIds);
        return Result.success();
    }
}
