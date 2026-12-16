/**
 * User 用户类型定义
 */

import type { BaseQueryParams } from "./common";

/** 登录用户信息 */
export interface UserInfo {
  /** 用户ID */
  userId?: string;
  /** 用户名 */
  username?: string;
  /** 用户昵称 */
  nickname?: string;
  /** 头像URL */
  avatar?: string;
  /** 租户切换权限（true 可切换租户） */
  canSwitchTenant?: boolean;
  /** 是否平台管理员（超管），用于控制是否展示机构选择等 */
  isRoot?: boolean;
  /** 角色集合 */
  roles: string[];
  /** 权限集合 */
  perms: string[];
}

/** 用户分页查询参数 */
export interface UserQueryParams extends BaseQueryParams {
  /** 搜索关键字 */
  keywords?: string;
  /** 用户状态 */
  status?: number;
  /** 部门ID */
  deptId?: string;
  /** 创建开始日期 */
  startDate?: string;
  /** 创建结束日期 */
  endDate?: string;
}

/** 用户分页对象 */
export interface UserItem {
  /** 用户ID */
  id: string;
  /** 用户头像地址 */
  avatar?: string;
  /** 创建时间 */
  createAt?: Date;
  /** 部门名称 */
  deptName?: string;
  /** 用户邮箱 */
  email?: string;
  /** 性别 */
  gender?: number;
  /** 手机号 */
  mobile?: string;
  /** 用户昵称 */
  nickname?: string;
  /** 角色名称，多个使用英文逗号(,)分割 */
  roleNames?: string;
  /** 用户状态(0:启用;1:禁用) */
  status?: number;
  /** 用户名 */
  username?: string;
  /** 累计提成 */
  totalCommission?: number;
  /** 已提现提成 */
  withdrawnCommission?: number;
  /** 待提现提成 */
  pendingCommission?: number;
  /** 企业微信链接 */
  weworkUrl?: string;
}

/** 用户表单对象 */
export interface UserForm {
  /** 用户ID */
  id?: string;
  /** 用户头像 */
  avatar?: string;
  /** 部门ID */
  deptId?: string;
  /** 用户邮箱 */
  email?: string;
  /** 性别 */
  gender?: number;
  /** 手机号 */
  mobile?: string;
  /** 用户昵称 */
  nickname?: string;
  /** 角色ID集合 */
  roleIds?: number[];
  /** 用户状态(0:正常;1:禁用) */
  status?: number;
  /** 用户名 */
  username?: string;
  /** 企业微信链接 */
  weworkUrl?: string;
}

/** 个人中心用户信息 */
export interface UserProfileDetail {
  /** 用户ID */
  id?: string;
  /** 用户名 */
  username?: string;
  /** 用户昵称 */
  nickname?: string;
  /** 头像URL */
  avatar?: string;
  /** 性别 */
  gender?: number;
  /** 手机号 */
  mobile?: string;
  /** 邮箱 */
  email?: string;
  /** 部门名称 */
  deptName?: string;
  /** 角色名称 */
  roleNames?: string;
  /** 累计佣金 */
  totalCommission?: number;
  /** 已提现 */
  withdrawnCommission?: number;
  /** 待提现 */
  pendingCommission?: number;
  /** 创建时间 */
  createAt?: Date;
}

/** 个人中心用户信息表单 */
export interface UserProfileForm {
  /** 用户昵称 */
  nickname?: string;
  /** 头像URL */
  avatar?: string;
  /** 性别 */
  gender?: number;
}

/** 修改密码表单 */
export interface PasswordChangeForm {
  /** 原密码 */
  oldPassword?: string;
  /** 新密码 */
  newPassword?: string;
  /** 确认新密码 */
  confirmPassword?: string;
}

/** 密码校验表单 */
export interface PasswordVerifyForm {
  /** 当前密码 */
  password?: string;
}

/** 修改手机表单 */
export interface MobileUpdateForm {
  /** 手机号 */
  mobile?: string;
  /** 验证码 */
  code?: string;
  /** 当前密码 */
  password?: string;
}

/** 修改邮箱表单 */
export interface EmailUpdateForm {
  /** 邮箱 */
  email?: string;
  /** 验证码 */
  code?: string;
  /** 当前密码 */
  password?: string;
}
