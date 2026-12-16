package com.yq.travel.backend.service.travel;

import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.dao.travel.TravelCatalogStatusDAO;
import com.yq.travel.entity.dto.travel.TravelStatusDTO;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TravelCatalogStatusService {
    private final TravelCatalogStatusDAO dao;

    public boolean knowledgeBase(long id, TravelStatusDTO form) {
        return dao.knowledgeBase(id, form.requireStatus(), operatorId()) == 1;
    }

    public boolean sensitiveWord(long id, TravelStatusDTO form) {
        return dao.sensitiveWord(id, form.requireStatus(), operatorId()) == 1;
    }

    private static long operatorId() {
        Long id = SecurityUtils.getUserId();
        if (id == null || id <= 0) {
            throw new BusinessException(ResultCode.ACCESS_UNAUTHORIZED, "当前登录账号无有效用户 ID");
        }
        return id;
    }
}
