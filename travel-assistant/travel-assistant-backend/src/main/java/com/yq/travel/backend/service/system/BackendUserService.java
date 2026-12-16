package com.yq.travel.backend.service.system;

import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.backend.entity.dto.system.EmailUpdateDTO;
import com.yq.travel.backend.entity.dto.system.MobileUpdateDTO;
import com.yq.travel.backend.entity.dto.system.PasswordUpdateDTO;
import com.yq.travel.entity.domain.system.UserAuthInfoDO;
import com.yq.travel.framework.arch.contract.Response;

import java.util.List;

public interface BackendUserService {

    UserAuthInfoDO getAuthInfoByUsername(String username);

    UserAuthInfoDO getAuthInfoByOpenId(String openId);

    UserAuthInfoDO getAuthInfoByMobile(String phoneNumber);

    boolean registerUserByMobileAndOpenId(String mobile, String openId);

    boolean registerOrBindWechatUser(String openId);

    boolean bindUserOpenId(Long userId, String openId);

    Response changeUserPassword(Long currUserId, PasswordUpdateDTO data);

    Response sendMobileCode(String mobile);

    Response bindOrChangeMobile(MobileUpdateDTO data);

    Response sendEmailCode(String email);

    Response bindOrChangeEmail(EmailUpdateDTO data);

    List<Option<String>> listUserOptions();
}
