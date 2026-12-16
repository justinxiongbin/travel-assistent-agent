<template>
  <nav class="tags-container" :aria-label="t('navbar.workspaceTabs')">
    <div ref="stripRef" class="tags-strip">
      <el-scrollbar
        ref="scrollbarRef"
        class="scroll-container"
        :view-style="{ height: '100%' }"
        @wheel="handleScroll"
      >
        <div ref="listRef" class="tags-list" :class="{ 'tags-list--sliding': slideSelection }">
          <div v-if="slideSelection" class="tags-indicator-layer" aria-hidden="true">
            <span ref="indicatorRef" class="workspace-tab-indicator" />
          </div>
          <WorkspaceTabItem
            v-for="tag in visitedViews"
            :key="tag.fullPath"
            :label="translateRouteTitle(tag.title)"
            :icon="tag.icon ?? router.resolve(tag.fullPath).meta.icon"
            :home="tag.name === 'Dashboard'"
            :affix="tag.affix"
            :active="tagsViewStore.isActive(tag)"
            :context-target="contextMenu.visible && selectedTag?.fullPath === tag.fullPath"
            :close-label="t('navbar.closeWorkspaceTab', { title: translateRouteTitle(tag.title) })"
            :actions-label="
              t('navbar.workspaceTabActions', { title: translateRouteTitle(tag.title) })
            "
            @menu="openContextMenu(tag, $event)"
            @close="closeSelectedTag(tag)"
            @activate="activateTag(tag)"
          />
        </div>
      </el-scrollbar>
      <WorkspaceTabsOverflow
        v-if="isMobile && hasOverflow"
        :tabs="visitedViews"
        :active-path="route.path"
        @select="selectOverflowTab"
      />
    </div>

    <!-- 标签右键菜单 -->
    <Teleport to="body">
      <ul
        v-show="contextMenu.visible"
        ref="contextMenuRef"
        class="contextmenu"
        :style="{ left: contextMenu.x + 'px', top: contextMenu.y + 'px' }"
        @keydown.esc.prevent.stop="dismissContextMenu"
      >
        <li>
          <button type="button" @click="refreshSelectedTag(selectedTag)">
            <span class="i-svg:refresh" aria-hidden="true" />
            刷新
          </button>
        </li>
        <li v-if="!selectedTag?.affix">
          <button type="button" @click="closeSelectedTag(selectedTag)">
            <span class="i-svg:close" aria-hidden="true" />
            关闭
          </button>
        </li>
        <li>
          <button type="button" @click="closeOtherTags">
            <span class="i-svg:close_other" aria-hidden="true" />
            关闭其它
          </button>
        </li>
        <li v-if="!isFirstView">
          <button type="button" @click="closeLeftTags">
            <span class="i-svg:close_left" aria-hidden="true" />
            关闭左侧
          </button>
        </li>
        <li v-if="!isLastView">
          <button type="button" @click="closeRightTags">
            <span class="i-svg:close_right" aria-hidden="true" />
            关闭右侧
          </button>
        </li>
        <li>
          <button type="button" @click="closeAllTags(selectedTag)">
            <span class="i-svg:close_all" aria-hidden="true" />
            关闭所有
          </button>
        </li>
      </ul>
    </Teleport>
  </nav>
</template>

<script setup lang="ts">
import { useRoute, useRouter, type RouteRecordRaw } from "vue-router";
import { useI18n } from "vue-i18n";
import { resolve } from "path-browserify";
import { useResizeObserver } from "@vueuse/core";
import type { ScrollbarInstance } from "element-plus";
import { DeviceEnum } from "@/enums/settings";
import { translateRouteTitle } from "@/lang/utils";
import { useAppStore, usePermissionStore, useTagsViewStore } from "@/store";
import WorkspaceTabItem from "./WorkspaceTabItem.vue";
import WorkspaceTabsOverflow from "./WorkspaceTabsOverflow.vue";

interface ContextMenu {
  visible: boolean;
  x: number;
  y: number;
}

defineProps<{ slideSelection?: boolean }>();

const router = useRouter();
const route = useRoute();
const { t } = useI18n();

// 状态管理
const appStore = useAppStore();
const permissionStore = usePermissionStore();
const tagsViewStore = useTagsViewStore();
const isMobile = computed(() => appStore.device === DeviceEnum.MOBILE);

const { visitedViews } = storeToRefs(tagsViewStore);

