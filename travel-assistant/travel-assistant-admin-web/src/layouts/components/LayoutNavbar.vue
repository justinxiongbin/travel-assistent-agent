<template>
  <header class="workspace-topbar">
    <slot name="brand" />
    <button
      ref="toggleButton"
      type="button"
      class="workspace-nav-toggle"
      :aria-expanded="expanded"
      :aria-label="label"
      :title="label"
      aria-controls="workspace-rail-menu"
      @click="emit('toggle')"
    >
      <Fold v-if="expanded" aria-hidden="true" />
      <Expand v-else aria-hidden="true" />
    </button>
    <Breadcrumb v-if="showBreadcrumb" class="workspace-topbar__breadcrumb" />
    <div class="workspace-topbar__actions">
      <slot />
    </div>
  </header>
</template>

<script setup lang="ts">
import { ref } from "vue";
import { Expand, Fold } from "@element-plus/icons-vue";
import Breadcrumb from "@/components/Breadcrumb/index.vue";

defineProps<{ expanded: boolean; label: string; showBreadcrumb: boolean }>();
const emit = defineEmits<{ toggle: [] }>();
const toggleButton = ref<HTMLButtonElement | null>(null);

defineExpose({ focusToggle: () => toggleButton.value?.focus({ preventScroll: true }) });
</script>

<style lang="scss" scoped>
.workspace-topbar {
  position: relative;
  z-index: 8;
  display: flex;
  gap: 9px;
  align-items: center;
  min-width: 0;
  padding-inline: 17px 21px;
  background: var(--workspace-surface);
  border-bottom: 1px solid var(--workspace-rail-divider);

  &__breadcrumb {
    min-width: 0;
    overflow: hidden;
    white-space: nowrap;

    :deep(.el-breadcrumb__item) {
      display: flex;
      align-items: center;
      min-width: 0;
    }

    :deep(.el-breadcrumb__inner) {
      overflow: hidden;
      text-overflow: ellipsis;
    }

    :deep(.el-breadcrumb__inner > span) {
      color: var(--workspace-muted);
    }
  }

  &__actions {
    display: flex;
    flex: 0 0 auto;
    align-items: center;
    height: 100%;
    margin-inline-start: auto;
  }
}

.workspace-nav-toggle {
  display: inline-grid;
  flex: 0 0 34px;
  place-items: center;
  width: 34px;
  height: 34px;
  padding: 0;
  margin-inline-start: 3px;
  color: var(--workspace-toggle-ink);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 8px;

  svg {
    width: 17px;
    height: 17px;
  }

  &:hover {
    color: var(--workspace-rail-hover-ink);
    background: var(--workspace-rail-hover);
  }

  &:focus-visible {
    outline: 2px solid var(--workspace-rail-active-ink);
    outline-offset: -2px;
  }
}

@media (max-width: 680px) {
  .workspace-topbar {
    gap: 5px;
    padding-inline: 9px 11px;
  }

  .workspace-nav-toggle {
    order: -1;
    margin-inline-start: 0;
  }
}
</style>
