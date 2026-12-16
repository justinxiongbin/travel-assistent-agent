package com.yq.travel.service.system.impl;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.DictItemDTODOConverterAssembler;
import com.yq.travel.dao.system.DictItemDAO;
import com.yq.travel.entity.dto.system.DictItemDTO;
import com.yq.travel.entity.domain.system.DictItemDO;
import com.yq.travel.entity.query.system.DictItemQuery;
import org.apache.commons.collections4.CollectionUtils;

import com.yq.travel.service.system.DictItemService;

@Service
@RequiredArgsConstructor
public class DictItemServiceImpl implements DictItemService {

    private final DictItemDAO dictItemDAO;

    private final DictItemDTODOConverterAssembler dictItemDTODOConverterAssembler;

    @Override
    public DictItemDO queryById(Long id) {
        DictItemQuery dictItemQuery = new DictItemQuery();
        dictItemQuery.setId(id);
        List<DictItemDO> dictItemDOS = queryList(dictItemQuery);
        if (CollectionUtils.isNotEmpty(dictItemDOS)) {
            return dictItemDOS.get(0);
        }
        return null;
    }

    @Override
    public List<DictItemDO> queryList(DictItemQuery dictItemQuery) {
        return dictItemDAO.queryList(dictItemQuery);
    }

    @Override
    public PagedResponse<DictItemDO> queryForPage(DictItemQuery dictItemQuery) {
        int total = dictItemDAO.queryCount(dictItemQuery);
        List<DictItemDO> doList = dictItemDAO.queryForPage(dictItemQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, dictItemQuery));
    }

    @Override
    public Response<?> insert(DictItemDTO dictItemDTO) {
        DictItemDO dictItemDO = dictItemDTODOConverterAssembler.dtoToDO(dictItemDTO);
        if (dictItemDAO.insert(dictItemDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(DictItemDTO dictItemDTO) {
        DictItemDO dictItemDO = dictItemDTODOConverterAssembler.dtoToDO(dictItemDTO);
        if (dictItemDAO.updateById(dictItemDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> updateByIds(DictItemQuery dictItemQuery) {
        if (dictItemDAO.updateByIds(dictItemQuery) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long id) {
        if (dictItemDAO.deleteById(id) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    @Override
    public Response<?> deleteByCondition(DictItemQuery dictItemQuery) {
        if (dictItemDAO.deleteByCondition(dictItemQuery) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

}