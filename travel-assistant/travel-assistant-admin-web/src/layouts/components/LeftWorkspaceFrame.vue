<template>
  <div
    class="layout workspace-shell"
    :class="{ 'workspace-shell--mobile': mobile, 'workspace-shell--condensed': !expanded }"
  >
    <LayoutNavbar
      ref="navbar"
      :expanded="expanded"
      :label="toggleLabel"
      :show-breadcrumb="!mobile"
      @toggle="toggleMenu"
    >
      <template #brand><slot name="brand" /></template>
      <slot name="toolbar" />
    </LayoutNavbar>

    <div class="workspace-body" :class="{ 'workspace-body--collapsed': !expanded }">
      <button
        v-if="mobile && expanded"
        class="layout__overlay"
        type="button"
        :aria-label="dismissLabel"
        tabindex="-1"
        @click="dismissMenu"
      />
      <aside
        id="workspace-rail-menu"
        ref="rail"
        class="layout__sidebar"
        :inert="mobile && !expanded"
        @keydown.esc="handleRailEscape"
      >
        <slot name="rail" />
      </aside>
      <div class="layout__main" :inert="mobile && expanded">
        <div class="workspace-tab-band"><slot name="tabs" /></div>
        <slot />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, ref } from "vue";
import LayoutNavbar from "./LayoutNavbar.vue";

const props = defineProps<{
  expanded: boolean;
  mobile: boolean;
  toggleLabel: string;
  dismissLabel: string;
}>();
const emit = defineEmits<{ toggle: []; dismiss: [] }>();
const navbar = ref<InstanceType<typeof LayoutNavbar> | null>(null);
const rail = ref<HTMLElement | null>(null);

function toggleMenu() {
  const focusRail = props.mobile && !props.expanded;
  emit("toggle");
  if (focusRail) {
    nextTick(() =>
      rail.value?.querySelector<HTMLElement>('[role="menuitem"]')?.focus({ preventScroll: true })
    );
  }
}

function dismissMenu() {
  emit("dismiss");
  navbar.value?.focusToggle();
}

function handleRailEscape(event: KeyboardEvent) {
  if (!props.mobile || !props.expanded) return;
  event.stopPropagation();
  dismissMenu();
}
</script>

