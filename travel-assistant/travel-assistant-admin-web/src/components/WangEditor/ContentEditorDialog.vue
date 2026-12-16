<template>
  <el-dialog
    v-model="visible"
    :title="title"
    :show-close="false"
    :fullscreen="fullscreen"
    align-center
    destroy-on-close
    width="1000px"
    class="workspace-business-dialog content-editor-dialog"
    @close="emit('close')"
    @closed="fullscreen = false"
  >
    <template #header="{ titleId, titleClass, close }">
      <div class="flex-x-between">
        <span :id="titleId" :class="titleClass">{{ title }}</span>
        <div class="dialog-toolbar">
          <el-button
            circle
            :aria-label="fullscreen ? '退出全屏' : '全屏编辑'"
            @click="fullscreen = !fullscreen"
          >
            <template #icon>
              <CopyDocument v-if="fullscreen" />
              <FullScreen v-else />
            </template>
          </el-button>
          <el-button circle aria-label="关闭" @click="close">
            <template #icon><Close /></template>
          </el-button>
        </div>
      </div>
    </template>
    <slot :compact="compact" />
    <template #footer>
      <div class="dialog-footer">
        <el-button type="primary" :loading="loading" @click="emit('submit')">确定</el-button>
        <el-button @click="visible = false">取消</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { useMediaQuery } from "@vueuse/core";

defineProps<{ title: string; loading: boolean }>();
const emit = defineEmits(["submit", "close"]);
const visible = defineModel<boolean>({ required: true });
const fullscreen = ref(false);
const compact = useMediaQuery("(max-width: 640px)");
</script>

<style lang="scss">
/* 只让编辑表单滚动，保留标题、全屏和提交入口。 */
.el-dialog.content-editor-dialog {
  display: flex;
  flex-direction: column;
  max-height: calc(100dvh - 48px);

  &.is-fullscreen {
    max-height: 100dvh;
  }

  > .el-dialog__body {
    flex: 1 1 auto;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
  }

  @media (max-width: 640px) {
    max-height: calc(100dvh - 24px);

    > .el-dialog__header,
    > .el-dialog__footer {
      padding: 10px 14px;
    }

    > .el-dialog__body {
      padding: 14px;
    }
  }
}
</style>
