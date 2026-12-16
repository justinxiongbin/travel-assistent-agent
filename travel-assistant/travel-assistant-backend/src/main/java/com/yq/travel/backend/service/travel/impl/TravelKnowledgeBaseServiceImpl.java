package com.yq.travel.backend.service.travel.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.travel.TravelKnowledgeBaseService;
import com.yq.travel.assembler.dovsdto.travel.TravelKnowledgeBaseDTODOConverterAssembler;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.dao.travel.TravelKnowledgeBaseDAO;
import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.entity.dto.travel.TravelKnowledgeBaseDTO;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TravelKnowledgeBaseServiceImpl implements TravelKnowledgeBaseService {

    private final TravelKnowledgeBaseDAO travelKnowledgeBaseDAO;
    private final TravelCatalogGuard guard;

    private final TravelKnowledgeBaseDTODOConverterAssembler travelKnowledgeBaseDTODOConverterAssembler;

    @Override
    public TravelKnowledgeBaseDO queryById(Long id) {
        TravelKnowledgeBaseDO travelKnowledgeBaseDO = travelKnowledgeBaseDAO.queryById(requireId(id));
        if (travelKnowledgeBaseDO == null) {
            throw new BusinessException(ResultCode.USER_ERROR, "记录不存在");
        }
        return travelKnowledgeBaseDO;
    }

    @Override
    public List<TravelKnowledgeBaseDO> queryList(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery) {
        return travelKnowledgeBaseDAO.queryList(travelKnowledgeBaseQuery);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelKnowledgeBaseDO> queryForPage(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery) {
        if (travelKnowledgeBaseQuery == null) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "缺少分页参数");
        }
        int total = travelKnowledgeBaseDAO.queryCount(travelKnowledgeBaseQuery);
        List<TravelKnowledgeBaseDO> travelKnowledgeBaseDOList = total == 0 ? List.of() : travelKnowledgeBaseDAO.queryForPage(travelKnowledgeBaseQuery);
        return PagedResponse.writeSuccess(travelKnowledgeBaseDOList, new Pagination(total, travelKnowledgeBaseQuery));
    }

    @Transactional
    @Override
    public Response<Long> insert(TravelKnowledgeBaseDTO travelKnowledgeBaseDTO) {
        long operatorId = requireOperatorId();
        TravelKnowledgeBaseDO travelKnowledgeBaseDO = travelKnowledgeBaseDTODOConverterAssembler.dtoToDO(travelKnowledgeBaseDTO);
        travelKnowledgeBaseDO.setId(null);
        guard.library(null, travelKnowledgeBaseDO);
        travelKnowledgeBaseDO.setCreateBy(operatorId);
        travelKnowledgeBaseDO.setUpdateBy(operatorId);
        if (travelKnowledgeBaseDAO.insert(travelKnowledgeBaseDO) == 0) {
            return Response.writeError("新增失败");
        }
        if (travelKnowledgeBaseDO.getId() == null) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "未取得新增记录 ID");
        }
        return Response.writeSuccess("新增成功", travelKnowledgeBaseDO.getId());
    }

    @Transactional
    @Override
    public Response<Void> updateById(Long id, TravelKnowledgeBaseDTO travelKnowledgeBaseDTO) {
        long operatorId = requireOperatorId();
        long checkedId = requireId(id);
        TravelKnowledgeBaseDO travelKnowledgeBaseDO = travelKnowledgeBaseDTODOConverterAssembler.dtoToDO(travelKnowledgeBaseDTO);
        travelKnowledgeBaseDO.setId(checkedId);
        guard.library(checkedId, travelKnowledgeBaseDO);
        travelKnowledgeBaseDO.setUpdateBy(operatorId);
        if (travelKnowledgeBaseDO.getDistrictId() == null
                && travelKnowledgeBaseDO.getName() == null) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "未提交可修改字段");
        }
        if (travelKnowledgeBaseDAO.updateById(travelKnowledgeBaseDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Transactional
    @Override
    public Response<Void> deleteByIds(List<Long> ids) {
        long operatorId = requireOperatorId();
        List<Long> checkedIds = requireIds(ids);
        checkedIds.stream().sorted().forEach(guard::libraryUnused);
        TravelKnowledgeBaseQuery travelKnowledgeBaseQuery = new TravelKnowledgeBaseQuery();
        travelKnowledgeBaseQuery.setIdList(checkedIds);
        travelKnowledgeBaseQuery.setUpdateBy(operatorId);
        if (travelKnowledgeBaseDAO.deleteByIds(travelKnowledgeBaseQuery) != checkedIds.size()) {
            throw new BusinessException(ResultCode.USER_ERROR, "部分记录不存在或已删除");
        }
        return Response.writeSuccess("删除成功");
    }

    private static long requireOperatorId() {
        Long operatorId = SecurityUtils.getUserId();
        if (operatorId == null || operatorId <= 0) {
            throw new BusinessException(ResultCode.ACCESS_UNAUTHORIZED, "当前登录账号无有效用户 ID");
        }
        return operatorId;
    }

    private static long requireId(Long id) {
        if (id == null || id <= 0) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "ID 必须为正整数");
        }
        return id;
    }

    private static List<Long> requireIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ResultCode.REQUEST_REQUIRED_PARAMETER_IS_EMPTY, "请提交要删除的记录 ID");
        }
        ids.forEach(TravelKnowledgeBaseServiceImpl::requireId);
        return ids.stream().distinct().toList();
    }

}
