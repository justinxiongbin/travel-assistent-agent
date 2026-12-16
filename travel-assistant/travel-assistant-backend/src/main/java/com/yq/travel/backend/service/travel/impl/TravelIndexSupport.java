package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;

import java.util.List;

final class TravelIndexSupport {

    private TravelIndexSupport() {
    }

    static long operatorId() {
        Long operator = SecurityUtils.getUserId();
        if (operator == null || operator < 1) {
            throw new BusinessException(ResultCode.ACCESS_UNAUTHORIZED, "当前登录账号无有效用户 ID");
        }
        return operator;
    }

    static void checkPage(TravelIndexQuery query, int maxState) {
        int page = query.getCurPage() == null ? 1 : query.getCurPage();
        int size = query.getPageSize() == null ? 10 : query.getPageSize();
        if (page < 1 || size < 1 || size > 100 || (page - 1L) * size > Integer.MAX_VALUE) {
            throw invalid("分页参数超出范围");
        }
        query.setCurPage(page);
        query.setPageSize(size);
        if (query.getStatus() != null) {
            checkStatus(query.getStatus());
        }
        Integer state = query.getIndexState();
        if (state != null && (state < 0 || state > maxState)) {
            throw invalid("索引状态超出范围");
        }
    }

    static void checkStatus(int status) {
        if (status != 0 && status != 1) {
            throw invalid("状态必须是 0（启用）或 1（停用）");
        }
    }

    static Long requireId(Long id) {
        if (id == null || id <= 0) {
            throw invalid("ID 必须为正整数");
        }
        return id;
    }

    static List<Long> requireIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw invalid("请提交要删除的记录 ID");
        }
        return ids.stream().map(TravelIndexSupport::requireId).distinct().toList();
    }

    static void requireRows(int affected, int expected) {
        if (affected != expected) {
            throw new BusinessException(ResultCode.USER_ERROR, "记录不存在或已删除");
        }
    }

    static BusinessException invalid(String message) {
        return new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, message);
    }
}