// 当前选中的标签
const selectedTag = ref<TagView | null>(null);

// 右键菜单状态
const contextMenu = reactive<ContextMenu>({
  visible: false,
  x: 0,
  y: 0,
});
const contextMenuRef = ref<HTMLElement | null>(null);
let menuTrigger: HTMLButtonElement | null = null;

const scrollbarRef = ref<ScrollbarInstance>();
const stripRef = ref<HTMLElement>();
const listRef = ref<HTMLElement>();
const indicatorRef = ref<HTMLElement>();
const hasOverflow = ref(false);

function activeTabButton() {
  return listRef.value?.querySelector<HTMLButtonElement>(
    ".workspace-tab__open[aria-current='page']"
  );
}

function syncSelectionIndicator() {
  const list = listRef.value;
  const indicator = indicatorRef.value;
  if (!list || !indicator) return;

  const rect = activeTabButton()?.closest(".workspace-tab")?.getBoundingClientRect();
  if (!rect?.width || !rect.height) {
    list.removeAttribute("data-tab-selection");
    return;
  }

  // 用滚动内容内的坐标，滚动时底板与页签一起移动；首次定位不播放过渡。
  const origin = list.getBoundingClientRect();
  indicator.toggleAttribute("data-tab-animate", list.hasAttribute("data-tab-selection"));
  indicator.style.width = `${rect.width}px`;
  indicator.style.height = `${rect.height}px`;
  indicator.style.transform = `translate(${rect.left - origin.left}px, ${rect.top - origin.top}px)`;
  list.setAttribute("data-tab-selection", "");
}

function revealActiveTab() {
  if (!isMobile.value) return;

  const scrollbar = scrollbarRef.value;
  const viewport = scrollbar?.wrapRef;
  const tab = activeTabButton()?.closest(".workspace-tab");
  if (!scrollbar || !viewport?.clientWidth || !tab) return;

  const start = viewport.getBoundingClientRect().left;
  const end = start + viewport.clientWidth;
  const rect = tab.getBoundingClientRect();
  if (rect.left < start || rect.width > viewport.clientWidth) {
    scrollbar.setScrollLeft(viewport.scrollLeft + rect.left - start);
  } else if (rect.right > end) {
    scrollbar.setScrollLeft(viewport.scrollLeft + Math.ceil(rect.right - end));
  }
}

function syncTabStrip() {
  const strip = stripRef.value;
  const list = listRef.value;
  if (!strip?.clientWidth || !list) return;
  // 桌面不显示溢出入口，也不因为切换或新增页签而改变用户的横向位置。
  hasOverflow.value =
    isMobile.value && list.getBoundingClientRect().width > strip.clientWidth + 0.5;
  syncSelectionIndicator();
  if (isMobile.value) nextTick(revealActiveTab);
}

function activateTag(tag: TagView) {
  return router.push(tag.fullPath);
}

async function selectOverflowTab(tag: TagView) {
  await activateTag(tag);
  await nextTick();
  revealActiveTab();
  activeTabButton()?.focus({ preventScroll: true });
}

useResizeObserver([stripRef, listRef], syncTabStrip);
watch([() => route.fullPath, isMobile], syncTabStrip, { flush: "post" });

// 判断是否为第一个标签
const isFirstView = computed(() => {
  if (!selectedTag.value) return false;
  return (
    selectedTag.value.path === "/dashboard" ||
    selectedTag.value.fullPath === visitedViews.value[1]?.fullPath
  );
});

// 判断是否为最后一个标签
const isLastView = computed(() => {
  if (!selectedTag.value) return false;
  return selectedTag.value.fullPath === visitedViews.value[visitedViews.value.length - 1]?.fullPath;
});

/**
 * 递归提取固定标签
 */
const extractAffixTags = (routes: RouteRecordRaw[], basePath = "/"): TagView[] => {
  const affixTags: TagView[] = [];

  const traverse = (routeList: RouteRecordRaw[], currentBasePath: string) => {
    routeList.forEach((route) => {
      const fullPath = resolve(currentBasePath, route.path);

      // 如果是固定标签，添加到列表
      if (route.meta?.affix) {
        affixTags.push({
          path: fullPath,
          fullPath,
          name: String(route.name || ""),
          title: route.meta.title || "no-name",
          icon: route.meta.icon,
          affix: true,
          keepAlive: route.meta.keepAlive || false,
        });
      }

      // 递归处理子路由
      if (route.children?.length) {
        traverse(route.children, fullPath);
      }
    });
  };

  traverse(routes, basePath);
  return affixTags;
};

