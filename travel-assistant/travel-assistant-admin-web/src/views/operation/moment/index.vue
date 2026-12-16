<!-- 与心同行动态 -->
<template>
  <div class="app-container">
    <!-- 搜索区域 -->
    <div class="filter-section">
      <el-form ref="queryFormRef" :model="queryParams" :inline="true">
        <el-form-item label="关键字" prop="keywords">
          <el-input
            v-model.trim="queryParams.keywords"
            placeholder="请输入动态标题"
            clearable
            @keyup.enter="handleQuery"
          />
        </el-form-item>

        <el-form-item label="内容类型" prop="contentType">
          <el-select
            v-model="queryParams.contentType"
            placeholder="全部"
            clearable
            style="width: 140px"
          >
            <el-option
              v-for="(label, value) in contentTypes"
              :key="value"
              :label="label"
              :value="value"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="发布状态" prop="publishStatus">
          <el-select
            v-model="queryParams.publishStatus"
            placeholder="全部"
            clearable
            style="width: 140px"
          >
            <el-option label="草稿" :value="0" />
            <el-option label="已发布" :value="1" />
            <el-option label="已下架" :value="2" />
          </el-select>
        </el-form-item>

        <el-form-item class="search-buttons">
          <el-button type="primary" icon="search" @click="handleQuery">搜索</el-button>
          <el-button icon="refresh" @click="handleResetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-card shadow="hover" class="table-section">
      <div class="table-section__toolbar">
        <div class="table-section__toolbar--actions">
          <el-button
            v-hasPerm="['operation:moment:create']"
            type="primary"
            icon="plus"
            @click="handleOpenDialog()"
          >
            新增动态
          </el-button>
        </div>
      </div>

      <el-table
        ref="dataTableRef"
        v-loading="loading"
        :data="pageData"
        highlight-current-row
        class="table-section__content"
        border
        @selection-change="handleSelectionChange"
      >
        <template #empty>
          <div v-if="!loading && filtered" class="moment-empty">
            没有符合条件的动态
            <el-button type="primary" link @click="handleResetQuery">清空筛选</el-button>
          </div>
          <span v-else-if="!loading">暂无动态</span>
        </template>
        <el-table-column type="index" label="序号" width="56" />
        <el-table-column key="coverImage" label="封面" width="92" align="center">
          <template #default="scope">
            <el-image
              v-if="scope.row.coverImage"
              :src="scope.row.coverImage"
              class="moment-cover"
              fit="cover"
              :preview-teleported="true"
              :preview-src-list="[scope.row.coverImage]"
            />
            <span v-else class="moment-cover moment-cover--empty">无封面</span>
          </template>
        </el-table-column>
        <el-table-column
          key="title"
          label="动态标题"
          prop="title"
          min-width="188"
          show-overflow-tooltip
        />
        <el-table-column key="publishStatus" label="发布状态" width="94" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.publishStatus === 0" type="info" class="workspace-table-status">
              草稿
            </el-tag>
            <el-tag
              v-else-if="row.publishStatus === 1"
              type="success"
              class="workspace-table-status"
            >
              已发布
            </el-tag>
            <el-tag
              v-else-if="row.publishStatus === 2"
              type="warning"
              class="workspace-table-status"
            >
              已下架
            </el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column key="contentType" label="内容类型" width="88" align="center">
          <template #default="{ row }">
            {{ contentTypes[row.contentType] ?? "—" }}
          </template>
        </el-table-column>
        <el-table-column key="isTop" label="置顶" width="66" align="center">
          <template #default="{ row }">
            <span v-if="row.isTop === 1" class="moment-pinned">置顶</span>
            <span v-else>否</span>
          </template>
        </el-table-column>
        <el-table-column label="操作时间" width="184">
          <template #default="{ row }">
            <div class="moment-time">
              <div>创建 {{ row.createAt || "—" }}</div>
              <div v-if="row.publishTime">发布 {{ row.publishTime }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          fixed="right"
          align="right"
          label="操作"
          width="266"
          class-name="workspace-action-column"
        >
          <template #default="scope">
            <el-button type="info" size="small" link @click="handlePreview(scope.row)">
              预览
            </el-button>
            <el-button
              v-hasPerm="['operation:moment:update']"
              type="primary"
              size="small"
              link
              @click="handleOpenDialog(scope.row.id)"
            >
              编辑
            </el-button>
            <el-button
              v-if="scope.row.publishStatus !== 1"
              v-hasPerm="['operation:moment:update']"
              type="success"
              size="small"
              link
              @click="handlePublish(scope.row.id, 1)"
            >
              发布
            </el-button>
            <el-button
              v-if="scope.row.publishStatus === 1"
              v-hasPerm="['operation:moment:update']"
              type="warning"
              size="small"
              link
              @click="handlePublish(scope.row.id, 2)"
            >
              下架
            </el-button>
            <el-button
              v-if="scope.row.isTop !== 1"
              v-hasPerm="['operation:moment:update']"
              type="info"
              size="small"
              link
              @click="handleToggleTop(scope.row.id, 1)"
            >
              置顶
            </el-button>
            <el-button
              v-if="scope.row.isTop === 1"
              v-hasPerm="['operation:moment:update']"
              size="small"
              link
              @click="handleToggleTop(scope.row.id, 0)"
            >
              取消置顶
            </el-button>
            <el-button
              v-hasPerm="['operation:moment:delete']"
              type="danger"
              size="small"
              link
              @click="handleDelete(scope.row.id)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <pagination
        v-if="total > 0"
        v-model:total="total"
        v-model:page="queryParams.curPage"
        v-model:limit="queryParams.pageSize"
        @pagination="fetchData"
      />
    </el-card>

    <!-- 动态表单弹窗 -->
    <ContentEditorDialog
      v-slot="{ compact }"
      v-model="dialog.visible"
      :title="dialog.title"
      :loading="submitLoading"
      @submit="handleSubmit"
      @close="handleCloseDialog"
    >
      <el-form
        ref="dataFormRef"
        :model="formData"
        :rules="rules"
        :label-position="compact ? 'top' : 'right'"
        label-width="88px"
        scroll-to-error
      >
        <el-form-item label="动态标题" prop="title">
          <el-input
            v-model.trim="formData.title"
            placeholder="请输入动态标题"
            :maxlength="200"
            show-word-limit
          />
        </el-form-item>

        <el-form-item label="封面图" prop="coverImage" class="moment-upload">
          <SingleImageUpload
            v-model="formData.coverImage"
            :data="{ bucket: 'content' }"
            :style="{ width: '144px', height: '81px' }"
          />
          <span class="upload-tip">建议比例 16:9，≤100KB</span>
        </el-form-item>

        <el-row :gutter="16">
          <el-col :span="compact ? 24 : 12">
            <el-form-item label="内容类型" prop="contentType">
              <el-select
                v-model="formData.contentType"
                placeholder="请选择内容类型"
                style="width: 100%"
              >
                <el-option
                  v-for="(label, value) in contentTypes"
                  :key="value"
                  :label="label"
                  :value="value"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="compact ? 24 : 12">
            <el-form-item label="是否置顶" prop="isTop">
              <el-switch
                v-model="formData.isTop"
                :active-value="1"
                :inactive-value="0"
                active-text="是"
                inactive-text="否"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <!-- 图文：正文内容 -->
        <el-form-item v-if="formData.contentType === 0" label="正文内容" prop="content">
          <WangEditor
            v-model="formData.content"
            collapsible
            height="clamp(180px, 100dvh - 540px, 420px)"
          />
        </el-form-item>

        <!-- 视频：视频链接 -->
        <el-form-item v-if="formData.contentType === 1" label="视频链接" prop="videoUrl">
          <el-input
            v-model.trim="formData.videoUrl"
            placeholder="请输入视频链接"
            :maxlength="500"
          />
        </el-form-item>

        <!-- 链接：外部链接 -->
        <el-form-item v-if="formData.contentType === 2" label="外部链接" prop="externalUrl">
          <el-input
            v-model.trim="formData.externalUrl"
            placeholder="请输入外部链接"
            :maxlength="500"
          />
        </el-form-item>
      </el-form>
    </ContentEditorDialog>

    <!-- 预览弹窗（手机端效果） -->
    <el-dialog v-model="previewVisible" title="动态预览" width="400px" destroy-on-close>
      <div class="preview-phone">
        <img v-if="previewData.coverImage" :src="previewData.coverImage" class="preview-cover" />
        <h3 class="preview-title">{{ previewData.title }}</h3>
        <div v-if="previewData.content" class="preview-content" v-html="previewData.content" />
        <div v-else-if="previewData.videoUrl" class="preview-video">
          <video :src="previewData.videoUrl" controls style="width: 100%; max-height: 240px" />
        </div>
        <div v-else-if="previewData.externalUrl" class="preview-link">
          <el-link :href="previewData.externalUrl" target="_blank" type="primary">查看原文</el-link>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
defineOptions({
  name: "Moment",
  inheritAttrs: false,
});

import MomentAPI from "@/api/operation/moment";
import type { MomentItem, MomentForm, MomentQueryParams } from "@/types/api";
import { ElMessage, ElMessageBox } from "element-plus";
import WangEditor from "@/components/WangEditor/index.vue";
import ContentEditorDialog from "@/components/WangEditor/ContentEditorDialog.vue";
import SingleImageUpload from "@/components/Upload/SingleImageUpload.vue";

const queryFormRef = ref();
const dataFormRef = ref();

const loading = ref(false);
const submitLoading = ref(false);
const selectIds = ref<number[]>([]);
const total = ref(0);
const contentTypes = ["图文", "视频", "链接"];
const filtered = ref(false);

const queryParams = reactive<MomentQueryParams>({
  curPage: 1,
  pageSize: 10,
  keywords: "",
  contentType: undefined,
  publishStatus: undefined,
});

// 动态表格数据
const pageData = ref<MomentItem[]>([]);

const dialog = reactive({
  title: "",
  visible: false,
});

const previewVisible = ref(false);
const previewData = reactive({
  title: "",
  coverImage: "",
  content: "",
  videoUrl: "",
  externalUrl: "",
});

const formData = reactive<MomentForm>({
  id: undefined,
  title: "",
  contentType: 0,
  content: "",
  videoUrl: "",
  externalUrl: "",
  coverImage: "",
  isTop: 0,
  publishStatus: 0,
});

const rules = reactive({
  title: [{ required: true, message: "请输入动态标题", trigger: "blur" }],
  coverImage: [{ required: true, message: "请上传封面图", trigger: "change" }],
  contentType: [{ required: true, message: "请选择内容类型", trigger: "change" }],
  content: [{ required: true, message: "请输入正文内容", trigger: "blur" }],
  videoUrl: [{ required: true, message: "请输入视频链接", trigger: "blur" }],
  externalUrl: [{ required: true, message: "请输入外部链接", trigger: "blur" }],
});

// 获取数据
function fetchData() {
  loading.value = true;
  const hasFilters =
    !!queryParams.keywords || queryParams.contentType != null || queryParams.publishStatus != null;
  MomentAPI.getPage(queryParams)
    .then((res) => {
      filtered.value = hasFilters;
      pageData.value = res.data;
      total.value = res.page?.total ?? 0;
    })
    .finally(() => {
      loading.value = false;
    });
}

// 查询（重置页码后获取数据）
function handleQuery() {
  queryParams.curPage = 1;
  fetchData();
}

// 重置查询
function handleResetQuery() {
  queryFormRef.value.resetFields();
  queryParams.curPage = 1;
  fetchData();
}

// 行复选框选中项变化
function handleSelectionChange(selection: any) {
  selectIds.value = selection.map((item: any) => item.id);
}

// 打开动态弹窗
function handleOpenDialog(id?: number) {
  dialog.visible = true;
  if (id) {
    dialog.title = "修改动态";
    MomentAPI.getFormData(id).then((data) => {
      Object.assign(formData, data);
    });
  } else {
    dialog.title = "新增动态";
    formData.id = undefined;
  }
}

// 动态表单提交
function handleSubmit() {
  dataFormRef.value.validate((valid: any) => {
    if (valid) {
      submitLoading.value = true;
      const id = formData.id;
      if (id) {
        MomentAPI.update(id, formData)
          .then(() => {
            ElMessage.success("修改成功");
            handleCloseDialog();
            handleResetQuery();
          })
          .finally(() => (submitLoading.value = false));
      } else {
        MomentAPI.create(formData)
          .then(() => {
            ElMessage.success("新增成功");
            handleCloseDialog();
            handleResetQuery();
          })
          .finally(() => (submitLoading.value = false));
      }
    }
  });
}

// 重置表单
function resetForm() {
  dataFormRef.value.resetFields();
  dataFormRef.value.clearValidate();
  formData.id = undefined;
  formData.contentType = 0;
  formData.content = "";
  formData.videoUrl = "";
  formData.externalUrl = "";
  formData.coverImage = "";
  formData.isTop = 0;
}

// 关闭动态弹窗
function handleCloseDialog() {
  dialog.visible = false;
  resetForm();
}

// 发布/下架
function handlePublish(id: number, publishStatus: number) {
  const actionText = publishStatus === 1 ? "发布" : "下架";
  ElMessageBox.confirm(`确认${actionText}该动态?`, "提示", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
  }).then(() => {
    MomentAPI.publish(id, publishStatus).then(() => {
      ElMessage.success(`${actionText}成功`);
      fetchData();
    });
  });
}

