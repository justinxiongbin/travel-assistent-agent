package com.yq.travel.backend.service.system.impl;

import cn.hutool.core.util.StrUtil;
import com.yq.travel.framework.biz.constants.RedisConstants;
import com.yq.travel.framework.biz.constants.SystemConstants;
import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.backend.entity.dto.system.EmailUpdateDTO;
import com.yq.travel.backend.entity.dto.system.MobileUpdateDTO;
import com.yq.travel.backend.entity.dto.system.PasswordUpdateDTO;
import com.yq.travel.framework.biz.enums.SmsTypeEnum;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.mail.MailService;
import com.yq.travel.backend.service.sms.SmsService;
import com.yq.travel.backend.service.system.BackendUserService;
import com.yq.travel.entity.domain.system.UserAuthInfoDO;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.dto.system.UserDTO;
import com.yq.travel.entity.dto.system.UserRoleDTO;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.service.system.RoleService;
import com.yq.travel.service.system.UserRoleService;
import com.yq.travel.service.system.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * @author 31598
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BackendUserServiceImpl implements BackendUserService {

    private final UserService userService;

    private final RoleService roleService;

    private final UserRoleService userRoleService;

    private final PasswordEncoder passwordEncoder;

    private final StringRedisTemplate redisTemplate;

    private final MailService mailService;

    private final SmsService smsService;

    /**
     * 根据用户名获取认证凭证信息
     *
     * @param username 用户名
     * @return 用户认证凭证信息 {@link UserAuthInfoDO}
     */
    @Override
    public UserAuthInfoDO getAuthInfoByUsername(String username) {
        UserAuthInfoDO userAuthInfo = userService.getAuthInfoByUsername(username);
        if (userAuthInfo != null) {
            Set<String> roles = userAuthInfo.getRoles();
            // 获取最大范围的数据权限
            Integer dataScope = roleService.getMaximumDataScope(roles);
            userAuthInfo.setDataScope(dataScope);
        }
        return userAuthInfo;
    }

    /**
     * 根据OpenID获取用户认证信息
     *
     * @param openId 微信OpenID
     * @return 用户认证信息
     */
    @Override
    public UserAuthInfoDO getAuthInfoByOpenId(String openId) {
        if (StrUtil.isBlank(openId)) {
            return null;
        }
        UserAuthInfoDO userAuthInfo = userService.getAuthInfoByOpenId(openId);
        if (userAuthInfo != null) {
            Set<String> roles = userAuthInfo.getRoles();
            // 获取最大范围的数据权限
            Integer dataScope = roleService.getMaximumDataScope(roles);
            userAuthInfo.setDataScope(dataScope);
        }
        return userAuthInfo;
    }

    /**
     * 根据手机号获取用户认证信息
     *
     * @param mobile 手机号
     * @return 用户认证信息
     */
    @Override
    public UserAuthInfoDO getAuthInfoByMobile(String mobile) {
        if (StrUtil.isBlank(mobile)) {
            return null;
        }
        UserAuthInfoDO userAuthInfo = userService.getAuthInfoByMobile(mobile);
        if (userAuthInfo != null) {
            Set<String> roles = userAuthInfo.getRoles();
            // 获取最大范围的数据权限
            Integer dataScope = roleService.getMaximumDataScope(roles);
            userAuthInfo.setDataScope(dataScope);
        }
        return userAuthInfo;
    }

    /**
     * 注册或绑定微信用户
     *
     * @param openId 微信OpenID
     * @return 是否成功
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean registerOrBindWechatUser(String openId) {
        if (StrUtil.isBlank(openId)) {
            return false;
        }

        // 查询是否已存在该openId的用户
        UserQuery userQuery = new UserQuery();
        userQuery.setOpenid(openId);
        List<UserDO> userDOS = userService.queryList(userQuery);

        if (CollectionUtils.isNotEmpty(userDOS)) {
            // 用户已存在，不需要注册
            return true;
        }

        // 创建新用户
        UserDTO newUser = new UserDTO();
        newUser.setNickname("微信用户");  // 默认昵称
        newUser.setUsername(openId);      // TODO 后续替换为手机号
        newUser.setOpenid(openId);
        newUser.setGender(0); // 保密
        newUser.setUpdateBy(SecurityUtils.getUserId());
        newUser.setPassword(SystemConstants.DEFAULT_PASSWORD);
        newUser.setCreateBy(SecurityUtils.getUserId());
//        newUser.setCreateAt(LocalDateTime.now());
//        newUser.setCreateAt(LocalDateTime.now());
//        newUser.setUpdateAt(LocalDateTime.now());
        userService.insert(newUser);
        // 为了默认系统管理员角色，这里按需调整，实际情况绑定已存在的系统用户，另一种情况是给默认游客角色，然后由系统管理员设置用户的角色
        UserRoleDTO userRole = new UserRoleDTO();
        userRole.setUserId(newUser.getId());
        userRole.setRoleId(1L);  // TODO 系统管理员
        userRoleService.insert(userRole);
        return true;
    }

    /**
     * 根据手机号和OpenID注册用户
     *
     * @param mobile 手机号
     * @param openId 微信OpenID
     * @return 是否成功
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean registerUserByMobileAndOpenId(String mobile, String openId) {
        if (StrUtil.isBlank(mobile) || StrUtil.isBlank(openId)) {
            return false;
        }
        // 先查询是否已存在手机号对应的用户
        UserQuery userQuery = new UserQuery();
        userQuery.setMobile(mobile);
        List<UserDO> userDOS = userService.queryList(userQuery);

        if (CollectionUtils.isNotEmpty(userDOS)) {
            UserDO existingUser = userDOS.get(0);
            // 如果存在用户但没绑定openId，则绑定openId
            if (StrUtil.isBlank(existingUser.getOpenid())) {
                return bindUserOpenId(existingUser.getId(), openId);
            }
            // 如果已经绑定了其他openId，则判断是否需要更新
            else if (!openId.equals(existingUser.getOpenid())) {
                return bindUserOpenId(existingUser.getId(), openId);
            }
            // 如果已经绑定了相同的openId，则不需要任何操作
            return true;
        }

        // 不存在用户，创建新用户
        UserDTO newUser = new UserDTO();
        newUser.setMobile(mobile);
        newUser.setOpenid(openId);
        newUser.setUsername(mobile); // 使用手机号作为用户名
        newUser.setNickname("微信用户_" + mobile.substring(mobile.length() - 4)); // 使用手机号后4位作为昵称
        newUser.setPassword(SystemConstants.DEFAULT_PASSWORD); // 使用加密的openId作为初始密码
        newUser.setGender(0); // 保密
        newUser.setCreateBy(SecurityUtils.getUserId());
//        newUser.setCreateAt(LocalDateTime.now());
//        newUser.setUpdateAt(LocalDateTime.now());
        userService.insert(newUser);
        // 为了默认系统管理员角色，这里按需调整，实际情况绑定已存在的系统用户，另一种情况是给默认游客角色，然后由系统管理员设置用户的角色
        UserRoleDTO userRole = new UserRoleDTO();
        userRole.setUserId(newUser.getId());
        userRole.setRoleId(1L);  // TODO 系统管理员
        userRoleService.insert(userRole);
        return true;
    }

    /**
     * 绑定用户微信OpenID
     *
     * @param userId 用户ID
     * @param openId 微信OpenID
     * @return 是否成功
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean bindUserOpenId(Long userId, String openId) {
        if (userId == null || StrUtil.isBlank(openId)) {
            return false;
        }

        // 检查是否已有其他用户绑定了此openId
        UserQuery userQuery = new UserQuery();
        userQuery.setId(userId);
        userQuery.setOpenid(openId);
        List<UserDO> userDOS = userService.queryList(userQuery);

        if (CollectionUtils.isNotEmpty(userDOS)) {
            log.warn("OpenID {} 已被用户 {} 绑定，无法为用户 {} 绑定", openId, userDOS.get(0).getId(), userId);
            return false;
        }

        // 更新用户openId
        UserDTO newUser = new UserDTO();
        newUser.setId(userId);
        newUser.setOpenid(openId);
        newUser.setUpdateBy(SecurityUtils.getUserId());
        return userService.updateById(newUser).getIsSuccess();
    }

    @Override
    public Response changeUserPassword(Long currUserId, PasswordUpdateDTO data) {
        UserQuery userQuery = new UserQuery();
        userQuery.setId(currUserId);
        List<UserDO> userDOS = userService.queryList(userQuery);
        if (CollectionUtils.isEmpty(userDOS)) {
            return Response.writeError("用户不存在");
        }
        UserDO user = userDOS.get(0);
        String oldPassword = data.getOldPassword();
        // 校验原密码
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException("原密码错误");
        }
        // 新旧密码不能相同
        if (passwordEncoder.matches(data.getNewPassword(), user.getPassword())) {
            throw new BusinessException("新密码不能与原密码相同");
        }
        // 判断新密码和确认密码是否一致
        if (passwordEncoder.matches(data.getNewPassword(), data.getConfirmPassword())) {
            throw new BusinessException("新密码和确认密码不一致");
        }

        String newPassword = data.getNewPassword();
        UserDTO updateUser = new UserDTO();
        updateUser.setId(currUserId);
        updateUser.setPassword(passwordEncoder.encode(newPassword));
        updateUser.setUpdateBy(SecurityUtils.getUserId());
        return userService.updateById(updateUser);
    }

    @Override
    public Response sendMobileCode(String mobile) {
        // String code = String.valueOf((int) ((Math.random() * 9 + 1) * 1000));
        // TODO 为了方便测试，验证码固定为 1234，实际开发中在配置了厂商短信服务后，可以使用上面的随机验证码
        String code = "1234";

        Map<String, String> templateParams = new HashMap<>();
        templateParams.put("code", code);
        boolean result = smsService.sendSms(mobile, SmsTypeEnum.CHANGE_MOBILE, templateParams);
        if (result) {
            // 缓存验证码，5分钟有效，用于更换手机号校验
            String redisCacheKey = StrUtil.format(RedisConstants.Captcha.MOBILE_CODE, mobile);
            redisTemplate.opsForValue().set(redisCacheKey, code, 5, TimeUnit.MINUTES);
            return Response.writeSuccess();
        }
        return Response.writeError("短信发送失败");
    }

    @Override
    public Response bindOrChangeMobile(MobileUpdateDTO data) {
        Long currentUserId = SecurityUtils.getUserId();

        UserQuery userQuery = new UserQuery();
        userQuery.setId(currentUserId);
        List<UserDO> userDOS = userService.queryList(userQuery);
        if (CollectionUtils.isEmpty(userDOS)) {
            throw new BusinessException("用户不存在");
        }

        // 校验验证码
        String inputVerifyCode = data.getCode();
        String mobile = data.getMobile();

        String cacheKey = StrUtil.format(RedisConstants.Captcha.MOBILE_CODE, mobile);

        String cachedVerifyCode = redisTemplate.opsForValue().get(cacheKey);

        if (StrUtil.isBlank(cachedVerifyCode)) {
            throw new BusinessException("验证码已过期");
        }
        if (!inputVerifyCode.equals(cachedVerifyCode)) {
            throw new BusinessException("验证码错误");
        }
        // 验证完成删除验证码
        redisTemplate.delete(cacheKey);
        UserDTO newUser = new UserDTO();
        newUser.setId(currentUserId);
        newUser.setMobile(mobile);
        newUser.setUpdateBy(currentUserId);
        return userService.updateById(newUser);
    }

    @Override
    public Response sendEmailCode(String email) {
        // TODO 为了方便测试，验证码固定为 1234，实际开发中在配置了邮箱服务后，可以使用上面的随机验证码
        String code = "1234";

        mailService.sendMail(email, "邮箱验证码", "您的验证码为：" + code + "，请在5分钟内使用");
        // 缓存验证码，5分钟有效，用于更换邮箱校验
        String redisCacheKey = StrUtil.format(RedisConstants.Captcha.EMAIL_CODE, email);
        redisTemplate.opsForValue().set(redisCacheKey, code, 5, TimeUnit.MINUTES);
        return Response.writeSuccess();
    }

    @Override
    public Response bindOrChangeEmail(EmailUpdateDTO data) {
        Long currentUserId = SecurityUtils.getUserId();

        UserQuery userQuery = new UserQuery();
        userQuery.setId(currentUserId);
        List<UserDO> userDOS = userService.queryList(userQuery);
        if (CollectionUtils.isEmpty(userDOS)) {
            throw new BusinessException("用户不存在");
        }

        // 获取前端输入的验证码
        String inputVerifyCode = data.getCode();

        // 获取缓存的验证码
        String email = data.getEmail();
        String redisCacheKey = StrUtil.format(RedisConstants.Captcha.EMAIL_CODE, email);
        String cachedVerifyCode = redisTemplate.opsForValue().get(redisCacheKey);

        if (StrUtil.isBlank(cachedVerifyCode)) {
            throw new BusinessException("验证码已过期");
        }

        if (!inputVerifyCode.equals(cachedVerifyCode)) {
            throw new BusinessException("验证码错误");
        }
        // 验证完成删除验证码
        redisTemplate.delete(redisCacheKey);
        //更新邮箱
        UserDTO userDTO = new UserDTO();
        userDTO.setId(currentUserId);
        userDTO.setEmail(email);
        userDTO.setUpdateBy(currentUserId);
        return userService.updateById(userDTO);
    }

    @Override
    public List<Option<String>> listUserOptions() {
        UserQuery userQuery = new UserQuery();
        userQuery.setStatus(0);
        List<UserDO> userDOS = userService.queryList(userQuery);

        return userDOS.stream()
                .filter(user -> Objects.nonNull(user.getId()))
                .map(user -> new Option<>(
                        String.valueOf(user.getId()),
                        user.getNickname()
                ))
                .collect(Collectors.toList());
    }


}
