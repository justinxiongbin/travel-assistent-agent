<!-- 康养小贴士 -->
<template>
  <div class="app-container">
    <!-- 搜索区域 -->
    <div class="filter-section">
      <el-form ref="queryFormRef" :model="queryParams" :inline="true">
        <el-form-item label="关键字" prop="keywords">
          <el-input
            v-model.trim="queryParams.keywords"
            placeholder="请输入小贴士内容"
            clearable
            @keyup.enter="handleQuery"
          />
        </el-form-item>

        <el-form-item label="发布状态" prop="publishStatus">
          <el-select
            v-model="queryParams.publishStatus"
            placeholder="请选择发布状态"
            clearable
            style="width: 140px"
          >
            <el-option label="草稿" :value="0" />
            <el-option label="已发布" :value="1" />
            <el-option label="下架" :value="2" />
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
            v-hasPerm="['operation:healthtip:create']"
            type="primary"
            icon="plus"
            @click="handleOpenDialog()"
          >
            新增贴士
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
        <el-table-column type="index" label="序号" width="60" />
        <el-table-column
          key="summary"
          label="简介"
          prop="summary"
          min-width="260"
          show-overflow-tooltip
        />
        <el-table-column
          key="publishStatus"
          label="发布状态"
          prop="publishStatus"
          width="100"
          align="center"
        >
          <template #default="scope">
            <el-tag v-if="scope.row.publishStatus === 0" class="workspace-table-status" type="info">
              草稿
            </el-tag>
            <el-tag
              v-else-if="scope.row.publishStatus === 1"
              class="workspace-table-status"
              type="success"
            >
              已发布
            </el-tag>
            <el-tag
              v-else-if="scope.row.publishStatus === 2"
              class="workspace-table-status"
              type="warning"
            >
              已下架
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column key="publishTime" label="发布时间" prop="publishTime" width="170" />
        <el-table-column key="createAt" label="创建时间" prop="createAt" width="170" />
        <el-table-column
          fixed="right"
          align="right"
          label="操作"
          width="166"
          class-name="workspace-action-column"
        >
          <template #default="scope">
            <el-button
              v-hasPerm="['operation:healthtip:update']"
              type="primary"
              size="small"
              link
              @click="handleOpenDialog(scope.row.id)"
            >
              编辑
            </el-button>
            <el-button
              v-if="scope.row.publishStatus !== 1"
              v-hasPerm="['operation:healthtip:update']"
              type="success"
              size="small"
              link
              @click="handlePublish(scope.row.id, 1)"
            >
              发布
            </el-button>
            <el-button
              v-if="scope.row.publishStatus === 1"
              v-hasPerm="['operation:healthtip:update']"
              type="warning"
              size="small"
              link
              @click="handlePublish(scope.row.id, 2)"
            >
              下架
            </el-button>
            <el-button
              v-hasPerm="['operation:healthtip:delete']"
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

    <!-- 康养小贴士表单弹窗 -->
    <ContentEditorDialog
      v-slot="{ compact }"
      v-model="dialog.visible"
      :title="dialog.title"
      :loading="loading"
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
        <el-form-item label="简介" prop="summary">
          <el-input
            v-model.trim="formData.summary"
            :rows="3"
            type="textarea"
            placeholder="请输入简介"
            :maxlength="500"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <WangEditor
            v-model="formData.content"
            collapsible
            height="clamp(180px, 100dvh - 440px, 420px)"
          />
        </el-form-item>
        <el-form-item label="发布状态" prop="publishStatus">
          <el-select
            v-model="formData.publishStatus"
            placeholder="请选择发布状态"
            style="width: 100%"
          >
            <el-option label="草稿" :value="0" />
            <el-option label="已发布" :value="1" />
            <el-option label="下架" :value="2" />
          </el-select>
        </el-form-item>
      </el-form>
    </ContentEditorDialog>
  </div>
</template>

<script setup lang="ts">
defineOptions({
  name: "HealthTip",
  inheritAttrs: false,
});

import HealthTipAPI from "@/api/operation/health-tip";
import type { HealthTipItem, HealthTipForm, HealthTipQueryParams } from "@/types/api";
import { ElMessage, ElMessageBox } from "element-plus";
import WangEditor from "@/components/WangEditor/index.vue";
import ContentEditorDialog from "@/components/WangEditor/ContentEditorDialog.vue";

const queryFormRef = ref();
const dataFormRef = ref();

const loading = ref(false);
const selectIds = ref<number[]>([]);
const total = ref(0);

const queryParams = reactive<HealthTipQueryParams>({
  curPage: 1,
  pageSize: 10,
  keywords: "",
  publishStatus: undefined,
});

// 康养小贴士表格数据
const pageData = ref<HealthTipItem[]>([]);

const dialog = reactive({
  title: "",
  visible: false,
});

const formData = reactive<HealthTipForm>({
  id: undefined,
  summary: "",
  content: "",
  publishStatus: 0,
});

const rules = reactive({
  summary: [{ required: true, message: "请输入简介", trigger: "blur" }],
  content: [{ required: true, message: "请输入内容", trigger: "blur" }],
  publishStatus: [{ required: true, message: "请选择发布状态", trigger: "change" }],
});

// 获取数据
function fetchData() {
  loading.value = true;
  HealthTipAPI.getPage(queryParams)
    .then((res) => {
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

// 打开康养小贴士弹窗
function handleOpenDialog(id?: string) {
  dialog.visible = true;
  if (id) {
    dialog.title = "修改康养小贴士";
    HealthTipAPI.getFormData(id).then((data) => {
      Object.assign(formData, data);
    });
  } else {
    dialog.title = "新增康养小贴士";
    formData.id = undefined;
    formData.summary = "";
    formData.content = "";
    formData.publishStatus = 0;
  }
}

// 康养小贴士表单提交
function handleSubmit() {
  dataFormRef.value.validate((valid: any) => {
    if (valid) {
      loading.value = true;
      const id = formData.id;
      if (id) {
        HealthTipAPI.update(id, formData)
          .then(() => {
            ElMessage.success("修改成功");
            handleCloseDialog();
            handleResetQuery();
          })
          .finally(() => (loading.value = false));
      } else {
        HealthTipAPI.create(formData)
          .then(() => {
            ElMessage.success("新增成功");
            handleCloseDialog();
            handleResetQuery();
          })
          .finally(() => (loading.value = false));
      }
    }
  });
}

// 发布/下架
function handlePublish(id: string, publishStatus: number) {
  const actionText = publishStatus === 1 ? "发布" : "下架";
  ElMessageBox.confirm(`确认${actionText}该小贴士？`, "提示", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
  }).then(() => {
    loading.value = true;
    HealthTipAPI.updatePublishStatus(id, publishStatus)
      .then(() => {
        ElMessage.success(`${actionText}成功`);
        handleResetQuery();
      })
      .finally(() => (loading.value = false));
  });
}

// 重置表单
function resetForm() {
  dataFormRef.value.resetFields();
  dataFormRef.value.clearValidate();
  formData.id = undefined;
}

// 关闭康养小贴士弹窗
function handleCloseDialog() {
  dialog.visible = false;
  resetForm();
}

// 删除康养小贴士
function handleDelete(id: string) {
  ElMessageBox.confirm("确认删除该小贴士?", "警告", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
  }).then(() => {
    loading.value = true;
    HealthTipAPI.deleteByIds(id)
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
