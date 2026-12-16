<template>
  <div
    class="workspace-tab"
    :class="{ 'is-current': active, 'is-context-target': contextTarget }"
    @auxclick.middle.prevent="closeTab"
    @contextmenu.prevent.stop="emit('menu', $event)"
    @keydown.shift.f10.prevent.stop="emit('menu', $event)"
  >
    <button
      class="workspace-tab__open"
      type="button"
      :aria-current="active ? 'page' : undefined"
      :title="label"
      @click="emit('activate')"
    >
      <component
        :is="vectorIcon"
        v-if="vectorIcon"
        class="workspace-tab__icon"
        aria-hidden="true"
      />
      <span v-else :class="['workspace-tab__icon', `i-svg:${icon}`]" aria-hidden="true" />
      <span class="workspace-tab__label">{{ label }}</span>
    </button>
    <button
      v-if="active"
      class="workspace-tab__more"
      type="button"
      :aria-label="actionsLabel"
      :aria-expanded="contextTarget"
      @click.stop="emit('menu', $event)"
    >
      <More aria-hidden="true" />
    </button>
    <button
      v-if="!affix"
      class="workspace-tab__close"
      type="button"
      :aria-label="closeLabel"
      :title="closeLabel"
      @click.stop="closeTab"
    >
      <Close aria-hidden="true" />
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed } from "vue";
import * as icons from "@element-plus/icons-vue";

const { Close, Document, House, More } = icons;
const props = defineProps<{
  label: string;
  icon?: string;
  home?: boolean;
  active: boolean;
  affix?: boolean;
  contextTarget: boolean;
  closeLabel: string;
  actionsLabel: string;
}>();

const emit = defineEmits<{
  activate: [];
  close: [];
  menu: [event: MouseEvent | KeyboardEvent];
}>();

const vectorIcon = computed(() => {
  if (props.home) return House;
  if (!props.icon) return Document;
  if (!props.icon.startsWith("el-icon-")) return null;
  const name = props.icon.slice(8);
  return Object.hasOwn(icons, name) ? icons[name as keyof typeof icons] : Document;
});

function closeTab() {
  if (!props.affix) emit("close");
}
</script>

<style lang="scss" scoped>
.workspace-tab {
  --tab-ink: #526177;
  --tab-hover: #f3f6fb;
  --tab-selected-bg: #edf2ff;
  --tab-selected-ink: #244eb5;
  --tab-context-bg: #f1f5ff;
  --tab-context-line: #cddcfa;
  --tab-control-hover: #e1e8f7;

  display: flex;
  flex: 0 0 auto;
  gap: 1px;
  align-items: center;
  min-width: 0;
  padding-inline-end: 3px;
  color: var(--tab-ink);
  border: 1px solid transparent;
  border-radius: var(--workspace-inset-radius);
  transition:
    background-color 140ms ease-out,
    border-color 140ms ease-out;

  &:hover {
    background-color: var(--tab-hover);
  }

  &.is-current {
    color: var(--tab-selected-ink);
    background-color: var(--tab-selected-bg);
    border-color: var(--workspace-selection-line);
  }

  &.is-context-target {
    background-color: var(--tab-context-bg);
    border-color: var(--tab-context-line);
  }

  button {
    font-family: inherit;
    color: inherit;
    cursor: pointer;
    background: transparent;
    border: 0;
    border-radius: 6px;
  }

  button:focus-visible {
    outline: 2px solid var(--tab-selected-ink);
    outline-offset: -2px;
  }

  &__open {
    display: flex;
    gap: 7px;
    align-items: center;
    min-height: 31px;
    padding: 3px 9px;
    font-size: 0.8125rem;
    font-weight: 600;
    white-space: nowrap;
  }

  &__label {
    max-width: 135px;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  &__icon {
    flex: 0 0 14px;
    width: 14px;
    height: 14px;
  }

  &__close {
    display: grid;
  }

  &__more {
    display: none;
  }

  &__close,
  &__more {
    place-items: center;
    width: 24px;
    height: 24px;
    padding: 0;

    &:hover {
      background-color: var(--tab-control-hover);
    }

    svg {
      width: 12px;
      height: 12px;
    }
  }
}

html.dark .workspace-tab {
  --tab-ink: var(--workspace-muted);
  --tab-hover: var(--workspace-subtle);
  --tab-selected-bg: var(--workspace-tint);
  --tab-selected-ink: var(--workspace-accent-ink);
  --tab-context-bg: var(--workspace-subtle);
  --tab-context-line: var(--workspace-selection-line);
  --tab-control-hover: var(--workspace-control-line);
}

@media (max-width: 680px) {
  .workspace-tab__more {
    display: grid;
    width: 23px;
    height: 26px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .workspace-tab {
    transition: none;
  }
}
</style>
