package com.yq.travel.assembler.dovsdto.system;

import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractDTODOConverterAssembler;
import com.yq.travel.entity.domain.system.NoticeDO;
import com.yq.travel.entity.dto.system.NoticeDTO;

@Component
public class NoticeDTODOConverterAssembler extends AbstractDTODOConverterAssembler<NoticeDTO, NoticeDO> {
    @Override
    public NoticeDO dtoToDO(NoticeDTO dtoObject) {
        NoticeDO noticeDO = new NoticeDO();
        noticeDO.setId(dtoObject.getId());
        noticeDO.setTitle(dtoObject.getTitle());
        noticeDO.setContent(dtoObject.getContent());
        noticeDO.setLevel(dtoObject.getLevel());
        noticeDO.setTargetType(dtoObject.getTargetType());
        noticeDO.setType(dtoObject.getType());
        noticeDO.setTargetUserIds(cn.hutool.core.collection.CollUtil.join(dtoObject.getTargetUserIds(), ","));
        noticeDO.setPublisherId(dtoObject.getPublisherId());
        noticeDO.setPublishStatus(dtoObject.getPublishStatus());
        noticeDO.setPublishTime(dtoObject.getPublishTime());
        noticeDO.setRevokeTime(dtoObject.getRevokeTime());
        noticeDO.setCreateBy(dtoObject.getCreateBy());
        noticeDO.setUpdateBy(dtoObject.getUpdateBy());
        return noticeDO;
    }
}