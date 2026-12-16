<template>
  <LeftWorkspaceFrame
    :class="layoutClass"
    :expanded="isSidebarOpen"
    :mobile="isMobile"
    :toggle-label="railToggleLabel"
    :dismiss-label="t('navbar.collapseSidebar')"
    @toggle="toggleSidebar"
    @dismiss="closeSidebar"
  >
    <template #brand>
      <LayoutLogo v-if="showLogo" :collapse="false" inline />
    </template>
    <template #toolbar>
      <LayoutToolbar />
    </template>
    <template #rail>
      <el-scrollbar class="workspace-rail__menu">
        <WorkspaceRailMotion>
          <LayoutSidebar :data="routes" base-path="" popper-class="workspace-rail-popover" />
        </WorkspaceRailMotion>
      </el-scrollbar>
    </template>
    <template #tabs>
      <LayoutTagsView v-if="showTagsView" slide-selection />
    </template>
    <LayoutMain />
  </LeftWorkspaceFrame>
</template>

<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { useLayout } from "./useLayout";
import LeftWorkspaceFrame from "./components/LeftWorkspaceFrame.vue";
import LayoutLogo from "./components/LayoutLogo.vue";
import LayoutToolbar from "./components/LayoutToolbar.vue";
import LayoutTagsView from "./components/LayoutTagsView.vue";
import LayoutMain from "./components/LayoutMain.vue";
import LayoutSidebar from "./components/LayoutSidebar.vue";
import WorkspaceRailMotion from "./components/WorkspaceRailMotion.vue";

const {
  layoutClass,
  isMobile,
  showTagsView,
  showLogo,
  isSidebarOpen,
  routes,
  toggleSidebar,
  closeSidebar,
} = useLayout();
const { t } = useI18n();

const railToggleLabel = computed(() =>
  t(isSidebarOpen.value ? "navbar.collapseSidebar" : "navbar.expandSidebar")
);
</script>