/**
 * 初始化固定标签
 */
const initAffixTags = () => {
  const affixTags = extractAffixTags(permissionStore.routes);

  affixTags.forEach((tag) => {
    if (tag.name) {
      tagsViewStore.addVisitedView(tag);
    }
  });
};

/**
 * 添加当前路由标签
 */
const addCurrentTag = () => {
  if (!route.meta?.title) return;

  tagsViewStore.addView({
    name: route.name as string,
    title: route.meta.title,
    icon: route.meta.icon,
    path: route.path,
    fullPath: route.fullPath,
    affix: route.meta.affix || false,
    keepAlive: route.meta.keepAlive || false,
    query: route.query,
  });
};

/**
 * 打开右键菜单
 */
const openContextMenu = (tag: TagView, event: MouseEvent | KeyboardEvent) => {
  const item = (event.currentTarget as HTMLElement).closest(".workspace-tab");
  if (!item) return;
  const anchor = item.getBoundingClientRect();
  menuTrigger =
    (event.target instanceof Element ? event.target.closest("button") : null) ??
    item.querySelector(".workspace-tab__open");

  selectedTag.value = tag;
  contextMenu.x = anchor.left;
  contextMenu.y = anchor.bottom + 6;
  contextMenu.visible = true;

  nextTick(() => {
    const menu = contextMenuRef.value;
    if (!menu || !contextMenu.visible) return;

    const gutter = 8;
    contextMenu.x = Math.max(gutter, Math.min(anchor.left, innerWidth - menu.offsetWidth - gutter));
    if (contextMenu.y + menu.offsetHeight > innerHeight - gutter) {
      contextMenu.y = Math.max(gutter, anchor.top - menu.offsetHeight - 6);
    }
    if (event instanceof KeyboardEvent || event.type === "click") {
      menu.querySelector("button")?.focus({ preventScroll: true });
    }
  });
};

/**
 * 关闭右键菜单
 */
const closeContextMenu = () => {
  contextMenu.visible = false;
  menuTrigger = null;
};

const dismissContextMenu = () => {
  menuTrigger?.focus({ preventScroll: true });
  closeContextMenu();
};

/**
 * 处理滚轮事件
 */
const handleScroll = (event: WheelEvent) => {
  closeContextMenu();

  const scrollbar = scrollbarRef.value;
  const scrollWrapper = scrollbar?.wrapRef;
  if (!scrollbar || !scrollWrapper) return;

  const hasHorizontalScroll = scrollWrapper.scrollWidth > scrollWrapper.clientWidth;
  if (!hasHorizontalScroll) return;

  const deltaY = event.deltaY || -(event as any).wheelDelta || 0;
  const newScrollLeft = scrollWrapper.scrollLeft + deltaY;

  scrollbar.setScrollLeft(newScrollLeft);
};

/**
 * 刷新标签
 */
const refreshSelectedTag = (tag: TagView | null) => {
  if (!tag) return;

  tagsViewStore.delCachedView(tag);
  nextTick(() => {
    router.replace("/redirect" + tag.fullPath);
  });
};

/**
 * 关闭标签
 */
const closeSelectedTag = (tag: TagView | null) => {
  if (!tag) return;

  tagsViewStore.delView(tag).then((result: any) => {
    if (tagsViewStore.isActive(tag)) {
      tagsViewStore.toLastView(result.visitedViews, tag);
    }
  });
};

/**
 * 关闭左侧标签
 */
const closeLeftTags = () => {
  if (!selectedTag.value) return;

  tagsViewStore.delLeftViews(selectedTag.value).then((result: any) => {
    const hasCurrentRoute = result.visitedViews.some((item: TagView) => item.path === route.path);

    if (!hasCurrentRoute) {
      tagsViewStore.toLastView(result.visitedViews);
    }
  });
};

/**
 * 关闭右侧标签
 */
const closeRightTags = () => {
  if (!selectedTag.value) return;

  tagsViewStore.delRightViews(selectedTag.value).then((result: any) => {
    const hasCurrentRoute = result.visitedViews.some((item: TagView) => item.path === route.path);

    if (!hasCurrentRoute) {
      tagsViewStore.toLastView(result.visitedViews);
    }
  });
};

/**
 * 关闭其他标签
 */
