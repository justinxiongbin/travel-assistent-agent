package com.yq.travel.service.operation.impl;

import com.yq.travel.assembler.dovsdto.operation.AboutInfoDTODOConverterAssembler;
import com.yq.travel.dao.operation.AboutInfoDAO;
import com.yq.travel.entity.domain.operation.AboutInfoDO;
import com.yq.travel.entity.dto.operation.AboutInfoDTO;
import com.yq.travel.entity.query.operation.AboutInfoQuery;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.service.operation.AboutInfoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 关于我们 Service 实现
 */
@Service
@RequiredArgsConstructor
public class AboutInfoServiceImpl implements AboutInfoService {

    private final AboutInfoDAO aboutInfoDAO;
    private final AboutInfoDTODOConverterAssembler aboutInfoDTODOConverterAssembler;

    @Override
    public List<AboutInfoDO> queryList(AboutInfoQuery query) {
        return aboutInfoDAO.queryList(query);
    }

    @Override
    public Response<Long> insert(AboutInfoDTO dto) {
        AboutInfoDO entityDO = aboutInfoDTODOConverterAssembler.dtoToDO(dto);
        if (aboutInfoDAO.insert(entityDO) > 0) {
            return Response.writeSuccess("新增成功", entityDO.getId());
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<Long> updateById(AboutInfoDTO dto) {
        AboutInfoDO entityDO = aboutInfoDTODOConverterAssembler.dtoToDO(dto);
        if (aboutInfoDAO.updateById(entityDO) > 0) {
            return Response.writeSuccess("修改成功", entityDO.getId());
        }
        return Response.writeError("修改失败");
    }

}
