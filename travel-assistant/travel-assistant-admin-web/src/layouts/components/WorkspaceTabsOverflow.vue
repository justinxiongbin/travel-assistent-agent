<template>
  <el-popover
    v-model:visible="opened"
    trigger="click"
    role="dialog"
    :title="t('navbar.allWorkspaceTabs')"
    placement="bottom-end"
    :width="320"
    :offset="7"
    :show-arrow="false"
    :hide-after="0"
    popper-class="workspace-tab-overflow-popper"
    @after-enter="focusFilter"
  >
    <template #reference>
      <button
        ref="trigger"
        class="workspace-tab-overflow__trigger"
        type="button"
        aria-haspopup="dialog"
        :aria-expanded="opened"
      >
        {{ t("navbar.allWorkspaceTabs") }}
        <ArrowDown aria-hidden="true" />
      </button>
    </template>

    <div
      class="workspace-tab-overflow"
      @keydown.esc="dismiss"
      @keydown.down="moveFocus($event, 1)"
      @keydown.up="moveFocus($event, -1)"
    >
      <input
        ref="filter"
        v-model="keyword"
        class="workspace-tab-overflow__filter"
        type="search"
        :aria-label="t('navbar.filterWorkspaceTabs')"
        :placeholder="t('navbar.filterWorkspaceTabs')"
        @keydown.enter="selectFirstMatch"
      />
      <ul v-if="matches.length" ref="list" class="workspace-tab-overflow__list">
        <li v-for="{ tab, label } in matches" :key="tab.fullPath">
          <button
            type="button"
            class="workspace-tab-overflow__option"
            :aria-current="tab.path === activePath ? 'page' : undefined"
            :title="label"
            @click="select(tab)"
          >
            <span>{{ label }}</span>
            <Check v-if="tab.path === activePath" aria-hidden="true" />
          </button>
        </li>
      </ul>
      <p v-else class="workspace-tab-overflow__empty" role="status">
        {{ t("navbar.noMatchingWorkspaceTabs") }}
      </p>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { ArrowDown, Check } from "@element-plus/icons-vue";
import { translateRouteTitle } from "@/lang/utils";

const props = defineProps<{ tabs: TagView[]; activePath: string }>();
const emit = defineEmits<{ select: [tab: TagView] }>();
const { t } = useI18n();
const opened = ref(false);
const keyword = ref("");
const trigger = ref<HTMLButtonElement>();
const filter = ref<HTMLInputElement>();
const list = ref<HTMLElement>();

const matches = computed(() => {
  const query = keyword.value.trim().toLocaleLowerCase();
  return props.tabs
    .map((tab) => ({ tab, label: translateRouteTitle(tab.title) }))
    .filter(
      ({ tab, label }) =>
        label.toLocaleLowerCase().includes(query) ||
        tab.fullPath.toLocaleLowerCase().includes(query)
    );
});

watch(opened, (value) => {
  if (!value) keyword.value = "";
});

function focusFilter() {
  filter.value?.focus({ preventScroll: true });
}

function dismiss(event: KeyboardEvent) {
  if (event.isComposing) return;
  event.preventDefault();
  event.stopPropagation();
  opened.value = false;
  trigger.value?.focus({ preventScroll: true });
}

function select(tab: TagView) {
  opened.value = false;
  emit("select", tab);
}

function selectFirstMatch(event: KeyboardEvent) {
  if (event.isComposing) return;
  event.preventDefault();
  if (matches.value[0]) select(matches.value[0].tab);
}

function moveFocus(event: KeyboardEvent, direction: number) {
  if (event.isComposing) return;
  const options = Array.from(list.value?.querySelectorAll<HTMLButtonElement>("button") ?? []);
  if (!options.length) return;
  event.preventDefault();
  const current = options.findIndex((option) => option === document.activeElement);
  const next = current < 0 ? (direction > 0 ? 0 : options.length - 1) : current + direction;
  if (next === -1) focusFilter();
  else options[Math.min(options.length - 1, next)]?.focus();
}
</script>

<style lang="scss" scoped>
.workspace-tab-overflow {
  color: var(--workspace-ink);

  &__trigger {
    display: inline-flex;
    flex: none;
    gap: 5px;
    align-items: center;
    height: 30px;
    padding: 0 8px;
    margin-inline-start: 6px;
    font-family: inherit;
    font-size: 13px;
    color: var(--workspace-accent-ink);
    white-space: nowrap;
    cursor: pointer;
    background: var(--workspace-surface);
    border: 1px solid var(--workspace-line);
    border-radius: var(--workspace-inset-radius);

    &:hover,
    &[aria-expanded="true"] {
      background: var(--workspace-tint);
      border-color: var(--workspace-selection-line);
    }
  }

  &__filter {
    width: 100%;
    height: 34px;
    padding: 0 9px;
    margin-bottom: 6px;
    font-family: inherit;
    font-size: 13px;
    color: inherit;
    background: var(--workspace-subtle);
    border: 1px solid var(--workspace-line);
    border-radius: var(--workspace-field-radius);

    &:focus {
      outline: 1px solid var(--workspace-accent-ink);
      border-color: var(--workspace-accent-ink);
    }
  }

  &__list {
    max-height: min(310px, 54dvh);
    padding: 0;
    margin: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    list-style: none;
  }

  &__option {
    display: flex;
    gap: 10px;
    align-items: center;
    justify-content: space-between;
    width: 100%;
    min-height: 34px;
    padding: 5px 9px;
    font-family: inherit;
    font-size: 13px;
    color: inherit;
    text-align: start;
    cursor: pointer;
    background: transparent;
    border: 0;
    border-radius: 6px;

    span {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    &:is(:hover, :focus-visible, [aria-current="page"]) {
      color: var(--workspace-accent-ink);
      background: var(--workspace-tint);
    }
  }

  &__empty {
    padding: 7px 5px;
    margin: 0;
    font-size: 13px;
    color: var(--workspace-muted);
  }

  svg {
    flex: none;
    width: 13px;
    height: 13px;
  }
}

.workspace-tab-overflow__trigger svg {
  flex: none;
  width: 12px;
  height: 12px;
}

:global(.workspace-tab-overflow-popper.el-popper) {
  max-width: calc(100vw - 16px);
  padding: 7px;
  background: var(--workspace-surface);
  border-color: var(--workspace-line);
  border-radius: 11px;
  box-shadow: var(--el-box-shadow-light);
}
</style>
