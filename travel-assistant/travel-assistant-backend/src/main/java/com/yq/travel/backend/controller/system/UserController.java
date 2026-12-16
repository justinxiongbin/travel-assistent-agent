package com.yq.travel.backend.controller.system;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.yq.travel.assembler.dovsvo.system.UserVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.UserDTOQueryConverterAssembler;
import com.yq.travel.backend.security.token.TokenManager;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.biz.constants.SystemConstants;
import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.backend.entity.dto.system.*;
import com.yq.travel.backend.entity.vo.system.CurrentUserVO;
import com.yq.travel.backend.security.service.PermissionService;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.system.BackendUserService;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.validation.FormGroup;
import com.yq.travel.framework.validation.QueryGroup;
import org.apache.commons.collections4.CollectionUtils;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.common.annotation.RepeatSubmit;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.entity.dto.system.UserDTO;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.entity.vo.system.UserVO;
import com.yq.travel.service.system.UserService;

import cn.idev.excel.EasyExcel;
import cn.idev.excel.ExcelWriter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 用户控制层
 *
 * @author Ray.Hao
 * @since 2022/10/16
 */
@Tag(name = "02.用户接口")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    private final UserDTOQueryConverterAssembler userDTOQueryConverterAssembler;

    private final UserVODOConverterAssembler userVODOConverterAssembler;

    private final PermissionService permissionService;

    private final PasswordEncoder passwordEncoder;

    private final BackendUserService backendUserService;

    private final TokenManager tokenManager;

    @Operation(summary = "用户分页列表")
    @GetMapping
    @Log(value = "用户分页列表", module = LogModuleEnum.USER)
    public PageResult<UserVO> getUserList(@Validated(QueryGroup.class) UserDTO queryParams) {
        UserQuery userQuery = userDTOQueryConverterAssembler.completeQuery(queryParams);

        PagedResponse<UserDO> pagedResponse = userService.queryForPage(userQuery);
        return PageResult.success(userVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "新增用户")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:user:create')")
    @RepeatSubmit
    @Log(value = "新增用户", module = LogModuleEnum.USER)
    public Result<?> saveUser(@RequestBody @Validated(FormGroup.class) UserDTO userDTO) {

        // 设置默认加密密码
        String defaultEncryptPwd = passwordEncoder.encode(SystemConstants.DEFAULT_PASSWORD);
        userDTO.setPassword(defaultEncryptPwd);
        userDTO.setCreateBy(SecurityUtils.getUserId());
        Response<Boolean> insert = userService.insert(userDTO);
        if (insert.getIsSuccess()) {
            // 当权限变更时清除被修改用户的登录态
            if (insert.getData()) {
                tokenManager.invalidateUserSessions(userDTO.getId());
            }
        }
        return Result.judge(insert.getIsSuccess());
    }

    @Operation(summary = "获取用户表单数据")
    @GetMapping("/{userId}/form")
    @PreAuthorize("@ss.hasPerm('sys:user:update')")
    @Log(value = "用户表单数据", module = LogModuleEnum.USER)
    public Result<UserVO> getUserForm(@Parameter(description = "用户ID") @PathVariable("userId") Long userId) {
        UserQuery userQuery = new UserQuery();
        userQuery.setId(userId);
        userQuery.setIsDelete(0);
        List<UserDO> userDOS = userService.queryList(userQuery);
        if (CollectionUtils.isEmpty(userDOS)) {
            return Result.failed("未查询到用户信息");
        }
        UserDO userDO = userDOS.get(0);
        UserVO vo = userVODOConverterAssembler.completeVO(userDO);
        return Result.success(vo);
    }

    @Operation(summary = "修改用户")
    @PutMapping(value = "/{userId}")
    @PreAuthorize("@ss.hasPerm('sys:user:update')")
    @Log(value = "修改用户", module = LogModuleEnum.USER)
    public Result<Void> updateUser(@Parameter(description = "用户ID") @PathVariable("userId") Long userId,
                                   @RequestBody @Validated(FormGroup.class) UserDTO userForm) {
        UserQuery userQuery = new UserQuery();
        userQuery.setId(userId);
        userQuery.setIsDelete(0);
        List<UserDO> userDOS = userService.queryList(userQuery);
        if (CollectionUtils.isEmpty(userDOS)) {
            return Result.failed("用户不存在");
        }
        UserDO existUser = userDOS.get(0);

        userForm.setId(userId);
        userForm.setUpdateBy(SecurityUtils.getUserId());
        Response<Boolean> response = userService.updateById(userForm);
        if (response.getIsSuccess()) {
            // 当权限变更时清除被修改用户的登录态（跳过自己，否则当前请求也会被踢出）
            if (response.getData() && !userId.equals(SecurityUtils.getUserId())) {
                tokenManager.invalidateUserSessions(userId);
            }
        }
        return Result.judge(response.getIsSuccess());
    }

    @Operation(summary = "删除用户")
    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('sys:user:delete')")
    @Log(value = "删除用户", module = LogModuleEnum.USER)
    public Result<Void> deleteUsers(@Parameter(description = "用户ID，多个以英文逗号(,)分割") @PathVariable("ids") String ids) {
        boolean result = userService.deleteByIds(ids).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "修改用户状态")
    @PatchMapping(value = "/{userId}/status")
    @PreAuthorize("@ss.hasPerm('sys:user:update')")
    @Log(value = "修改用户状态", module = LogModuleEnum.USER)
    public Result<Void> updateUserStatus(
            @Parameter(description = "用户ID") @PathVariable("userId") Long userId,
            @Parameter(description = "用户状态(0:启用;1:禁用)") @RequestParam("status") Integer status) {
        UserDTO userDTO = new UserDTO();
        userDTO.setId(userId);
        userDTO.setStatus(status);
        userDTO.setUpdateBy(SecurityUtils.getUserId());
        boolean result = userService.updateById(userDTO).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "获取当前登录用户信息")
    @GetMapping("/me")
    @Log(value = "获取当前登录用户信息", module = LogModuleEnum.USER)
    public Result<CurrentUserVO> getCurrentUser() {
        UserQuery userQuery = new UserQuery();
        userQuery.setUsername(SecurityUtils.getUsername());
        List<UserDO> userDOS = userService.queryList(userQuery);
        if (CollectionUtils.isNotEmpty(userDOS)) {
            CurrentUserVO currentUserVO = new CurrentUserVO();
            currentUserVO.setUserId(userDOS.get(0).getId());
            currentUserVO.setUsername(userDOS.get(0).getUsername());
            currentUserVO.setNickname(userDOS.get(0).getNickname());
            currentUserVO.setAvatar(userDOS.get(0).getAvatar());
            currentUserVO.setRoles(SecurityUtils.getRoles());
            if (CollectionUtils.isNotEmpty(currentUserVO.getRoles())) {
                Set<String> perms = permissionService.getRolePermsFormCache(currentUserVO.getRoles());
                currentUserVO.setPerms(perms);
            }
            currentUserVO.setIsRoot(SecurityUtils.isRoot());
            return Result.success(currentUserVO);
        }
        return Result.failed("用户信息不存在");
    }

    @Operation(summary = "用户导入模板下载")
    @GetMapping("/template")
    @Log(value = "用户导入模板下载", module = LogModuleEnum.USER)
    public void downloadTemplate(HttpServletResponse response) {
        String fileName = "用户导入模板.xlsx";
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));

        String fileClassPath = "templates" + File.separator + "excel" + File.separator + fileName;
        InputStream inputStream = this.getClass().getClassLoader().getResourceAsStream(fileClassPath);

        try (ServletOutputStream outputStream = response.getOutputStream();
             ExcelWriter excelWriter = EasyExcel.write(outputStream).withTemplate(inputStream).build()) {
            excelWriter.finish();
        } catch (IOException e) {
            throw new RuntimeException("用户导入模板下载失败", e);
        }
    }

