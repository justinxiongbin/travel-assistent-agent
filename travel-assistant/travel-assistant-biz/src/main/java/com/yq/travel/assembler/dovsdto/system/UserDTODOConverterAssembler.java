package com.yq.travel.assembler.dovsdto.system;

import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractDTODOConverterAssembler;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.dto.system.UserDTO;

@Component
public class UserDTODOConverterAssembler extends AbstractDTODOConverterAssembler<UserDTO, UserDO> {

}