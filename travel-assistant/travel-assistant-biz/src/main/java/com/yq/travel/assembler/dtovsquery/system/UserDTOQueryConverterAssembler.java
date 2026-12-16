package com.yq.travel.assembler.dtovsquery.system;

import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractDTOQueryConverterAssembler;
import com.yq.travel.entity.dto.system.UserDTO;
import com.yq.travel.entity.query.system.UserQuery;

@Component
public class UserDTOQueryConverterAssembler extends AbstractDTOQueryConverterAssembler<UserDTO, UserQuery> {

}