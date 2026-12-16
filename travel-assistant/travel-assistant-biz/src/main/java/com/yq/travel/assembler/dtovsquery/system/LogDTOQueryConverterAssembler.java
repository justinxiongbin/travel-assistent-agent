package com.yq.travel.assembler.dtovsquery.system;

import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractDTOQueryConverterAssembler;
import com.yq.travel.entity.dto.system.LogDTO;
import com.yq.travel.entity.query.system.LogQuery;

@Component
public class LogDTOQueryConverterAssembler extends AbstractDTOQueryConverterAssembler<LogDTO, LogQuery> {

}