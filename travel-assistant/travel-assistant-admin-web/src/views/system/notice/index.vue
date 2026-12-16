<template>
  <div class="app-container">
    <!-- 搜索区域 -->
    <div class="filter-section">
      <el-form ref="queryFormRef" :model="queryParams" :inline="true">
        <el-form-item label="标题" prop="title">
          <el-input
            v-model.trim="queryParams.title"
            placeholder="请输入通知标题"
            clearable
            @keyup.enter="handleQuery()"
          />
        </el-form-item>

        <el-form-item label="发布状态" prop="publishStatus">
          <el-select
            v-model="queryParams.publishStatus"
            clearable
            placeholder="全部"
            style="width: 100px"
          >
            <el-option :value="0" label="未发布" />
            <el-option :value="1" label="已发布" />
            <el-option :value="-1" label="已撤回" />
          </el-select>
        </el-form-item>

        <el-form-item class="search-buttons">
          <el-button type="primary" icon="search" @click="handleQuery()">搜索</el-button>
          <el-button icon="refresh" @click="handleResetQuery()">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-card shadow="hover" class="table-section">
      <div class="table-section__toolbar">
        <div class="table-section__toolbar--actions">
          <el-button
            v-hasPerm="['sys:notice:create']"
            type="primary"
            icon="plus"
            @click="handleOpenDialog()"
          >
            新增通知
          </el-button>
          <el-button
            v-hasPerm="['sys:notice:delete']"
            type="danger"
            :disabled="selectIds.length === 0"
            icon="delete"
            @click="handleDelete()"
          >
            删除
          </el-button>
        </div>
      </div>

      <el-table
        ref="dataTableRef"
        v-loading="loading"
        :data="pageData"
        border
        highlight-current-row
        class="table-section__content"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="44" align="center" />
        <el-table-column type="index" label="序号" width="56" />
        <el-table-column label="通知标题" prop="title" min-width="180" show-overflow-tooltip />
        <el-table-column align="center" label="发布状态" width="94">
          <template #default="{ row }">
            <el-tag v-if="row.publishStatus == 0" type="info" class="workspace-table-status">
              未发布
            </el-tag>
            <el-tag
              v-else-if="row.publishStatus == 1"
              type="success"
              class="workspace-table-status"
            >
              已发布
            </el-tag>
            <el-tag
              v-else-if="row.publishStatus == -1"
              type="warning"
              class="workspace-table-status"
            >
              已撤回
            </el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column align="center" label="通知类型" width="86" class-name="notice-attribute">
          <template #default="scope">
            <DictTag v-model="scope.row.type" code="notice_type" />
          </template>
        </el-table-column>
        <el-table-column align="center" label="通知等级" width="82" class-name="notice-attribute">
          <template #default="scope">
            <DictTag v-model="scope.row.level" code="notice_level" />
          </template>
        </el-table-column>
        <el-table-column align="center" label="通知对象" prop="targetType" width="84">
          <template #default="{ row }">
            {{ row.targetType == 1 ? "全体" : row.targetType == 2 ? "指定" : "—" }}
          </template>
        </el-table-column>
        <el-table-column
          align="center"
          label="发布人"
          prop="publisherName"
          width="100"
          show-overflow-tooltip
        />
        <el-table-column label="操作时间" width="184">
          <template #default="{ row }">
            <div class="notice-time">
              <div>创建 {{ row.createAt || "—" }}</div>
              <div v-if="row.publishStatus === 1">发布 {{ row.publishTime || "—" }}</div>
              <div v-else-if="row.publishStatus === -1">撤回 {{ row.revokeTime || "—" }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          fixed="right"
          align="right"
          label="操作"
          width="200"
          class-name="workspace-action-column"
        >
          <template #default="scope">
            <el-button type="primary" size="small" link @click="openDetailDialog(scope.row.id)">
              查看
            </el-button>
            <el-button
              v-if="scope.row.publishStatus != 1"
              v-hasPerm="['sys:notice:publish']"
              type="primary"
              size="small"
              link
              @click="handlePublish(scope.row.id)"
            >
              发布
            </el-button>
            <el-button
              v-if="scope.row.publishStatus == 1"
              v-hasPerm="['sys:notice:revoke']"
              type="primary"
              size="small"
              link
              @click="handleRevoke(scope.row.id)"
            >
              撤回
            </el-button>
            <el-button
              v-if="scope.row.publishStatus != 1"
              v-hasPerm="['sys:notice:update']"
              type="primary"
              size="small"
              link
              @click="handleOpenDialog(scope.row.id)"
            >
              编辑
            </el-button>
            <el-button
              v-if="scope.row.publishStatus != 1"
              v-hasPerm="['sys:notice:delete']"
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
        @pagination="fetchData()"
      />
    </el-card>

    <!-- 通知公告表单弹窗 -->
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
        <el-form-item label="通知标题" prop="title">
          <el-input v-model.trim="formData.title" placeholder="请输入通知标题" clearable />
        </el-form-item>

        <el-row :gutter="16">
          <el-col :span="compact ? 24 : 12">
            <el-form-item label="通知类型" prop="type">
              <DictSelect v-model="formData.type" code="notice_type" :style="{ width: '100%' }" />
            </el-form-item>
          </el-col>
          <el-col :span="compact ? 24 : 12">
            <el-form-item label="通知等级" prop="level">
              <DictSelect v-model="formData.level" code="notice_level" :style="{ width: '100%' }" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="通知对象" prop="targetType">
          <el-radio-group v-model="formData.targetType">
            <el-radio :value="1">全体</el-radio>
            <el-radio :value="2">指定</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="formData.targetType == 2" label="指定用户" prop="targetUsers">
          <el-select v-model="formData.targetUsers" multiple search placeholder="请选择指定用户">
            <el-option
              v-for="item in userOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="通知内容" prop="content">
          <WangEditor
            v-model="formData.content"
            collapsible
            height="clamp(180px, 100dvh - 510px, 420px)"
          />
        </el-form-item>
      </el-form>
    </ContentEditorDialog>
    <!-- 通知公告详情 -->
    <el-dialog
      v-model="detailDialog.visible"
      class="workspace-business-dialog"
      :show-close="false"
      width="50%"
      @close="closeDetailDialog"
    >
      <template #header>
        <div class="flex-x-between">
          <span class="el-dialog__title">通知详情</span>
          <div class="dialog-toolbar">
            <el-button circle aria-label="关闭" @click="closeDetailDialog">
              <template #icon>
                <Close />
              </template>
            </el-button>
          </div>
        </div>
      </template>
      <el-descriptions :column="1">
        <el-descriptions-item label="标题：">
          {{ currentNotice.title }}
        </el-descriptions-item>
        <el-descriptions-item label="发布状态：">
          <el-tag v-if="currentNotice.publishStatus == 0" type="info">未发布</el-tag>
          <el-tag v-else-if="currentNotice.publishStatus == 1" type="success">已发布</el-tag>
          <el-tag v-else-if="currentNotice.publishStatus == -1" type="warning">已撤回</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="发布人：">
          {{ currentNotice.publisherName }}
        </el-descriptions-item>
        <el-descriptions-item label="发布时间：">
          {{ currentNotice.publishTime }}
        </el-descriptions-item>
        <el-descriptions-item label="通知内容：">
          <div class="notice-content" v-html="currentNotice.content" />
        </el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
defineOptions({
  name: "Notice",
  inheritAttrs: false,
});

import { ref, reactive } from "vue";
import ContentEditorDialog from "@/components/WangEditor/ContentEditorDialog.vue";
import NoticeAPI from "@/api/system/notice";
import type { NoticeItem, NoticeForm, NoticeQueryParams, NoticeDetail } from "@/types/api";
import UserAPI from "@/api/system/user";

const queryFormRef = ref();
const dataFormRef = ref();

const loading = ref(false);
const selectIds = ref<number[]>([]);
const total = ref(0);

const queryParams = reactive<NoticeQueryParams>({
  curPage: 1,
  pageSize: 10,
});

const userOptions = ref<OptionItem[]>([]);
// 通知公告表格数据
const pageData = ref<NoticeItem[]>([]);

// 弹窗
const dialog = reactive({
  title: "",
  visible: false,
});

// 通知公告表单数据
const formData = reactive<NoticeForm>({
  level: "L", // 默认优先级为 L（低）
  targetType: 1, // 默认目标类型为全部
});

// 通知公告表单校验规则
const rules = reactive({
  title: [{ required: true, message: "请输入通知标题", trigger: "blur" }],
  content: [
    {
      required: true,
      message: "请输入通知内容",
      trigger: "blur",
      validator: (rule: any, value: string, callback: any) => {
        if (!value.replace(/<[^>]+>/g, "").trim()) {
          callback(new Error("请输入通知内容"));
        } else {
          callback();
        }
      },
    },
  ],
  type: [{ required: true, message: "请选择通知类型", trigger: "change" }],
});

const detailDialog = reactive({
  visible: false,
});
const currentNotice = ref<NoticeDetail>({});

// 查询通知公告
function handleQuery() {
  queryParams.curPage = 1;
  fetchData();
}

//发送请求接口
function fetchData() {
  loading.value = true;
  NoticeAPI.getPage(queryParams)
    .then((res) => {
      pageData.value = res.data;
      total.value = res.page?.total ?? 0;
    })
    .finally(() => {
      loading.value = false;
    });
}

// 重置查询
function handleResetQuery() {
  queryFormRef.value!.resetFields();
  queryParams.curPage = 1;
  handleQuery();
}

// 行复选框选中项变化
function handleSelectionChange(selection: any) {
  selectIds.value = selection.map((item: any) => item.id);
}

// 打开通知公告弹窗
function handleOpenDialog(id?: string) {
  UserAPI.getOptions().then((data) => {
    userOptions.value = data;
  });

  dialog.visible = true;
  if (id) {
    dialog.title = "修改通知";
    NoticeAPI.getFormData(id).then((data) => {
      Object.assign(formData, {
        ...data,
        targetUsers: normalizeTargetUsers(
          (data as NoticeForm & { targetUserIds?: unknown }).targetUserIds
        ),
      });
    });
  } else {
    Object.assign(formData, { level: "L", targetType: 1, targetUsers: [] });
    dialog.title = "新增通知";
  }
}

// 发布通知公告
function handlePublish(id: string) {
  NoticeAPI.publish(id).then(() => {
    ElMessage.success("发布成功");
    handleQuery();
  });
}

// 撤回通知公告
function handleRevoke(id: string) {
  NoticeAPI.revoke(id).then(() => {
    ElMessage.success("撤回成功");
    handleQuery();
  });
}

// 通知公告表单提交
function handleSubmit() {
  dataFormRef.value.validate((valid: any) => {
    if (valid) {
      loading.value = true;
      const payload = {
        ...formData,
        targetUserIds: formData.targetType === 2 ? (formData.targetUsers ?? []) : [],
      } as NoticeForm & { targetUserIds: number[] };
      delete (payload as NoticeForm).targetUsers;
      const id = formData.id;
      if (id) {
        NoticeAPI.update(id, payload)
          .then(() => {
            ElMessage.success("修改成功");
            handleCloseDialog();
            handleResetQuery();
          })
          .finally(() => (loading.value = false));
      } else {
        NoticeAPI.create(payload)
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

// 重置表单
function resetForm() {
  dataFormRef.value.resetFields();
  dataFormRef.value.clearValidate();
  formData.id = undefined;
  formData.targetType = 1;
  formData.targetUsers = [];
  formData.content = "";
}

function normalizeTargetUsers(value?: unknown) {
  if (!value) {
    return [];
  }
  if (Array.isArray(value)) {
    return value;
  }
  if (typeof value === "string") {
    try {
      const parsed = JSON.parse(value);
      return Array.isArray(parsed) ? parsed : value.split(",").filter(Boolean);
    } catch {
      return value.split(",").filter(Boolean);
    }
  }
  return [];
}

// 关闭通知公告弹窗
function handleCloseDialog() {
  dialog.visible = false;
  resetForm();
}

// 删除通知公告
function handleDelete(id?: number) {
  const deleteIds = [id || selectIds.value].join(",");
  if (!deleteIds) {
    ElMessage.warning("请勾选删除项");
    return;
  }

  ElMessageBox.confirm("确认删除已选中的数据项吗？", "警告", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
  }).then(
    () => {
      loading.value = true;
      NoticeAPI.deleteByIds(deleteIds)
        .then(() => {
          ElMessage.success("删除成功");
          handleResetQuery();
        })
        .finally(() => (loading.value = false));
    },
    () => {
      ElMessage.info("已取消删除");
    }
  );
}

// 关闭通知详情弹窗
const closeDetailDialog = () => {
  detailDialog.visible = false;
};

// 打开通知详情弹窗
const openDetailDialog = async (id: string) => {
  const noticeDetail = await NoticeAPI.getDetail(id);
  currentNotice.value = noticeDetail;
  detailDialog.visible = true;
};

onMounted(() => {
  handleQuery();
});
</script>

<style scoped lang="scss">
.table-section__content :deep(.notice-attribute .el-tag) {
  display: contents;
  font-size: inherit;
  color: inherit;
}

.notice-time {
  font-size: var(--workspace-type-secondary);
  line-height: 18px;
}
</style>
