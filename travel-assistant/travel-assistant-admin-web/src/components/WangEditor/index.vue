<!--
 * 基于 wangEditor-next 的富文本编辑器组件二次封装
 * 版权所属 © 2021-present 有来开源组织
 *
 * 开源协议：https://opensource.org/licenses/MIT
 * 项目地址：https://gitee.com/youlaiorg/vue3-element-admin
 *
 * 在使用时，请保留此注释，感谢您对开源的支持
-->

<template>
  <div
    :class="{ 'editor-collapsible': collapsible, 'editor-expanded': expanded }"
    style="z-index: 999; border: 1px solid var(--el-border-color)"
  >
    <button
      v-if="collapsible"
      type="button"
      class="editor-toggle"
      :aria-expanded="expanded"
      @click="expanded = !expanded"
    >
      {{ expanded ? "收起工具" : "更多工具" }}
    </button>
    <!-- 工具栏 -->
    <Toolbar
      :editor="editorRef"
      mode="default"
      :default-config="toolbarConfig"
      style="border-bottom: 1px solid var(--el-border-color)"
    />
    <!-- 编辑器 -->
    <Editor
      v-model="modelValue"
      :style="{ height: height, overflowY: 'hidden' }"
      :default-config="editorConfig"
      mode="default"
      @on-created="handleCreated"
    />
  </div>
</template>

<script setup lang="ts">
import "@wangeditor-next/editor/dist/css/style.css";
import { Toolbar, Editor } from "@wangeditor-next/editor-for-vue";
import { IToolbarConfig, IEditorConfig } from "@wangeditor-next/editor";

// 文件上传 API
import FileAPI from "@/api/file";
import { compressImage } from "@/utils/imageCompress";

// 上传图片回调函数类型
type InsertFnType = (_url: string, _alt: string, _href: string) => void;

defineProps({
  collapsible: Boolean,
  height: {
    type: String,
    default: "500px",
  },
});
const expanded = ref(false);
// 双向绑定
const modelValue = defineModel("modelValue", {
  type: String,
  required: false,
});

// 编辑器实例，必须用 shallowRef，重要！
const editorRef = shallowRef();

// 工具栏配置
const toolbarConfig = ref<Partial<IToolbarConfig>>({});

// 编辑器配置
const editorConfig = ref<Partial<IEditorConfig>>({
  placeholder: "请输入内容..",
  MENU_CONF: {
    uploadImage: {
      async customUpload(file: File, insertFn: InsertFnType) {
        const compressed = await compressImage(file);
        FileAPI.uploadFile(compressed).then((res) => {
          insertFn(res.url, res.name, res.url);
        });
      },
    } as any,
    uploadVideo: {
      customUpload(file: File, insertFn: InsertFnType) {
        FileAPI.uploadFile(file).then((res) => {
          insertFn(res.url, res.name, res.url);
        });
      },
    } as any,
  },
});

// 记录 editor 实例，重要！
const handleCreated = (editor: any) => {
  editorRef.value = editor;
  const value = modelValue.value ?? "";
  if (value) {
    editor.setHtml(value);
  }
};

watch(
  () => modelValue.value,
  (value) => {
    const editor = editorRef.value;
    if (!editor) return;
    const nextValue = value ?? "";
    if (nextValue !== editor.getHtml()) {
      editor.setHtml(nextValue);
    }
  }
);

// 组件销毁时，也及时销毁编辑器，重要！
onBeforeUnmount(() => {
  const editor = editorRef.value;
  if (editor == null) return;
  editor.destroy();
});
</script>

<style scoped lang="scss">
.editor-collapsible {
  width: 100%;
  min-width: 0;
}

.editor-toggle {
  display: none;
}

@media (max-width: 640px) {
  .editor-collapsible:not(.w-e-full-screen-container) {
    position: relative;
  }

  .editor-toggle {
    position: absolute;
    top: 0;
    right: 4px;
    z-index: 1;
    display: block;
    height: 40px;
    padding: 0 6px;
    font-size: var(--workspace-type-secondary);
    color: var(--workspace-accent-ink);
    cursor: pointer;
    background: transparent;
    border: 0;
  }

  .editor-collapsible :deep(.w-e-toolbar) {
    padding-right: 74px;
  }

  /* 沿用同一编辑器实例和工具集，切换时保留选区、撤销记录与上传能力。 */
  .editor-collapsible:not(.editor-expanded) :deep(.w-e-toolbar) {
    > .w-e-bar-divider,
    > .w-e-bar-item:not(
        :has(
          > [data-menu-key="bold"],
          > [data-menu-key="italic"],
          > [data-menu-key="underline"],
          > [data-menu-key="undo"],
          > [data-menu-key="redo"],
          > [data-menu-key="fullScreen"]
        )
      ) {
      display: none;
    }
  }
}
</style>
