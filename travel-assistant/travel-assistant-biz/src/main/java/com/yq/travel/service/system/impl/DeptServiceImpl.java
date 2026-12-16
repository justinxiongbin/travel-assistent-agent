package com.yq.travel.service.system.impl;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.StrUtil;
import com.yq.travel.assembler.dovsvo.system.DeptVODOConverterAssembler;
import com.yq.travel.entity.vo.system.DeptVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.biz.constants.SystemConstants;
import com.yq.travel.framework.biz.enums.StatusEnum;
import com.yq.travel.framework.biz.model.Option;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.DeptDTODOConverterAssembler;
import com.yq.travel.dao.system.DeptDAO;
import com.yq.travel.entity.dto.system.DeptDTO;
import com.yq.travel.entity.domain.system.DeptDO;

import com.yq.travel.entity.query.system.DeptQuery;

import com.yq.travel.service.system.DeptService;

@Service
@RequiredArgsConstructor
public class DeptServiceImpl implements DeptService {

    private final DeptDAO deptDAO;

    private final DeptDTODOConverterAssembler deptDTODOConverterAssembler;

    private final DeptVODOConverterAssembler deptVODOConverterAssembler;


    @Override
    public List<DeptVO> getDeptList(DeptQuery deptQuery) {
        List<DeptDO> deptList = queryList(deptQuery);

        if (CollectionUtil.isEmpty(deptList)) {
            return Collections.EMPTY_LIST;
        }

        // 获取所有部门ID
        Set<Long> deptIds = deptList.stream()
                .map(DeptDO::getId)
                .collect(Collectors.toSet());
        // 获取父节点ID
        Set<Long> parentIds = deptList.stream()
                .map(DeptDO::getParentId)
                .collect(Collectors.toSet());
        // 获取根节点ID（递归的起点），即父节点ID中不包含在部门ID中的节点，注意这里不能拿顶级部门 O 作为根节点，因为部门筛选的时候 O 会被过滤掉
        List<Long> rootIds = CollectionUtil.subtractToList(parentIds, deptIds);

        // 递归生成部门树形列表
        return rootIds.stream()
                .flatMap(rootId -> recurDeptList(rootId, deptList).stream())
                .toList();
    }

    /**
     * 递归生成部门树形列表
     *
     * @param parentId 父ID
     * @param deptList 部门列表
     * @return 部门树形列表
     */
    public List<DeptVO> recurDeptList(Long parentId, List<DeptDO> deptList) {
        return deptList.stream()
                .filter(dept -> dept.getParentId().equals(parentId))
                .map(dept -> {
                    DeptVO deptVo = deptVODOConverterAssembler.completeVO(dept);
                    List<DeptVO> children = recurDeptList(dept.getId(), deptList);
                    deptVo.setChildren(children);
                    return deptVo;
                }).toList();
    }


    @Override
    public List<Option<Long>> listDeptOptions() {
        DeptQuery deptQuery = new DeptQuery();
        deptQuery.setStatus(StatusEnum.ENABLE.getValue());
        deptQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        return listDeptOptions(deptQuery);
    }

    @Override
    public List<Option<Long>> listDeptOptions(DeptQuery deptQuery) {
        if (deptQuery == null) {
            deptQuery = new DeptQuery();
            deptQuery.setStatus(StatusEnum.ENABLE.getValue());
            deptQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        } else if (deptQuery.getOrderByFields() == null) {
            deptQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        }
        List<DeptDO> deptList = queryList(deptQuery);

        if (CollectionUtil.isEmpty(deptList)) {
            return Collections.emptyList();
        }

        Set<Long> deptIds = deptList.stream()
                .map(DeptDO::getId)
                .collect(Collectors.toSet());

        Set<Long> parentIds = deptList.stream()
                .map(DeptDO::getParentId)
                .collect(Collectors.toSet());

        List<Long> rootIds = CollectionUtil.subtractToList(parentIds, deptIds);

        // 递归生成部门树形列表
        return rootIds.stream()
                .flatMap(rootId -> recurDeptTreeOptions(rootId, deptList).stream())
                .toList();
    }


    /**
     * 递归生成部门表格层级列表
     *
     * @param parentId 父ID
     * @param deptList 部门列表
     * @return 部门表格层级列表
     */
    public static List<Option<Long>> recurDeptTreeOptions(long parentId, List<DeptDO> deptList) {
        return CollectionUtil.emptyIfNull(deptList).stream()
                .filter(dept -> dept.getParentId().equals(parentId))
                .map(dept -> {
                    Option<Long> option = new Option<>(dept.getId(), dept.getName());
                    List<Option<Long>> children = recurDeptTreeOptions(dept.getId(), deptList);
                    if (CollectionUtil.isNotEmpty(children)) {
                        option.setChildren(children);
                    }
                    return option;
                })
                .collect(Collectors.toList());
    }