//    @Operation(summary = "导入用户")
//    @PostMapping("/import")
//    @PreAuthorize("@ss.hasPerm('sys:user:import')")
//    @Log(value = "导入用户", module = LogModuleEnum.USER)
//    public Result<ExcelResult> importUsers(MultipartFile file) throws IOException {
//        UserImportListener listener = new UserImportListener();
//        ExcelUtils.importExcel(file.getInputStream(), UserImportDTO.class, listener);
//        return Result.success(listener.getExcelResult());
//    }
//
//    @Operation(summary = "导出用户")
//    @GetMapping("/export")
//    @PreAuthorize("@ss.hasPerm('sys:user:export')")
//    @Log(value = "导出用户", module = LogModuleEnum.USER)
//    public void exportUsers(UserQuery queryParams, HttpServletResponse response) throws IOException {
//        String fileName = "用户列表.xlsx";
//        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
//        response.setHeader("Content-Disposition", "attachment; filename=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
//
//        List<UserExportDTO> exportUserList = userService.listExportUsers(queryParams);
//        EasyExcel.write(response.getOutputStream(), UserExportDTO.class).sheet("用户列表")
//                .doWrite(exportUserList);
//    }

    @Operation(summary = "获取个人中心用户信息")
    @GetMapping("/profile")
    @Log(value = "获取个人中心用户信息", module = LogModuleEnum.USER)
    public Result<UserVO> getUserProfile() {
        Long userId = SecurityUtils.getUserId();
        UserDO userDO = userService.getUserProfile(userId);
        return Result.success(userVODOConverterAssembler.completeVO(userDO));
    }

    @Operation(summary = "个人中心修改用户信息")
    @PutMapping("/profile")
    @Log(value = "个人中心修改用户信息", module = LogModuleEnum.USER)
    public Result<?> updateUserProfile(@RequestBody @Validated(FormGroup.class) UserDTO userDTO) {
        userDTO.setId(SecurityUtils.getUserId());
        userDTO.setUpdateBy(SecurityUtils.getUserId());
        boolean result = userService.updateById(userDTO).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "重置指定用户密码")
    @PutMapping(value = "/{userId}/password/reset")
    @PreAuthorize("@ss.hasPerm('sys:user:reset-password')")
    public Result<?> resetUserPassword(
            @Parameter(description = "用户ID") @PathVariable("userId") Long userId,
            @RequestParam("password") String password) {
        UserDTO userDTO = new UserDTO();
        userDTO.setId(userId);
        userDTO.setPassword(passwordEncoder.encode(password));
        userDTO.setUpdateBy(SecurityUtils.getUserId());
        boolean result = userService.updateById(userDTO).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "当前用户修改密码")
    @PutMapping(value = "/password")
    public Result<?> changeCurrentUserPassword(@RequestBody PasswordUpdateDTO data) {
        Long currUserId = SecurityUtils.getUserId();
        boolean result = backendUserService.changeUserPassword(currUserId, data).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "发送短信验证码（绑定或更换手机号）")
    @PostMapping(value = "/mobile/code")
    public Result<?> sendMobileCode(
            @Parameter(description = "手机号码", required = true) @RequestParam("mobile") String mobile) {
        boolean result = backendUserService.sendMobileCode(mobile).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "绑定或更换手机号")
    @PutMapping(value = "/mobile")
    public Result<?> bindOrChangeMobile(@RequestBody @Validated MobileUpdateDTO data) {
        boolean result = backendUserService.bindOrChangeMobile(data).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "发送邮箱验证码（绑定或更换邮箱）")
    @PostMapping(value = "/email/code")
    public Result<Void> sendEmailCode(@Parameter(description = "邮箱地址", required = true) @RequestParam("email") String email) {
        backendUserService.sendEmailCode(email);
        return Result.success();
    }

    @Operation(summary = "绑定或更换邮箱")
    @PutMapping(value = "/email")
    public Result<?> bindOrChangeEmail(@RequestBody @Validated EmailUpdateDTO data) {
        boolean result = backendUserService.bindOrChangeEmail(data).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "获取用户下拉选项")
    @GetMapping("/options")
    public Result<List<Option<String>>> listUserOptions() {
        List<Option<String>> list = backendUserService.listUserOptions();
        return Result.success(list);
    }

    @Operation(summary = "获取用户下拉选项（通用不分页查询）")
    @GetMapping("/options/list")
    public Result<List<Option<String>>> listUserOptionsByQuery(@ParameterObject UserDTO userDTO) {
        UserQuery userQuery = userDTOQueryConverterAssembler.completeQuery(userDTO);
        List<UserDO> users = userService.queryList(userQuery);
        List<Option<String>> list = users.stream()
                .filter(u -> u.getId() != null)
                .map(u -> {
                    String label = u.getNickname() != null ? u.getNickname()
                            : (u.getUsername() != null ? u.getUsername() : String.valueOf(u.getId()));
                    return new Option<>(String.valueOf(u.getId()), label);
                })
                .collect(Collectors.toList());
        return Result.success(list);
    }
}