// 置顶/取消置顶
function handleToggleTop(id: number, isTop: number) {
  const actionText = isTop === 1 ? "置顶" : "取消置顶";
  ElMessageBox.confirm(`确认${actionText}该动态?`, "提示", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
  }).then(() => {
    MomentAPI.toggleTop(id, isTop).then(() => {
      ElMessage.success(`${actionText}成功`);
      fetchData();
    });
  });
}

function handlePreview(row: any) {
  Object.assign(previewData, {
    title: row.title || "",
    coverImage: row.coverImage || "",
    content: row.content || "",
    videoUrl: row.videoUrl || "",
    externalUrl: row.externalUrl || "",
  });
  previewVisible.value = true;
}

// 删除动态
function handleDelete(id: number) {
  ElMessageBox.confirm("确认删除该动态?", "警告", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
  }).then(() => {
    loading.value = true;
    MomentAPI.deleteByIds(String(id))
      .then(() => {
        ElMessage.success("删除成功");
        handleResetQuery();
      })
      .finally(() => (loading.value = false));
  });
}

onMounted(() => {
  handleQuery();
});
</script>

<style scoped>
.moment-empty {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: center;
  min-height: 92px;
  color: var(--workspace-muted);
}

.moment-cover {
  display: block;
  width: 64px;
  height: 36px;
  margin: 0 auto;
  border-radius: 4px;
}