    @Override
    public Long saveDept(DeptDTO deptDTO) {
        // 校验部门名称是否存在
        DeptQuery deptQuery = new DeptQuery();
        deptQuery.setCode(deptDTO.getCode());
        List<DeptDO> deptDOS = queryList(deptQuery);

        Assert.isTrue(CollectionUtils.isEmpty(deptDOS), "部门编号已存在");

        // 生成部门路径(tree_path)，格式：父节点tree_path + , + 父节点ID，用于删除部门时级联删除子部门
        String treePath = generateDeptTreePath(deptDTO.getParentId());
        deptDTO.setTreePath(treePath);

        // 保存部门并返回部门ID
        Response<?> insert = insert(deptDTO);
        boolean result = insert.getIsSuccess();
        Assert.isTrue(result, "部门保存失败");

        return (Long) insert.getData();
    }

    @Override
    public Long updateDept(DeptDTO deptDTO) {
        // 校验部门名称/部门编号是否存在
        DeptQuery deptQuery = new DeptQuery();
        deptQuery.setCode(deptDTO.getCode());
        List<DeptDO> deptDOS = queryList(deptQuery);
        if (CollectionUtil.isNotEmpty(deptDOS)) {
            Assert.isTrue(deptDOS.get(0).getId().equals(deptDTO.getId()), "部门编号已存在");
        }

        // 生成部门路径(tree_path)，格式：父节点tree_path + , + 父节点ID，用于删除部门时级联删除子部门
        String treePath = generateDeptTreePath(deptDTO.getParentId());
        deptDTO.setTreePath(treePath);

        // 保存部门并返回部门ID
        boolean result = updateById(deptDTO).getIsSuccess();
        Assert.isTrue(result, "部门更新失败");

        return deptDTO.getId();
    }

    @Override
    public boolean deleteByIds(String ids, Long updateBy) {
        // 删除部门及子部门
        if (StrUtil.isNotBlank(ids)) {
            String[] menuIds = ids.split(",");
            for (String deptId : menuIds) {
                DeptDTO deptDTO = new DeptDTO();
                deptDTO.setId(Long.parseLong(deptId));
                deptDTO.setUpdateBy(updateBy);
                deleteById(deptDTO);
            }
        }
        return true;
    }


    /**
     * 部门路径生成
     *
     * @param parentId 父ID
     * @return 父节点路径以英文逗号(, )分割，eg: 1,2,3
     */
    private String generateDeptTreePath(Long parentId) {
        String treePath = null;
        if (SystemConstants.ROOT_NODE_ID.equals(parentId)) {
            treePath = String.valueOf(parentId);
        } else {
            DeptQuery deptQuery = new DeptQuery();
            deptQuery.setId(parentId);
            List<DeptDO> deptDOS = queryList(deptQuery);
            if (CollectionUtils.isNotEmpty(deptDOS)) {
                DeptDO parent = deptDOS.get(0);
                treePath = parent.getTreePath() + "," + parent.getId();
            }
        }
        return treePath;
    }

    @Override
    public DeptDO queryById(Long id) {
        DeptQuery deptQuery = new DeptQuery();
        deptQuery.setId(id);
        List<DeptDO> deptDOS = queryList(deptQuery);
        if (CollectionUtils.isNotEmpty(deptDOS)) {
            return deptDOS.get(0);
        }
        return null;
    }

    @Override
    public List<DeptDO> queryList(DeptQuery deptQuery) {
        return deptDAO.queryList(deptQuery);
    }

    @Override
    public PagedResponse<DeptDO> queryForPage(DeptQuery deptQuery) {
        int total = deptDAO.queryCount(deptQuery);
        List<DeptDO> doList = deptDAO.queryForPage(deptQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, deptQuery));
    }

    @Override
    public Response<?> insert(DeptDTO deptDTO) {
        DeptDO deptDO = deptDTODOConverterAssembler.dtoToDO(deptDTO);
        if (deptDAO.insert(deptDO) > 0) {
            return Response.writeSuccess("新增成功", deptDO.getId());
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(DeptDTO deptDTO) {
        DeptDO deptDO = deptDTODOConverterAssembler.dtoToDO(deptDTO);
        if (deptDAO.updateById(deptDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(DeptDTO deptDTO) {
        DeptDO deptDO = deptDTODOConverterAssembler.dtoToDO(deptDTO);
        if (deptDAO.deleteById(deptDO) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }
}