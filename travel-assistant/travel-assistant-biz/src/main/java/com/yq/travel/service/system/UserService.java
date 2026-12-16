package com.yq.travel.service.system;

import java.util.List;

import com.yq.travel.entity.domain.system.UserAuthInfoDO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.dto.system.UserDTO;

public interface UserService {

	UserDO queryById(Long id);

	List<UserDO> queryList(UserQuery userQuery);

	PagedResponse<UserDO> queryForPage(UserQuery userQuery);

	Response<Boolean> insert(UserDTO userDTO);

	Response<Boolean> updateById(UserDTO userDTO);

	Response<?> deleteById(Long id);


	/**
	 * 根据用户名获取认证信息
	 *
	 * @param username 用户名
	 * @return 认证信息
	 */
	UserAuthInfoDO getAuthInfoByUsername(String username);


	/**
	 * 根据微信openid获取用户认证信息
	 *
	 * @param openid 微信openid
	 * @return 认证信息
	 */
	UserAuthInfoDO getAuthInfoByOpenId(String openid);

	/**
	 * 根据手机号获取用户认证信息
	 *
	 * @param mobile 手机号
	 * @return 认证信息
	 */
	UserAuthInfoDO getAuthInfoByMobile(String mobile);

	Response deleteByIds(String ids);

	UserDO getUserProfile(Long userId);

}
