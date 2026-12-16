package com.yq.travel.dao.system;

import java.util.List;
import java.util.Set;

import com.yq.travel.entity.domain.system.UserAuthInfoDO;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.query.system.UserQuery;
import org.apache.ibatis.annotations.Param;

public interface UserDAO {

    List<UserDO> queryList(UserQuery userQuery);

    int queryCount(UserQuery userQuery);

    List<UserDO> queryForPage(UserQuery userQuery);
    
    int insert(UserDO userDO);

    int updateById(UserDO userDO);
    
    int deleteById(Long id);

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

    int deleteByIds(@Param("ids") Set<Long> ids);

    UserDO getUserProfile(@Param("userId") Long userId);

}
