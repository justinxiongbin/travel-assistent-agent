import { computed, onActivated, onDeactivated, ref, watch } from "vue";
import { useDocumentVisibility } from "@vueuse/core";

/** 只更新当前可见页面。未配置索引服务时不无限轮询；可随时手动刷新。 */
export function useTravelIndexRefresh(pending: () => boolean, refresh: () => Promise<void>) {
  const active = ref(true);
  const visibility = useDocumentVisibility();
  const running = computed(() => active.value && visibility.value === "visible" && pending());
  onDeactivated(() => (active.value = false));
  onActivated(() => (active.value = true));
  watch(
    running,
    (enabled, _, onCleanup) => {
      if (!enabled) return;
      let attempts = 0;
      let stopped = false;
      let timer = window.setTimeout(tick, 4000);
      async function tick() {
        await refresh();
        if (!stopped && ++attempts < 20) {
          timer = window.setTimeout(tick, attempts < 5 ? 4000 : 15000);
        }
      }
      onCleanup(() => {
        stopped = true;
        window.clearTimeout(timer);
      });
    },
    { immediate: true }
  );
}
