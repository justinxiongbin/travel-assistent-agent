<!-- 多图片上传组件，支持拖拽排序 -->
<template>
  <div class="multi-image-upload">
    <VueDraggable
      v-model="modelValue"
      :animation="150"
      ghost-class="upload-ghost"
      class="upload-list"
    >
      <div
        v-for="(imageUrl, index) in modelValue"
        :key="imageUrl"
        class="upload-file-item"
      >
        <img class="upload-file-item__thumbnail" :src="imageUrl" />
        <span class="upload-file-item__actions" @click.stop="handlePreviewImage(imageUrl, index)">
          <el-icon><zoom-in /></el-icon>
        </span>
        <el-icon class="upload-file-item__delete" @click.stop="handleRemove(imageUrl)">
          <CircleCloseFilled />
        </el-icon>
      </div>
    </VueDraggable>

    <el-upload
      list-type="picture-card"
      :show-file-list="false"
      :before-upload="handleBeforeUpload"
      :http-request="handleUpload"
      :on-success="handleSuccess"
      :on-error="handleError"
      :accept="props.accept"
      multiple
    >
      <el-icon><Plus /></el-icon>
    </el-upload>

    <el-image-viewer
      v-if="previewVisible"
      :zoom-rate="1.2"
      :initial-index="previewImageIndex"
      :url-list="modelValue"
      @close="handlePreviewClose"
    />
  </div>
</template>
<script setup lang="ts">
import { UploadRawFile, UploadRequestOptions } from "element-plus";
import { VueDraggable } from "vue-draggable-plus";
import FileAPI from "@/api/file";
import type { FileInfo } from "@/types/api";
import { compressImage } from "@/utils/imageCompress";

const props = defineProps({
  data: {
    type: Object,
    default: () => {
      return {};
    },
  },
  name: {
    type: String,
    default: "file",
  },
  limit: {
    type: Number,
    default: 10,
  },
  maxFileSize: {
    type: Number,
    default: 10,
  },
  accept: {
    type: String,
    default: "image/*",
  },
});

const previewVisible = ref(false);
const previewImageIndex = ref(0);

const modelValue = defineModel("modelValue", {
  type: [Array] as PropType<string[]>,
  default: () => [],
});

function handleRemove(imageUrl: string) {
  if (!imageUrl) return;
  const index = modelValue.value.indexOf(imageUrl);
  if (index === -1) return;
  const removed = modelValue.value.splice(index, 1)[0];
  FileAPI.delete(imageUrl).catch(() => {
    // 服务端删除失败，回滚数组
    modelValue.value.splice(index, 0, removed);
    ElMessage.error("删除失败，请稍后重试");
  });
}

function handleBeforeUpload(file: UploadRawFile) {
  // 数量限制检查
  if (modelValue.value.length >= props.limit) {
    ElMessage.warning("最多只能上传 " + props.limit + " 张图片");
    return false;
  }

  const acceptTypes = props.accept.split(",").map((type) => type.trim());

  const isValidType = acceptTypes.some((type) => {
    if (type === "image/*") {
      return file.type.startsWith("image/");
    } else if (type.startsWith(".")) {
      return file.name.toLowerCase().endsWith(type);
    } else {
      return file.type === type;
    }
  });

  if (!isValidType) {
    ElMessage.warning("上传文件的格式不正确，仅支持 " + props.accept);
    return false;
  }

  if (file.size > props.maxFileSize * 1024 * 1024) {
    ElMessage.warning("上传图片不能大于" + props.maxFileSize + "M");
    return false;
  }
  return true;
}

async function handleUpload(options: UploadRequestOptions) {
  return new Promise(async (resolve, reject) => {
    const rawFile = options.file;
    // 前端压缩（≤20MP），超限原图交给后端
    const file = await compressImage(rawFile);

    const formData = new FormData();
    formData.append(props.name, file);

    Object.keys(props.data).forEach((key) => {
      formData.append(key, props.data[key]);
    });

    FileAPI.upload(formData)
      .then((data) => {
        ElMessage.success("上传成功");
        resolve(data);
      })
      .catch((error) => {
        reject(error);
      });
  });
}

const handleSuccess = (fileInfo: FileInfo) => {
  if (fileInfo.url) {
    modelValue.value.push(fileInfo.url);
  }
};

const handleError = (error: any) => {
  ElMessage.error("上传失败: " + (error?.message || "未知错误"));
};

const handlePreviewImage = (imageUrl: string, index: number) => {
  previewImageIndex.value = index;
  previewVisible.value = true;
};

const handlePreviewClose = () => {
  previewVisible.value = false;
};

</script>
<style lang="scss">
.multi-image-upload {
  .upload-list {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
  }

  .el-upload--picture-card {
    display: inline-flex;
  }
}

.upload-file-item {
  position: relative;
  width: 148px;
  height: 148px;
  border: 1px dashed var(--el-border-color-darker);
  border-radius: 6px;
  overflow: hidden;
  cursor: grab;

  &:active {
    cursor: grabbing;
  }

  &__thumbnail {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }

  &__actions {
    position: absolute;
    top: 0;
    left: 0;
    width: 100%;
    height: 100%;
    display: flex;
    align-items: center;
    justify-content: center;
    background: rgba(0, 0, 0, 0.5);
    color: #fff;
    opacity: 0;
    transition: opacity 0.2s;
    cursor: pointer;
    pointer-events: none;

    .el-icon {
      font-size: 20px;
      pointer-events: auto;
    }
  }

  &:hover &__actions {
    opacity: 1;
  }

  &__delete {
    position: absolute;
    top: 1px;
    right: 1px;
    font-size: 16px;
    color: #ff7901;
    cursor: pointer;
    background: var(--el-bg-color);
    border-radius: 100%;

    &:hover {
      color: #ff4500;
    }
  }
}

.upload-ghost {
  opacity: 0.4;
  border: 2px dashed var(--el-color-primary);
}
</style>
