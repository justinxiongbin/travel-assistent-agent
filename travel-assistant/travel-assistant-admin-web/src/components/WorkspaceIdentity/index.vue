<template>
  <span class="workspace-identity" :class="{ 'workspace-identity--compact': compact }">
    <span class="workspace-identity__avatar" aria-hidden="true">{{ identity.initial }}</span>
    <span v-if="identity.label" class="workspace-identity__text">
      <strong class="workspace-identity__name" :title="identity.label">{{ identity.label }}</strong>
      <small v-if="showAccount && identity.account && identity.account !== identity.label">
        {{ identity.account }}
      </small>
    </span>
  </span>
</template>

<script setup lang="ts">
import { computed } from "vue";
import { getUserDisplayIdentity } from "@/utils/user-display";

const props = defineProps<{
  nickname?: string | null;
  username?: string | null;
  compact?: boolean;
  showAccount?: boolean;
}>();

const identity = computed(() => getUserDisplayIdentity(props));
</script>

<style lang="scss" scoped>
.workspace-identity {
  --workspace-avatar-size: 32px;

  display: inline-flex;
  gap: 9px;
  align-items: center;
  min-width: 0;
  max-width: 100%;
  vertical-align: middle;
  text-align: start;

  &--compact {
    --workspace-avatar-size: 28px;

    .workspace-identity__text {
      max-width: 110px;
    }
  }

  &__avatar {
    display: inline-grid;
    flex: 0 0 var(--workspace-avatar-size);
    width: var(--workspace-avatar-size);
    height: var(--workspace-avatar-size);
    place-items: center;
    overflow: hidden;
    color: var(--workspace-avatar-ink);
    font-size: 13px;
    font-weight: 700;
    line-height: 1;
    background: var(--workspace-avatar-bg);
    border-radius: 50%;
    user-select: none;
  }

  &__text {
    min-width: 0;
    line-height: 1.45;
  }

  &__name,
  small {
    display: block;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__name {
    color: var(--workspace-identity-ink, var(--workspace-ink));
    font-size: 13px;
    font-weight: 650;
  }

  small {
    color: var(--workspace-muted);
    font-family: Consolas, monospace;
    font-size: 12px;
  }
}
</style>
