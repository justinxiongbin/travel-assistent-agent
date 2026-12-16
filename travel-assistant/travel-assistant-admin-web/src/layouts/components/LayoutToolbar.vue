<template>
  <div :class="['navbar-actions', navbarActionsClass]">
    <!-- 桌面端工具项 -->
    <template v-if="isDesktop">
      <!-- 搜索 -->
      <div class="navbar-actions__item">
        <CommandPalette />
      </div>

      <!-- 全屏 -->
      <div class="navbar-actions__item">
        <Fullscreen />
      </div>

      <!-- 项目不显示设置抽屉时，保留原来的偏好入口 -->
      <template v-if="!defaults.showSettings">
        <div class="navbar-actions__item"><SizeSelect /></div>
        <div class="navbar-actions__item"><LangSelect /></div>
      </template>

      <!-- 通知 -->
      <div class="navbar-actions__item">
        <NoticeDropdown />
      </div>

      <!-- 租户选择（如果启用多租户）-->
      <div v-if="showTenantSwitcher" class="navbar-actions__item">
        <TenantSwitcher @change="handleTenantChange" />
      </div>
    </template>

    <div v-if="showAssistant" class="navbar-actions__item navbar-actions__item--assistant">
      <AiAssistant />
    </div>

    <!-- 用户菜单 -->
    <div class="navbar-actions__item navbar-actions__item--account">
      <el-dropdown trigger="click" popper-class="workspace-account-menu">
        <button class="user-profile" type="button" :aria-label="t('navbar.accountMenu')">
          <WorkspaceIdentity
            :nickname="userStore.userInfo.nickname"
            :username="userStore.userInfo.username"
            compact
          />
          <el-icon class="user-profile__arrow" aria-hidden="true"><ArrowDown /></el-icon>
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item @click="handleProfileClick">
              {{ t("navbar.profile") }}
            </el-dropdown-item>
            <el-dropdown-item divided @click="logout">
              {{ t("navbar.logout") }}
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <!-- 系统设置 -->
    <div
      v-if="defaults.showSettings"
      class="navbar-actions__item"
      role="button"
      tabindex="0"
      :aria-label="t('settings.project')"
      :aria-expanded="settingStore.settingsVisible"
      @click="handleSettingsClick"
      @keydown.enter.prevent="handleSettingsClick"
      @keydown.space.prevent="handleSettingsClick"
    >
      <div class="i-svg:setting" aria-hidden="true" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { useI18n } from "vue-i18n";
import { useRoute, useRouter } from "vue-router";
import { defaults } from "@/settings";
import { DeviceEnum, SidebarColor, ThemeMode, LayoutMode } from "@/enums/settings";
import { useAppStore, useSettingsStore, useUserStore } from "@/store";

// 导入子组件
import AiAssistant from "@/components/AiAssistant/index.vue";
import CommandPalette from "@/components/CommandPalette/index.vue";
import Fullscreen from "@/components/Fullscreen/index.vue";
import SizeSelect from "@/components/SizeSelect/index.vue";
import LangSelect from "@/components/LangSelect/index.vue";
import NoticeDropdown from "@/components/NoticeDropdown/index.vue";
import TenantSwitcher from "@/components/TenantSwitcher/index.vue";
import WorkspaceIdentity from "@/components/WorkspaceIdentity/index.vue";
import { useTenantStoreHook } from "@/store/modules/tenant";

const { t } = useI18n();
const appStore = useAppStore();
const settingStore = useSettingsStore();
const userStore = useUserStore();
const tenantStore = useTenantStoreHook();

const route = useRoute();
const router = useRouter();

// 是否为桌面设备
const isDesktop = computed(() => appStore.device === DeviceEnum.DESKTOP);
const showAssistant = computed(
  () => settingStore.enableAiAssistant && Object.keys(userStore.userInfo ?? {}).length > 0
);

const canSwitchTenant = computed(() => userStore.userInfo?.canSwitchTenant === true);

// 是否显示租户选择
const showTenantSwitcher = computed(() => {
  if (!canSwitchTenant.value) {
    return false;
  }
  return tenantStore.tenantList.length > 1;
});

function handleTenantChange(tenantId: number) {
  tenantStore
    .switchTenant(tenantId)
    .then(() => {
      ElMessage.success("切换租户成功");
      window.location.href = "/";
    })
    .catch((error: any) => {
      ElMessage.error(error.message || "切换租户失败");
    });
}

/**
 * 打开个人中心页面
 */
function handleProfileClick() {
  router.push({ name: "Profile" });
}

// 根据主题和侧边栏配色方案选择样式类
const navbarActionsClass = computed(() => {
  const { theme, sidebarColorScheme, layout } = settingStore;

  // 暗黑主题下，所有布局都使用白色文字
  if (theme === ThemeMode.DARK) {
    return "navbar-actions--white-text";
  }

  // 明亮主题下
  if (theme === ThemeMode.LIGHT) {
    // 顶部布局和混合布局的顶部区域：
    // - 如果侧边栏是经典蓝色，使用白色文字
    // - 如果侧边栏是极简白色，使用深色文字
    if (layout === LayoutMode.TOP || layout === LayoutMode.MIX) {
      if (sidebarColorScheme === SidebarColor.CLASSIC_BLUE) {
        return "navbar-actions--white-text";
      } else {
        return "navbar-actions--dark-text";
      }
    }
  }

  return "navbar-actions--dark-text";
});

/**
 * 退出登录
 */