.moment-cover--empty {
  font-size: 12px;
  line-height: 36px;
  color: var(--workspace-muted);
  background: var(--workspace-subtle);
}

.moment-pinned {
  font-weight: 600;
  color: var(--workspace-accent-ink);
}

.moment-time {
  font-size: var(--workspace-type-secondary);
  line-height: 18px;
}

.moment-upload :deep(.el-form-item__content) {
  gap: 4px 16px;
}

.moment-upload :deep(.single-upload__image) {
  width: 100%;
  height: 100%;
}

.moment-upload :deep(.el-image__inner) {
  object-fit: cover;
}

.upload-tip {
  font-size: var(--workspace-type-secondary);
  color: var(--workspace-muted);
}

.preview-phone {
  max-width: 375px;
  margin: 0 auto;
  overflow: hidden;
  border: 1px solid var(--workspace-line);
  border-radius: 12px;
  .preview-cover {
    display: block;
    width: 100%;
    aspect-ratio: 16/9;
    object-fit: cover;
  }
  .preview-title {
    padding: 14px 16px 0;
    margin: 0;
    font-size: 17px;
    font-weight: 600;
  }
  .preview-content {
    padding: 10px 16px 16px;
    font-size: 15px;
    line-height: 1.7;
    word-break: break-all;
  }
}
</style>

<style>
.preview-content img,
.preview-content video {
  max-width: 100% !important;
  height: auto !important;
}
</style>