<style lang="scss" scoped>
.workspace-shell {
  --workspace-topbar-height: 48px;
  --workspace-tabs-height: 34px;
  --workspace-rail-width: clamp(158px, 12.8vw, 217px);
  --workspace-mini-rail-width: 61px;
  --workspace-mobile-rail-width: min(259px, 82vw);
  --workspace-content-top: 12px;
  --workspace-content-inline: 17px;
  --workspace-content-bottom: 16px;
  --workspace-brand-blue: #0752eb;
  --workspace-brand-base: #0845d0;
  --workspace-topbar-glass: #f8faff;
  --workspace-tab-band-bg: #eff3f8;
  --workspace-tab-band-line: #dfe8f5;
  --workspace-tab-active-fill: #fff;
  --workspace-tab-active-line: #cfdcf0;
  --workspace-tab-active-shadow: 0 1px 2px rgb(36 72 140 / 9%);
  --workspace-backdrop: radial-gradient(ellipse at 92% 0, #e4edfb, transparent 52%), #f2f5fa;

  display: grid;
  grid-template-rows: var(--workspace-topbar-height) minmax(0, 1fr);
  width: 100%;
  height: 100%;
  overflow: hidden;
  font-family: "Noto Sans SC", "Microsoft YaHei UI", var(--workspace-font);
  background: var(--workspace-backdrop);

  :deep(.workspace-topbar) {
    padding-inline-start: 0;
    background: var(--workspace-topbar-glass);
  }

  :deep(.workspace-topbar .logo--inline) {
    flex: 0 0 var(--workspace-rail-width);
    align-self: stretch;
    width: var(--workspace-rail-width);
    padding-inline: 15px 8px;

    .brand-link {
      width: 100%;
      height: 100%;
    }

    .title {
      color: var(--workspace-ink);
    }

    .workspace-brand-mark {
      flex-basis: 26px;
      width: 26px;
      height: 26px;
    }
  }

  :deep(.command-palette-trigger) {
    width: clamp(140px, 17.5vw, 294px);
    min-height: 32px;
    background: var(--workspace-surface);
    border: 1px solid var(--workspace-soft-line);
    border-radius: 999px;
  }
}

:global(html.dark .workspace-shell) {
  --workspace-brand-blue: #234889;
  --workspace-brand-base: #193464;
  --workspace-topbar-glass: var(--workspace-frame);
  --workspace-tab-band-bg: var(--workspace-frame);
  --workspace-tab-band-line: var(--workspace-line);
  --workspace-tab-active-fill: var(--workspace-subtle);
  --workspace-tab-active-line: var(--workspace-selection-line);
  --workspace-tab-active-shadow: none;
  --workspace-backdrop: var(--workspace-canvas);
  --workspace-rail-active-bg: var(--workspace-tint);
}

.workspace-body {
  position: relative;
  display: grid;
  grid-template-columns: var(--workspace-rail-width) minmax(0, 1fr);
  min-width: 0;
  min-height: 0;
  transition: grid-template-columns 210ms cubic-bezier(0.22, 0.72, 0.26, 1);

  &--collapsed {
    grid-template-columns: var(--workspace-mini-rail-width) minmax(0, 1fr);
  }
}

.layout__sidebar {
  position: relative;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding: 10px 9px 25px;
  overflow: hidden;
  background-color: var(--workspace-rail-bg);
  border-right: 1px solid var(--workspace-rail-divider);
  isolation: isolate;

  :deep(.workspace-rail__menu) {
    flex: 1 1 auto;
    min-height: 0;
  }

  :deep(.el-menu) {
    --el-menu-bg-color: transparent;
    --el-menu-text-color: var(--workspace-rail-ink);
    --el-menu-active-color: var(--workspace-rail-active-ink);
    --el-menu-hover-bg-color: var(--workspace-rail-hover);
    --el-menu-item-height: 48px;
    --el-menu-sub-item-height: 38px;
    --el-menu-base-level-padding: 10px;
    --el-menu-level-padding: 11px;
    --el-menu-icon-width: 16px;

    background-color: transparent;
    border: none;
  }

  :deep(.el-menu > div + div) {
    margin-block-start: 7px;
  }

  :deep(.el-sub-menu > .el-menu > div) {
    margin-block-start: 2px;
  }

  :deep(.el-menu-item),
  :deep(.el-sub-menu__title) {
    overflow: hidden;
    font-size: 0.875rem;
    font-weight: 540;
    border-radius: 8px;
    transition:
      background-color 140ms ease,
      color 140ms ease;
  }

  :deep(.el-menu-item > span.ml-1),
  :deep(.el-sub-menu__title > span.ml-1) {
    min-width: 0;
    margin-inline-start: 10px;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  :deep(.el-sub-menu__title > .el-sub-menu__icon-arrow) {
    right: 10px;
    font-size: 11px;
    color: var(--workspace-rail-arrow);
    transform: rotate(-90deg);
  }

  :deep(.el-sub-menu.is-opened > .el-sub-menu__title > .el-sub-menu__icon-arrow) {
    transform: rotate(0deg);
  }

  :deep(.el-menu-item [class^="i-svg:"]),
  :deep(.el-sub-menu__title [class^="i-svg:"]) {
    width: 16px;
    min-width: 16px;
    height: 16px;
    font-size: 16px;
  }

  :deep(.el-menu-item .el-icon),
  :deep(.el-sub-menu__title .el-icon:not(.el-sub-menu__icon-arrow)) {
    font-size: 16px;
  }

  :deep(.el-menu .el-sub-menu.is-opened > .el-sub-menu__title),
  :deep(.el-menu .el-sub-menu.has-active-child > .el-sub-menu__title) {
    font-weight: 650;
    color: var(--workspace-ink) !important;
    background-color: transparent !important;
  }

  :deep(.el-menu .el-menu-item:not(.is-active):hover),
  :deep(.el-menu .el-sub-menu > .el-sub-menu__title:hover) {
    color: var(--workspace-rail-hover-ink) !important;
    background-color: var(--workspace-rail-hover) !important;
  }

  :deep(.el-menu .el-menu-item.is-active) {
    font-weight: 680;
    color: var(--workspace-rail-active-ink) !important;
    background-color: var(--workspace-rail-row-bg, var(--workspace-rail-active-bg)) !important;
  }

  :deep(.el-menu .el-sub-menu > .el-sub-menu__title[data-rail-current]) {
    font-weight: 680;
    color: var(--workspace-rail-active-ink) !important;
    background-color: transparent !important;
  }

  :deep(.el-menu--collapse) {
    width: 100%;
  }

  :deep(.el-menu--collapse .el-menu-item),
  :deep(.el-menu--collapse .el-menu-item .el-tooltip__trigger),
  :deep(.el-menu--collapse .el-sub-menu__title) {
    justify-content: center;
    padding-inline: 0 !important;
  }
}

.layout__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  background: var(--workspace-backdrop);

  :deep(.app-main) {
    flex: 1 1 auto;
    height: auto !important;
    min-height: 0;
    background: transparent;
  }
}

.workspace-tab-band {
  --workspace-tab-gap: 4px;

  flex: none;
  min-width: 0;

  :deep(.tags-container) {
    height: var(--workspace-tabs-height);
    padding-inline: var(--workspace-content-inline);
    background: var(--workspace-tab-band-bg);
    border-color: var(--workspace-tab-band-line);
  }

  :deep(.workspace-tab) {
    --tab-hover: var(--workspace-tint);
    --tab-selected-bg: var(--workspace-tab-active-fill);
    --tab-selected-ink: var(--workspace-rail-active-ink);
  }

  :deep(.workspace-tab__open) {
    min-height: 28px;
  }

  :deep(.workspace-tab.is-current:not(.is-context-target)) {
    border-color: var(--workspace-tab-active-line);
    box-shadow: var(--workspace-tab-active-shadow);
  }
}

.workspace-shell:not(.workspace-shell--mobile) {
  --workspace-content-top: 8px;

  :deep(.workspace-rail__menu .el-menu--vertical > div + div) {
    margin-block-start: 3px;
  }
}

.workspace-shell:not(.workspace-shell--mobile) .workspace-tab-band {
  --workspace-tab-gap: 2px;
  --workspace-tab-active-shadow: none;

  position: relative;
  z-index: 1;

  :deep(.tags-container) {
    // 底线画在背景上，让滑动底板贴住并盖过选中处的底线。
    background:
      linear-gradient(var(--workspace-tab-band-line), var(--workspace-tab-band-line)) bottom / 100%
        1px no-repeat,
      var(--workspace-tab-band-bg);
    border-bottom: 0;
  }

  :deep(.tags-list) {
    align-items: flex-end;
  }

  :deep(.scroll-container) {
    overflow: visible;
  }

  :deep(.scroll-container > .el-scrollbar__bar.is-horizontal) {
    top: 100%;
    bottom: auto;
    height: var(--workspace-content-top);
  }

  :deep(.el-scrollbar__bar.is-horizontal > .el-scrollbar__thumb) {
    // 拖动区占用正文上方的 8px 留白，只绘制中间 3px，避免盖住页签字标。
    box-sizing: border-box;
    padding-block: 2.5px;
    background-clip: content-box;
  }

  :deep(:is(.workspace-tab, .workspace-tab-indicator)) {
    border-bottom-color: transparent;
    border-radius: 7px 7px 0 0;
  }

  :deep(.workspace-tab) {
    position: relative;
  }

  :deep(.workspace-tab-indicator) {
    border-bottom-width: 0;
  }

  :deep(.workspace-tab__open) {
    font-size: 12px;
  }

  :deep(.workspace-tab__icon) {
    flex-basis: 12px;
    width: 12px;
    height: 12px;
  }

  :deep(.workspace-tab:not(.is-current) + .workspace-tab:not(.is-current)::before) {
    position: absolute;
    inset-block: 7px;
    inset-inline-start: -2px;
    width: 1px;
    pointer-events: none;
    content: "";
    background-color: var(--workspace-tab-band-line);
  }
}

.workspace-shell--mobile {
  --workspace-topbar-height: 54px;
  --workspace-tab-band-bg: #edf3fb;

  :deep(.workspace-topbar) {
    display: grid;
    grid-template-columns: auto minmax(0, 1fr) auto;
    padding-inline-start: 9px;
  }

  :deep(.workspace-topbar .logo--inline) {
    grid-area: 1 / 2;
    align-self: center;
    width: auto;
    padding-inline: 0;
    background: transparent;

    .brand-link {
      height: 36px;
    }
  }

  :deep(.workspace-nav-toggle) {
    grid-area: 1 / 1;
  }

  :deep(.workspace-topbar__actions) {
    grid-area: 1 / 3;
  }

  .workspace-body {
    grid-template-columns: minmax(0, 1fr);
    transition: none;
  }

  .layout__sidebar {
    position: absolute;
    inset: 0 auto 0 0;
    z-index: 7;
    visibility: visible;
    width: var(--workspace-mobile-rail-width);
    box-shadow: 8px 0 28px rgb(22 39 67 / 13%);
    transform: translateX(0);
    transition:
      transform 210ms cubic-bezier(0.22, 0.72, 0.26, 1),
      visibility 0s;

    &::before {
      position: absolute;
      inset: 0 0 auto;
      z-index: -1;
      height: 36px;
      pointer-events: none;
      content: "";
      background: linear-gradient(126deg, var(--workspace-brand-blue), var(--workspace-brand-base));
      opacity: 0;
    }

    &:has(
        .workspace-rail__menu .el-menu--vertical > div:first-child > a > .el-menu-item.is-active
      )::before {
      opacity: 1;
    }
  }

  .workspace-body--collapsed .layout__sidebar {
    visibility: hidden;
    pointer-events: none;
    transform: translateX(-102%);
    transition-delay: 0s, 210ms;
  }

  .layout__overlay {
    position: absolute;
    inset: 0;
    z-index: 6;
    padding: 0;
    cursor: pointer;
    background: rgb(24 39 68 / 24%);
    border: 0;
  }
}

.workspace-shell--condensed:not(.workspace-shell--mobile) {
  :deep(.workspace-topbar .logo--inline) {
    flex-basis: var(--workspace-mini-rail-width);
    width: var(--workspace-mini-rail-width);
    padding-inline: 0;

    .brand-link {
      justify-content: center;
    }

    .title {
      display: none;
    }
  }
}

.workspace-shell :deep(.workspace-topbar .logo--inline .brand-link:focus-visible) {
  outline-color: var(--workspace-rail-active-ink);
  outline-offset: -2px;
}

@media (max-width: 1199px) {
  .workspace-shell:not(.workspace-shell--mobile) {
    :deep(.command-palette-trigger) {
      width: 106px;
    }

    :deep(.command-palette-trigger__kbd) {
      display: none;
    }
  }
}

@media (max-width: 680px) {
  .workspace-shell {
    --workspace-topbar-height: 51px;
    --workspace-content-top: 10px;
    --workspace-content-inline: 10px;
    --workspace-content-bottom: 12px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .workspace-body,
  .workspace-shell--mobile .layout__sidebar,
  .workspace-shell--mobile .workspace-body--collapsed .layout__sidebar {
    transition: none;
  }
}
</style>
