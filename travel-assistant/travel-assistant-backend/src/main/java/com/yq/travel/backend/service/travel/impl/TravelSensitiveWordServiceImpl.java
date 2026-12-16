package com.yq.travel.backend.service.travel.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.travel.TravelSensitiveWordService;
import com.yq.travel.assembler.dovsdto.travel.TravelSensitiveWordDTODOConverterAssembler;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.dao.travel.TravelSensitiveWordDAO;
import com.yq.travel.entity.domain.travel.TravelSensitiveWordDO;
import com.yq.travel.entity.dto.travel.TravelSensitiveWordDTO;
import com.yq.travel.entity.query.travel.TravelSensitiveWordQuery;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TravelSensitiveWordServiceImpl implements TravelSensitiveWordService {

    private final TravelSensitiveWordDAO travelSensitiveWordDAO;

    private final TravelSensitiveWordDTODOConverterAssembler travelSensitiveWordDTODOConverterAssembler;

    @Override
    public TravelSensitiveWordDO queryById(Long id) {
        TravelSensitiveWordDO travelSensitiveWordDO = travelSensitiveWordDAO.queryById(requireId(id));
        if (travelSensitiveWordDO == null) {
            throw new BusinessException(ResultCode.USER_ERROR, "记录不存在");
        }
        return travelSensitiveWordDO;
    }

    @Override
    public List<TravelSensitiveWordDO> queryList(TravelSensitiveWordQuery travelSensitiveWordQuery) {
        return travelSensitiveWordDAO.queryList(travelSensitiveWordQuery);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelSensitiveWordDO> queryForPage(TravelSensitiveWordQuery travelSensitiveWordQuery) {
        if (travelSensitiveWordQuery == null) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "缺少分页参数");
        }
        int total = travelSensitiveWordDAO.queryCount(travelSensitiveWordQuery);
        List<TravelSensitiveWordDO> travelSensitiveWordDOList = total == 0 ? List.of() : travelSensitiveWordDAO.queryForPage(travelSensitiveWordQuery);
        return PagedResponse.writeSuccess(travelSensitiveWordDOList, new Pagination(total, travelSensitiveWordQuery));
    }

    @Transactional
    @Override
    public Response<Long> insert(TravelSensitiveWordDTO travelSensitiveWordDTO) {
        long operatorId = requireOperatorId();
        TravelSensitiveWordDO travelSensitiveWordDO = travelSensitiveWordDTODOConverterAssembler.dtoToDO(travelSensitiveWordDTO);
        travelSensitiveWordDO.setId(null);
        travelSensitiveWordDO.setCreateBy(operatorId);
        travelSensitiveWordDO.setUpdateBy(operatorId);
        if (travelSensitiveWordDAO.insert(travelSensitiveWordDO) == 0) {
            return Response.writeError("新增失败");
        }
        if (travelSensitiveWordDO.getId() == null) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "未取得新增记录 ID");
        }
        return Response.writeSuccess("新增成功", travelSensitiveWordDO.getId());
    }

    @Transactional
    @Override
    public Response<Void> updateById(Long id, TravelSensitiveWordDTO travelSensitiveWordDTO) {
        long operatorId = requireOperatorId();
        long checkedId = requireId(id);
        TravelSensitiveWordDO travelSensitiveWordDO = travelSensitiveWordDTODOConverterAssembler.dtoToDO(travelSensitiveWordDTO);
        travelSensitiveWordDO.setId(checkedId);
        travelSensitiveWordDO.setUpdateBy(operatorId);
        if (travelSensitiveWordDO.getWord() == null
                && travelSensitiveWordDO.getRemark() == null) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "未提交可修改字段");
        }
        if (travelSensitiveWordDAO.updateById(travelSensitiveWordDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Transactional
    @Override
    public Response<Void> deleteByIds(List<Long> ids) {
        long operatorId = requireOperatorId();
        List<Long> checkedIds = requireIds(ids);
        TravelSensitiveWordQuery travelSensitiveWordQuery = new TravelSensitiveWordQuery();
        travelSensitiveWordQuery.setIdList(checkedIds);
        travelSensitiveWordQuery.setUpdateBy(operatorId);
        if (travelSensitiveWordDAO.deleteByIds(travelSensitiveWordQuery) != checkedIds.size()) {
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
        ids.forEach(TravelSensitiveWordServiceImpl::requireId);
        return ids.stream().distinct().toList();
    }

}
