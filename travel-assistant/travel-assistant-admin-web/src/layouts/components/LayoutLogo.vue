<template>
  <div class="logo" :class="{ 'logo--inline': inline }">
    <transition enter-active-class="animate__animated animate__fadeInLeft">
      <router-link
        :key="+collapse"
        class="brand-link"
        :class="{ 'is-collapsed': collapse }"
        :aria-label="appConfig.title"
        to="/"
      >
        <WorkspaceBrandMark />
        <span v-if="!collapse" class="title" :title="appConfig.title">
          {{ appConfig.title }}
        </span>
      </router-link>
    </transition>
  </div>
</template>

<script lang="ts" setup>
import { appConfig } from "@/settings";
import WorkspaceBrandMark from "@/components/WorkspaceBrandMark/index.vue";

defineProps({
  collapse: {
    type: Boolean,
    required: true,
  },
  inline: Boolean,
});
</script>

<style lang="scss" scoped>
.logo {
  width: 100%;
  height: $navbar-height;
  background-color: $sidebar-logo-background;

  .brand-link {
    display: flex;
    gap: 9px;
    align-items: center;
    width: 100%;
    height: 100%;
    padding-inline: 17px 10px;

    &.is-collapsed {
      justify-content: center;
      padding-inline: 0;
    }

    &:hover .title {
      color: var(--workspace-rail-active-ink, var(--sidebar-logo-text-color));
    }
  }

  .title {
    min-width: 0;
    overflow: hidden;
    font-size: 15px;
    font-weight: 680;
    color: $sidebar-logo-text-color;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &--inline {
    flex: 0 1 auto;
    width: auto;
    min-width: 0;
    height: auto;
    background: transparent;

    .brand-link {
      width: auto;
      height: 36px;
      padding: 0;
    }
  }
}

@media (max-width: 680px) {
  .logo--inline {
    .brand-link {
      gap: 7px;
    }

    .title {
      font-size: 0.84375rem;
    }
  }
}

@media (prefers-reduced-motion: reduce) {
  .brand-link.animate__animated {
    animation: none;
  }
}
</style>

<style lang="scss">
// 顶部布局和混合布局的特殊处理
.layout-top,
.layout-mix {
  .logo {
    background-color: transparent !important;

    .title {
      color: var(--menu-text);
    }
  }
}

// 宽屏时：openSidebar 状态下显示完整Logo+文字
.openSidebar {
  &.layout-top .layout__header-left .logo,
  &.layout-mix .layout__header-logo .logo {
    width: $sidebar-width; // 210px，显示logo+文字
  }
}

// 窄屏时：hideSidebar 状态下只显示Logo图标
.hideSidebar {
  &.layout-top .layout__header-left .logo,
  &.layout-mix .layout__header-logo .logo {
    width: $sidebar-width-collapsed; // 54px，只显示logo
  }

  // 隐藏文字，只显示图标
  .logo .title {
    display: none;
  }
}
</style>
