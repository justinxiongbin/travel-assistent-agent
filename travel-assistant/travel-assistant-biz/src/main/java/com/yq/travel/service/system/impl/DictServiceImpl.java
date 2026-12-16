package com.yq.travel.service.system.impl;

import java.util.List;

import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yq.travel.assembler.dovsdto.system.DictDTODOConverterAssembler;
import com.yq.travel.dao.system.DictDAO;
import com.yq.travel.entity.domain.system.DictDO;
import com.yq.travel.entity.domain.system.DictItemDO;
import com.yq.travel.entity.dto.system.DictDTO;
import com.yq.travel.entity.query.system.DictItemQuery;
import com.yq.travel.entity.query.system.DictQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.DictItemService;
import com.yq.travel.service.system.DictService;

import cn.hutool.core.lang.Assert;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DictServiceImpl implements DictService {

    private final DictDAO dictDAO;

    private final DictDTODOConverterAssembler dictDTODOConverterAssembler;

    private final DictItemService dictItemService;


    @Transactional
    @Override
    public boolean updateDict(DictDTO dictForm) {
        // 获取字典
        DictQuery dictQuery = new DictQuery();
        dictQuery.setId(dictForm.getId());
        List<DictDO> dictDOS = queryList(dictQuery);
        if (CollectionUtils.isEmpty(dictDOS)) {
            throw new BusinessException("字典不存在");
        }
        // 校验 code 是否唯一
        String dictCode = dictForm.getDictCode();
        DictDO entity = dictDOS.get(0);
        if (!entity.getDictCode().equals(dictCode)) {
            DictQuery newCodeQuery = new DictQuery();
            newCodeQuery.setDictCode(dictCode);
            List<DictDO> newDictDos = queryList(newCodeQuery);
            Assert.isTrue(CollectionUtils.isEmpty(newDictDos), "字典编码已存在");
        }
        // 更新字典
        DictDO dict = dictDTODOConverterAssembler.dtoToDO(dictForm);
        boolean result = dictDAO.updateById(dict) > 0;
        if (result) {
            // 更新字典数据
            DictItemQuery dictItemQuery = new DictItemQuery();
            dictItemQuery.setDictCode(entity.getDictCode());
            List<DictItemDO> dictItemList = dictItemService.queryList(dictItemQuery);
            if (CollectionUtils.isNotEmpty(dictItemList)) {
                List<Long> dictItemIds = dictItemList.stream().map(DictItemDO::getId).toList();
                DictItemQuery dictItem = new DictItemQuery();
                dictItem.setIdList(dictItemIds);
                dictItem.setDictCode(dict.getDictCode());
                dictItem.setUpdateBy(dictForm.getUpdateBy());
                dictItemService.updateByIds(dictItem);
            }
        }
        return result;
    }

    /**
     * 删除字典
     *
     * @param ids 字典ID列表
     */
    @Transactional
    @Override
    public void deleteDictByIds(List<Long> ids) {
        // 删除字典
        DictQuery dictDelete = new DictQuery();
        dictDelete.setIdList(ids);
        dictDAO.deleteByIds(dictDelete);

        // 删除字典项
        List<DictDO> list = queryList(dictDelete);
        if (!list.isEmpty()) {
            List<String> dictCodes = list.stream().map(DictDO::getDictCode).toList();
            DictItemQuery dictItemQuery = new DictItemQuery();
            dictItemQuery.setDictCodeList(dictCodes);
            dictItemService.deleteByCondition(dictItemQuery);
        }
    }

    @Override
    public List<String> getDictCodesByIds(List<Long> ids) {
        if (CollectionUtils.isEmpty(ids)) {
            return List.of();
        }
        DictQuery query = new DictQuery();
        query.setIdList(ids);
        return queryList(query).stream().map(DictDO::getDictCode).toList();
    }

    @Override
    public DictDO queryById(Long id) {
        DictQuery dictQuery = new DictQuery();
        dictQuery.setId(id);
        List<DictDO> dictDOS = queryList(dictQuery);
        if (CollectionUtils.isNotEmpty(dictDOS)) {
            return dictDOS.get(0);
        }
        return null;
    }

    @Override
    public List<DictDO> queryList(DictQuery dictQuery) {
        return dictDAO.queryList(dictQuery);
    }

    @Override
    public PagedResponse<DictDO> queryForPage(DictQuery dictQuery) {
        int total = dictDAO.queryCount(dictQuery);
        List<DictDO> doList = dictDAO.queryForPage(dictQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, dictQuery));
    }

    @Override
    public Response<?> insert(DictDTO dictDTO) {
        DictQuery dictQuery = new DictQuery();
        dictQuery.setDictCode(dictDTO.getDictCode());
        List<DictDO> dictDOS = queryList(dictQuery);
        Assert.isTrue(CollectionUtils.isEmpty(dictDOS), "字典编码已存在");

        DictDO dictDO = dictDTODOConverterAssembler.dtoToDO(dictDTO);
        if (dictDAO.insert(dictDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(DictDTO dictDTO) {
        DictDO dictDO = dictDTODOConverterAssembler.dtoToDO(dictDTO);
        if (dictDAO.updateById(dictDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long id) {
        if (dictDAO.deleteById(id) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

}