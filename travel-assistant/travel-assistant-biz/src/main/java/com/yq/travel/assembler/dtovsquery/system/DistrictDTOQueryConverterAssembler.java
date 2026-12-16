package com.yq.travel.assembler.dtovsquery.system;

import com.yq.travel.entity.dto.system.DistrictDTO;
import com.yq.travel.entity.query.system.DistrictQuery;
import com.yq.travel.framework.convertor.AbstractDTOQueryConverterAssembler;
import org.springframework.stereotype.Component;

/**
 * 行政区域表 DTO-Query 转换器
 */
@Component
public class DistrictDTOQueryConverterAssembler extends AbstractDTOQueryConverterAssembler<DistrictDTO, DistrictQuery> {
}