function logout() {
  ElMessageBox.confirm("确定注销并退出系统吗？", "提示", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
    lockScroll: false,
  }).then(() => {
    userStore.logout().then(() => {
      router.push(`/login?redirect=${route.fullPath}`);
    });
  });
}

/**
 * 打开系统设置页面
 */
function handleSettingsClick() {
  settingStore.settingsVisible = true;
}
</script>

<style lang="scss" scoped>
.navbar-actions {
  display: flex;
  gap: 2px;
  align-items: center;
  min-height: 44px;

  &__item {
    position: relative;
    display: flex;
    align-items: center;
    justify-content: center;
    min-width: 44px; /* 增加最小点击区域到44px，符合人机交互标准 */
    height: 44px;
    padding: 0 8px;
    text-align: center;
    cursor: pointer;
    border-radius: 7px;
    transition: background-color 0.18s;

    // 确保子元素居中
    > * {
      display: flex;
      align-items: center;
      justify-content: center;
    }

    // 确保 Element Plus 组件可以正常工作
    :deep(.el-dropdown),
    :deep(.el-tooltip) {
      display: flex;
      align-items: center;
      justify-content: center;
      width: 100%;
      height: 44px;
    }

    :deep(.i-svg\:language) {
      flex-shrink: 0;
      width: 18px;
      height: 18px;
      font-size: 18px;
      line-height: 18px;
      background-size: 18px 18px;
    }

    // 图标样式
    :deep([class^="i-svg:"]) {
      font-size: 18px;
      line-height: 1;
      color: var(--el-text-color-regular);
      transition: color 0.3s;
    }

    &:hover {
      background: var(--el-fill-color-light);

      :deep([class^="i-svg:"]) {
        color: var(--el-color-primary);
      }
    }
  }

  .user-profile {
    display: inline-flex;
    gap: 8px;
    align-items: center;
    justify-content: center;
    min-height: 36px;
    padding: 3px 5px;
    font-family: inherit;
    color: inherit;
    cursor: pointer;
    background: transparent;
    border: 0;
    border-radius: 8px;
    transition: background-color 0.14s ease;

    &__arrow {
      font-size: 11px;
      color: var(--workspace-profile-arrow, var(--workspace-muted));
    }
  }
}

// 白色文字样式（用于深色背景：暗黑主题、顶部布局、混合布局等）
.navbar-actions--white-text {
  .navbar-actions__item {
    :deep([class^="i-svg:"]) {
      color: color-mix(in srgb, var(--el-color-white) 85%, transparent);
    }

    &:hover {
      background: color-mix(in srgb, var(--el-color-white) 10%, transparent);

      :deep([class^="i-svg:"]) {
        color: var(--el-color-white);
      }
    }
  }

  .user-profile {
    --workspace-identity-ink: #e9f1ff;
    --workspace-profile-hover: rgb(255 255 255 / 10%);
    --workspace-profile-arrow: #b9c9e2;
  }

  // 租户选择器在白色文字模式下的样式
  ::v-deep(.tenant-switcher__trigger) {
    color: color-mix(in srgb, var(--el-color-white) 85%, transparent);
  }
  ::v-deep(.tenant-switcher__trigger .tenant-switcher__icon) {
    color: color-mix(in srgb, var(--el-color-white) 85%, transparent);
  }
  ::v-deep(.tenant-switcher__trigger:hover) {
    color: var(--el-color-white);
    background: color-mix(in srgb, var(--el-color-white) 10%, transparent);
  }
  ::v-deep(.tenant-switcher__trigger:hover .tenant-switcher__icon) {
    color: var(--el-color-white);
  }
}

// 深色文字样式（用于浅色背景：明亮主题下的左侧布局等）
.navbar-actions--dark-text {
  .navbar-actions__item {
    :deep([class^="i-svg:"]) {
      color: var(--el-text-color-regular) !important;
    }

    &:hover {
      background: rgba(0, 0, 0, 0.04);

      :deep([class^="i-svg:"]) {
        color: var(--el-color-primary) !important;
      }
    }
  }

  // 租户选择器在深色文字模式下的样式
  ::v-deep(.tenant-switcher__trigger) {
    color: var(--el-text-color-regular) !important;
  }
  ::v-deep(.tenant-switcher__trigger .tenant-switcher__icon) {
    color: var(--el-text-color-regular) !important;
  }
  ::v-deep(.tenant-switcher__trigger:hover) {
    color: var(--el-color-primary) !important;
    background: var(--el-fill-color-light);
  }
  ::v-deep(.tenant-switcher__trigger:hover .tenant-switcher__icon) {
    color: var(--el-color-primary) !important;
  }
}

.navbar-actions .user-profile:hover,
.navbar-actions .user-profile[aria-expanded="true"] {
  background: var(--workspace-profile-hover, var(--workspace-subtle));
}

.navbar-actions .user-profile:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}

.navbar-actions .navbar-actions__item--assistant {
  padding: 0;
}

@media (max-width: 420px) {
  .user-profile :deep(.workspace-identity__text) {
    max-width: 72px;
  }
}

.navbar-actions .navbar-actions__item--account {
  padding-inline: 3px;

  &:hover {
    background: transparent;
  }
}

// 确保下拉菜单中的图标不受影响
::v-deep(.el-dropdown-menu) {
  [class^="i-svg:"] {
    color: var(--el-text-color-regular) !important;

    &:hover {
      color: var(--el-color-primary) !important;
    }
  }
}
</style>
