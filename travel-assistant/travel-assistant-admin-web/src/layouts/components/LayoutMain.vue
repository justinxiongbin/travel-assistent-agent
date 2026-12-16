<template>
  <section ref="main" class="app-main" :style="{ height: appMainHeight }">
    <router-view>
      <template #default="{ Component }">
        <transition :name="transitionName" mode="out-in">
          <keep-alive :include="cachedViews">
            <component :is="wrappers.get(route.fullPath)" v-if="Component" :key="route.fullPath">
              <component :is="Component" />
            </component>
          </keep-alive>
        </transition>
      </template>
    </router-view>

    <!-- 返回顶部按钮 -->
    <el-backtop target=".app-main">
      <div class="i-svg:backtop w-6 h-6" />
    </el-backtop>
  </section>
</template>

<script setup lang="ts">
import { onBeforeRouteLeave, useRoute } from "vue-router";
import { useSettingsStore, useTagsViewStore } from "@/store";
import variables from "@/styles/variables.module.scss";

const { cachedViews } = toRefs(useTagsViewStore());

const settingsStore = useSettingsStore();

const route = useRoute();
const main = ref<HTMLElement>();

// KeepAlive 按组件名筛选。只为当前页和未关闭的缓存页保留组件类型，不持有旧页面的 VNode。
const wrappers = computed<Map<string, Component>>((previous) => {
  const pages = new Map<string, Component>();
  for (const path of new Set([...cachedViews.value, route.fullPath])) {
    pages.set(path, previous?.get(path) ?? createPageWrapper(path));
  }
  return pages;
});

function createPageWrapper(name: string) {
  return defineComponent({
    name,
    setup(_, { slots }) {
      // .app-main 是所有页签共用的滚动容器，离开前记在当前实例内，销毁时一并释放。
      let scrollTop = 0;
      let scrollLeft = 0;
      onBeforeRouteLeave(() => {
        scrollTop = main.value?.scrollTop ?? 0;
        scrollLeft = main.value?.scrollLeft ?? 0;
      });
      onActivated(async () => {
        await nextTick();
        if (main.value && route.fullPath === name) {
          main.value.scrollTop = scrollTop;
          main.value.scrollLeft = scrollLeft;
        }
      });
      return () => slots.default?.()[0];
    },
  });
}

const appMainHeight = computed(() => {
  if (settingsStore.showTagsView) {
    return `calc(100dvh - ${variables["navbar-height"]} - ${variables["tags-view-height"]})`;
  } else {
    return `calc(100dvh - ${variables["navbar-height"]})`;
  }
});

// 页面切换动画名称
const transitionName = computed(() => {
  return settingsStore.pageSwitchingAnimation ?? "";
});
</script>

<style lang="scss" scoped>
.app-main {
  position: relative;
  min-width: 0;
  overflow-y: auto;
  background-color: var(--workspace-canvas);

  /* fade */
  .fade-enter-active,
  .fade-leave-active {
    transition: opacity 0.3s ease-in-out;
  }
  .fade-enter-from,
  .fade-leave-to {
    opacity: 0;
  }

  /* fade-slide */
  .fade-slide-leave-active,
  .fade-slide-enter-active {
    transition: all 0.3s;
  }
  .fade-slide-enter-from {
    opacity: 0;
    transform: translateX(-30px);
  }
  .fade-slide-leave-to {
    opacity: 0;
    transform: translateX(30px);
  }

  /* fade-scale */
  .fade-scale-leave-active,
  .fade-scale-enter-active {
    transition: all 0.28s;
  }
  .fade-scale-enter-from {
    opacity: 0;
    transform: scale(1.2);
  }
  .fade-scale-leave-to {
    opacity: 0;
    transform: scale(0.8);
  }
}

@media (prefers-reduced-motion: reduce) {
  .app-main {
    .fade-enter-active,
    .fade-leave-active,
    .fade-slide-enter-active,
    .fade-slide-leave-active,
    .fade-scale-enter-active,
    .fade-scale-leave-active {
      transition: none;
    }
  }
}
</style>
