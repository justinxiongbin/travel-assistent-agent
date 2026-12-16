package com.yq.travel.entity.dto.system;

import java.util.List;

import com.yq.travel.framework.validation.FormGroup;
import com.yq.travel.framework.validation.StateGroup;
import org.hibernate.validator.constraints.Range;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.yq.travel.framework.arch.contract.BaseDTO;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "用户查询对象")
public class UserDTO extends BaseDTO {

    private static final long serialVersionUID = 1L;

    @Schema(description = "关键字(用户名/昵称/手机号)")
    private String keywords;

    @Schema(description = "角色ID集合")
    private List<Long> roleIds;

//    @Schema(description = "创建时间范围")
//    private List<String> createAt;

    @JsonIgnore
    @Schema(hidden = true)
    private Boolean isRoot;

    @Schema(description = "用户名")
    @NotBlank(message = "用户名不能为空", groups = FormGroup.class)
    private String username;

    @Schema(description = "昵称")
    @NotBlank(message = "昵称不能为空", groups = FormGroup.class)
    private String nickname;

    @Schema(description = "性别")
    @NotNull(message = "性别不能为空", groups = FormGroup.class)
    @Range(min = 0, max = 2, message = "性别取值不正确", groups = FormGroup.class)
    private Integer gender;

    private String password;

    @Schema(description = "部门ID")
    private Long deptId;

    @Schema(description = "用户头像")
    private String avatar;

    @Schema(description = "手机号码")
    @Pattern(regexp = "^$|^1(3\\d|4[5-9]|5[0-35-9]|6[2567]|7[0-8]|8\\d|9[0-35-9])\\d{8}$", message = "手机号码格式不正确", groups = FormGroup.class)
    private String mobile;

    @Schema(description = "用户状态(0:正常;1:禁用)")
    @Range(min = 0, max = 1, message = "用户状态不正确", groups = {FormGroup.class, StateGroup.class})
    private Integer status;

    @Schema(description = "邮箱")
    private String email;

    private String openid;

    private String weworkUrl;

    @Schema(description = "角色编码")
    private String roleCode;

}