const closeOtherTags = () => {
  if (!selectedTag.value) return;

  activateTag(selectedTag.value);
  tagsViewStore.delOtherViews(selectedTag.value);
};

/**
 * 关闭所有标签
 */
const closeAllTags = (tag: TagView | null) => {
  tagsViewStore.delAllViews().then((result: any) => {
    tagsViewStore.toLastView(result.visitedViews, tag || undefined);
  });
};

// 右键菜单管理
const useContextMenuManager = () => {
  const handleOutsideClick = () => {
    closeContextMenu();
  };

  watchEffect(() => {
    if (contextMenu.visible) {
      document.addEventListener("click", handleOutsideClick);
    } else {
      document.removeEventListener("click", handleOutsideClick);
    }
  });

  // 组件卸载时清理
  onBeforeUnmount(() => {
    document.removeEventListener("click", handleOutsideClick);
  });
};

// 监听路由变化
watch(route, addCurrentTag, { immediate: true });

// 初始化
onMounted(() => {
  initAffixTags();
  nextTick(syncTabStrip);
});

// 启用右键菜单管理
useContextMenuManager();
</script>

<style lang="scss" scoped>
.tags-container {
  width: 100%;
  height: $tags-view-height;
  padding: 0 var(--workspace-content-inline, clamp(12px, 1.75vw, 27px));
  background: var(--workspace-surface);
  border-bottom: 1px solid var(--workspace-rail-divider, var(--workspace-line));

  .scroll-container {
    flex: 1 1 0;
    min-width: 0;
    height: 100%;
    white-space: nowrap;
  }

  :deep(.el-scrollbar__wrap) {
    overscroll-behavior-inline: contain;
  }
}

.tags-strip {
  display: flex;
  align-items: center;
  width: 100%;
  min-width: 0;
  height: 100%;
}

.tags-list {
  display: flex;
  gap: var(--workspace-tab-gap, 6px);
  align-items: center;
  width: max-content;
  height: 100%;

  &--sliding {
    position: relative;
    isolation: isolate;
  }

  &[data-tab-selection] :deep(.workspace-tab.is-current:not(.is-context-target)) {
    background-color: transparent;
    border-color: transparent;
    box-shadow: none;
    transition: none;
  }
}

.tags-indicator-layer {
  position: absolute;
  inset: 0;
  z-index: -1;
  overflow: clip;
  pointer-events: none;
}

.workspace-tab-indicator {
  --tab-slide-ease: cubic-bezier(0.24, 0.76, 0.28, 1);

  position: absolute;
  inset: 0 auto auto 0;
  box-sizing: border-box;
  visibility: hidden;
  background-color: var(--workspace-tab-active-fill);
  border: 1px solid var(--workspace-tab-active-line);
  border-radius: var(--workspace-inset-radius);
  box-shadow: var(--workspace-tab-active-shadow);

  .tags-list[data-tab-selection] & {
    visibility: visible;
  }

  &[data-tab-animate] {
    transition:
      transform 190ms var(--tab-slide-ease),
      width 190ms var(--tab-slide-ease),
      height 190ms var(--tab-slide-ease);
  }
}

@media (prefers-reduced-motion: reduce) {
  .workspace-tab-indicator[data-tab-animate] {
    transition: none;
  }
}

.contextmenu {
  position: fixed;
  z-index: 3000;
  min-width: 158px;
  max-width: calc(100vw - 16px);
  max-height: calc(100vh - 16px);
  padding: 5px;
  margin: 0;
  overflow: auto;
  color: var(--workspace-ink);
  list-style: none;
  background: var(--workspace-surface);
  border: 1px solid var(--workspace-line);
  border-radius: 10px;
  box-shadow: var(--el-box-shadow-light);

  button {
    display: flex;
    gap: 9px;
    align-items: center;
    width: 100%;
    min-height: 34px;
    padding: 4px 9px;
    font-family: var(--workspace-font);
    font-size: 0.8125rem;
    color: inherit;
    text-align: start;
    cursor: pointer;
    background: transparent;
    border: 0;
    border-radius: 6px;

    &:is(:hover, :focus-visible) {
      color: var(--workspace-accent-ink);
      outline-offset: -2px;
      background: var(--workspace-tint);
    }
  }

  li:first-child {
    padding-bottom: 3px;
  }

  [aria-hidden="true"] {
    width: 15px;
    height: 15px;
  }
}
</style>
