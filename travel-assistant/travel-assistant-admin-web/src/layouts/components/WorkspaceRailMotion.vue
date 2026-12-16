<template>
  <div ref="track" class="workspace-rail-track">
    <span ref="indicator" class="workspace-rail-indicator" aria-hidden="true" />
    <div ref="content" class="workspace-rail-track__content" @transitionend="scheduleSync">
      <slot />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from "vue";

const track = ref<HTMLElement | null>(null);
const indicator = ref<HTMLElement | null>(null);
const content = ref<HTMLElement | null>(null);
let currentRow: HTMLElement | undefined;
let resizeObserver: ResizeObserver | undefined;
let mutationObserver: MutationObserver | undefined;
let pendingFrame = 0;

function selectedRow(menu: HTMLElement) {
  const candidates = menu.querySelectorAll<HTMLElement>(
    ".el-menu-item.is-active, .el-sub-menu:is(.is-active, .has-active-child) > .el-sub-menu__title"
  );

  // 从当前叶子往上找；子菜单未展开或仍把该行裁掉时，指向可见的分组标题。
  for (const row of Array.from(candidates).reverse()) {
    const rect = row.getBoundingClientRect();
    if (!rect.width || !rect.height) continue;

    let clipped = false;
    for (let parent = row.parentElement; parent && parent !== menu; parent = parent.parentElement) {
      if (!parent.classList.contains("el-menu--inline")) continue;
      const clip = parent.getBoundingClientRect();
      if (
        parent.parentElement?.getAttribute("aria-expanded") === "false" ||
        rect.bottom > clip.bottom + 1
      ) {
        clipped = true;
        break;
      }
    }
    if (!clipped) return { row, rect };
  }
}

function syncIndicator() {
  const menu = content.value;
  const host = track.value;
  const marker = indicator.value;
  if (!menu || !host || !marker) return;

  const target = selectedRow(menu);
  if (currentRow !== target?.row) {
    currentRow?.removeAttribute("data-rail-current");
    currentRow = target?.row;
    currentRow?.setAttribute("data-rail-current", "");
  }

  if (target) {
    const { rect } = target;
    const origin = host.getBoundingClientRect();
    // 和菜单一起滚动。首次出现直接对齐，不从侧栏顶端滑入。
    marker.toggleAttribute("data-rail-animate", host.hasAttribute("data-rail-target"));
    marker.style.width = `${rect.width}px`;
    marker.style.height = `${rect.height}px`;
    marker.style.transform = `translate(${rect.left - origin.left}px, ${rect.top - origin.top}px)`;
  }
  host.toggleAttribute("data-rail-target", !!target);
}

function scheduleSync() {
  if (pendingFrame) return;
  pendingFrame = requestAnimationFrame(() => {
    pendingFrame = 0;
    syncIndicator();
  });
}

onMounted(() => {
  if (!content.value) return;
  syncIndicator();
  resizeObserver = new ResizeObserver(scheduleSync);
  resizeObserver.observe(content.value);
  mutationObserver = new MutationObserver(scheduleSync);
  mutationObserver.observe(content.value, {
    subtree: true,
    childList: true,
    attributes: true,
    attributeFilter: ["class", "style", "aria-expanded"],
  });
});

onBeforeUnmount(() => {
  resizeObserver?.disconnect();
  mutationObserver?.disconnect();
  if (pendingFrame) cancelAnimationFrame(pendingFrame);
});
</script>

<style lang="scss" scoped>
.workspace-rail-track {
  position: relative;
  overflow: clip;
  isolation: isolate;

  &__content {
    position: relative;
    z-index: 1;
    display: flow-root;

    :deep(.el-menu:not(.el-menu--popup)) {
      background-color: transparent !important;
    }
  }

  &[data-rail-target] :deep(.el-menu-item.is-active) {
    --workspace-rail-row-bg: transparent;
  }
}

.workspace-rail-indicator {
  --workspace-rail-ease: cubic-bezier(0.24, 0.76, 0.28, 1);

  position: absolute;
  inset: 0 auto auto 0;
  width: 0;
  height: 0;
  pointer-events: none;
  background-color: var(--workspace-rail-active-bg);
  border: 1px solid var(--workspace-selection-line);
  border-radius: var(--workspace-inset-radius);
  opacity: 0;

  &[data-rail-animate] {
    transition:
      transform 190ms var(--workspace-rail-ease),
      width 190ms var(--workspace-rail-ease),
      height 190ms var(--workspace-rail-ease),
      opacity 120ms;
  }

  &::before {
    position: absolute;
    inset: 7px auto 7px 0;
    width: 2px;
    content: "";
    background-color: var(--workspace-rail-active-ink);
    border-radius: 2px;
  }
}

.workspace-rail-track[data-rail-target] > .workspace-rail-indicator {
  opacity: 1;
}

@media (prefers-reduced-motion: reduce) {
  .workspace-rail-indicator[data-rail-animate] {
    transition: none;
  }
}
</style>
