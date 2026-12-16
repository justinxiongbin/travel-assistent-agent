import type { Directive, DirectiveBinding } from "vue";

import { useUserStore } from "@/store";
import { ROLE_ROOT } from "@/constants";

function checkPerm(el: HTMLElement, binding: DirectiveBinding) {
  const requiredPerms = binding.value;

  if (!requiredPerms || (typeof requiredPerms !== "string" && !Array.isArray(requiredPerms))) {
    throw new Error(
      "需要提供权限标识！例如：v-has-perm=\"'sys:user:create'\" 或 v-has-perm=\"['sys:user:create', 'sys:user:update']\""
    );
  }

  const { roles, perms } = useUserStore().userInfo;

  // 超级管理员拥有所有权限
  if (roles?.includes(ROLE_ROOT) || requiredPerms.includes("*:*:*")) {
    el.style.display = "";
    return;
  }

  // 权限未加载时不隐藏（保留元素等待加载）
  if (!perms || perms.length === 0) {
    return;
  }

  const hasAuth = Array.isArray(requiredPerms)
    ? requiredPerms.some((perm) => perms?.includes(perm))
    : perms?.includes(requiredPerms);

  el.style.display = hasAuth ? "" : "none";
}

/**
 * 按钮权限
 */
export const hasPerm: Directive = {
  mounted(el: HTMLElement, binding: DirectiveBinding) {
    checkPerm(el, binding);
  },
  updated(el: HTMLElement, binding: DirectiveBinding) {
    checkPerm(el, binding);
  },
};

function checkRole(el: HTMLElement, binding: DirectiveBinding) {
  const requiredRoles = binding.value;

  if (!requiredRoles || (typeof requiredRoles !== "string" && !Array.isArray(requiredRoles))) {
    throw new Error(
      "需要提供角色标识！例如：v-has-role=\"'ADMIN'\" 或 v-has-role=\"['ADMIN', 'TEST']\""
    );
  }

  const { roles } = useUserStore().userInfo;

  if (!roles || roles.length === 0) {
    return;
  }

  const hasAuth = Array.isArray(requiredRoles)
    ? requiredRoles.some((role) => roles?.includes(role))
    : roles?.includes(requiredRoles);

  el.style.display = hasAuth ? "" : "none";
}

/**
 * 角色权限指令
 */
export const hasRole: Directive = {
  mounted(el: HTMLElement, binding: DirectiveBinding) {
    checkRole(el, binding);
  },
  updated(el: HTMLElement, binding: DirectiveBinding) {
    checkRole(el, binding);
  },
};
