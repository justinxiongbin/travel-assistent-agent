<!-- 行政区域管理 -->
<template>
  <div class="app-container">
    <!-- 搜索区域 -->
    <div class="filter-section">
      <el-form :model="queryParams" :inline="true" @submit.prevent="handleQuery">
        <el-form-item label="关键字" prop="keywords">
          <el-input
            v-model.trim="queryParams.keywords"
            placeholder="请输入关键字(名称/简称/合并名称/拼音)"
            clearable
          />
        </el-form-item>
        <el-form-item label="上级区域">
          <ProvinceCitySelect
            :key="selectorVersion"
            v-model:province-id="provinceId"
            v-model="cityId"
            :provinces="provinces"
            filter
          />
        </el-form-item>
        <el-form-item label="层级" prop="level">
          <el-select
            v-model="queryParams.level"
            :disabled="!!provinceId"
            placeholder="请选择层级"
            clearable
            style="width: 140px"
          >
            <el-option label="省级" :value="1" />
            <el-option label="地级" :value="2" />
            <el-option label="区县级" :value="3" />
          </el-select>
        </el-form-item>

        <el-form-item class="search-buttons">
          <el-button type="primary" icon="search" :loading="loading" native-type="submit">
            搜索
          </el-button>
          <el-button icon="refresh" @click="handleResetQuery()">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-card shadow="hover" class="table-section">
      <div class="table-section__toolbar">
        <div class="table-section__toolbar--actions">
          <el-button
            v-hasPerm="['sys:district:create']"
            type="primary"
            icon="plus"
            @click="handleOpenDialog()"
          >
            新增
          </el-button>
          <el-button
            v-hasPerm="['sys:district:delete']"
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
        :key="tableVersion"
        v-loading="loading"
        :data="districtList"
        row-key="id"
        lazy
        :load="loadTreeChildren"
        :tree-props="{ children: 'children', hasChildren: 'hasChildren' }"
        class="table-section__content"
        border
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="55" align="center" />
        <el-table-column prop="name" label="区域名称" min-width="200" />
        <el-table-column prop="id" label="区划代码" width="120" />
        <el-table-column prop="level" label="层级" width="100" align="center">
          <template #default="scope">
            <el-tag v-if="scope.row.level === 1" type="success">省级</el-tag>
            <el-tag v-else-if="scope.row.level === 2" type="primary">地级</el-tag>
            <el-tag v-else-if="scope.row.level === 3" type="warning">区县级</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="mergerName" label="合并名称" min-width="200" />
        <el-table-column prop="shortName" label="简称" width="120" />
        <el-table-column prop="pinyin" label="拼音" width="150" />
        <el-table-column prop="sort" label="排序" width="80" align="center" />

        <el-table-column
          fixed="right"
          align="right"
          label="操作"
          width="200"
          class-name="workspace-action-column"
        >
          <template #default="scope">
            <el-button
              v-if="scope.row.level < 3"
              v-hasPerm="['sys:district:create']"
              type="primary"
              link
              size="small"
              @click.stop="handleOpenDialog(scope.row)"
            >
              新增
            </el-button>
            <el-button
              v-hasPerm="['sys:district:update']"
              type="primary"
              link
              size="small"
              @click.stop="handleOpenDialog(scope.row, true)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPerm="['sys:district:delete']"
              type="danger"
              link
              size="small"
              @click.stop="handleDelete(scope.row.id)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        v-if="total > 0"
        v-model:page="queryParams.curPage"
        v-model:limit="queryParams.pageSize"
        :total="total"
        @pagination="fetchData()"
      />
    </el-card>

    <!-- 行政区域表单弹窗 -->
    <el-dialog
      v-model="dialog.visible"
      :title="dialog.title"
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form ref="dataFormRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item label="上级区域" prop="parentId">
          <el-input :model-value="dialog.parentLabel" disabled />
        </el-form-item>
        <el-form-item label="区域名称" prop="name">
          <el-input v-model.trim="formData.name" placeholder="请输入区域名称" :maxlength="100" />
        </el-form-item>
        <el-form-item label="行政编码" prop="id">
          <el-input
            v-model.number="formData.id"
            placeholder="请输入行政编码"
            :maxlength="20"
            :disabled="!!dialog.editingId"
          />
        </el-form-item>
        <el-form-item label="层级" prop="level">
          <el-select v-model="formData.level" placeholder="请选择层级" disabled style="width: 100%">
            <el-option label="省级" :value="1" />
            <el-option label="地级" :value="2" />
            <el-option label="区县级" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="合并名称" prop="mergerName">
          <el-input
            v-model.trim="formData.mergerName"
            placeholder="请输入合并名称"
            :maxlength="200"
          />
        </el-form-item>
        <el-form-item label="简称" prop="shortName">
          <el-input v-model.trim="formData.shortName" placeholder="请输入简称" :maxlength="50" />
        </el-form-item>
        <el-form-item label="拼音" prop="pinyin">
          <el-input v-model.trim="formData.pinyin" placeholder="请输入拼音" :maxlength="100" />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number
            v-model="formData.sort"
            controls-position="right"
            style="width: 100px"
            :min="0"
            :max="9999"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" :loading="btnLoading" @click="handleSubmit">确定</el-button>
          <el-button @click="handleCloseDialog">取消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
defineOptions({
  name: "District",
  inheritAttrs: false,
});

import DistrictAPI from "@/api/system/district";
import ProvinceCitySelect from "@/components/ProvinceCitySelect/index.vue";
import Pagination from "@/components/Pagination/index.vue";
import type { DistrictItem, DistrictForm, DistrictQueryParams } from "@/types/api";
import type { FormInstance, FormRules } from "element-plus";

const dataFormRef = ref<FormInstance>();
const loading = ref(false);
const btnLoading = ref(false);
const selectIds = ref<string[]>([]);
const provinceId = ref<string>();
const cityId = ref<string>();
const provinces = ref<DistrictItem[]>([]);
const selectorVersion = ref(0);
const queryParams = reactive<DistrictQueryParams>({ curPage: 1, pageSize: 10, keywords: "" });
const total = ref(0);

type DistrictNode = DistrictItem & { hasChildren: boolean };
const districtList = ref<DistrictNode[]>([]);
const tableVersion = ref(0);
const parentLabels = new Map<number, string>();
let tableRequest = 0;

// 选省查询该省的地级单位，选市查询该市的区县。未限定上级时可跨区域按层级检索。
watch([provinceId, cityId], ([province, city]) => {
  queryParams.level = province ? (city ? 3 : 2) : undefined;
});

const dialog = reactive({
  title: "",
  visible: false,
  editingId: undefined as number | undefined,
  parentLabel: "",
});
const formData = ref<DistrictForm>({});
const rules: FormRules = {
  name: [{ required: true, message: "区域名称不能为空", trigger: "blur" }],
  id: [
    {
      required: true,
      pattern: /^[1-9]\d{0,14}$/,
      message: "请输入有效的行政编码",
      trigger: "blur",
    },
  ],
  level: [{ required: true, message: "层级不能为空", trigger: "change" }],
};

function toNodes(rows: DistrictItem[], lazy = true): DistrictNode[] {
  return rows.map((item) => {
    const id = Number(item.id);
    parentLabels.set(id, item.mergerName || item.name || String(id));
    return { ...item, id, children: undefined, hasChildren: lazy && Number(item.level) < 3 };
  });
}

async function fetchData(refresh = false) {
  const request = ++tableRequest;
  loading.value = true;
  try {
    if (refresh || !provinces.value.length) {
      const roots = await DistrictAPI.getList({ parentId: 0, level: 1 });
      if (request !== tableRequest) return;
      parentLabels.clear();
      provinces.value = roots;
    }
    const parentId = Number(cityId.value || provinceId.value || 0);
    const keywords = queryParams.keywords?.trim();
    let rows: DistrictItem[];
    let count = 0;
    // 无搜索条件时只取当前层；跨区划的层级查询与关键字查询走服务端分页。
    const paged = Boolean(keywords || (!parentId && queryParams.level));
    if (paged) {
      const result = await DistrictAPI.getPage({
        ...queryParams,
        keywords,
        parentId: parentId || undefined,
      });
      rows = result.data;
      count = result.page?.total ?? rows.length;
    } else {
      rows = parentId ? await DistrictAPI.getList({ parentId }) : provinces.value;
    }
    if (request !== tableRequest) return;
    total.value = count;
    districtList.value = toNodes(rows, !paged);
    selectIds.value = [];
    tableVersion.value++;
  } finally {
    if (request === tableRequest) loading.value = false;
  }
}

function handleQuery() {
  queryParams.curPage = 1;
  return fetchData();
}

function handleResetQuery(refresh = false) {
  queryParams.curPage = 1;
  queryParams.keywords = "";
  queryParams.level = undefined;
  provinceId.value = undefined;
  cityId.value = undefined;
  return fetchData(refresh);
}

function handleSelectionChange(selection: DistrictItem[]) {
  selectIds.value = selection.map((item) => String(item.id));
}

async function loadTreeChildren(
  row: DistrictNode,
  _treeNode: unknown,
  resolve: (data: DistrictNode[]) => void
) {
  const version = tableVersion.value;
  try {
    const rows = await DistrictAPI.getList({ parentId: Number(row.id) });
    resolve(version === tableVersion.value ? toNodes(rows) : []);
  } catch {
    resolve([]);
  }
}

// 顶部新增省级，行内新增其下一级；编辑时上级和层级保持只读，不再加载全国区划树。
let openRequest = 0;
async function handleOpenDialog(row?: DistrictItem, editing = false) {
  const request = ++openRequest;
  if (!editing && row && Number(row.level) >= 3) return;
  const editingId = editing ? Number(row?.id) : undefined;
  const form = editingId
    ? await DistrictAPI.getFormData(String(editingId))
    : { parentId: Number(row?.id || 0), level: Number(row?.level || 0) + 1, sort: 0 };
  const parentId = Number(form.parentId || 0);
  let parentLabel = "顶级区域";
  if (parentId) {
    const cached = parentLabels.get(parentId);
    if (cached) {
      parentLabel = cached;
    } else {
      const parent = await DistrictAPI.getFormData(String(parentId));
      parentLabel = parent.mergerName || parent.name || String(parentId);
    }
  }
  if (request !== openRequest) return;
  formData.value = { ...form, parentId };
  dialog.title = editingId ? "修改行政区域" : "新增行政区域";
  dialog.editingId = editingId;
  dialog.parentLabel = parentLabel;
  dialog.visible = true;
  nextTick(() => dataFormRef.value?.clearValidate());
}

async function handleSubmit() {
  if (btnLoading.value || !(await dataFormRef.value?.validate().catch(() => false))) return;
  btnLoading.value = true;
  try {
    if (dialog.editingId) {
      await DistrictAPI.update(String(dialog.editingId), formData.value);
      ElMessage.success("修改成功");
    } else {
      await DistrictAPI.create(formData.value);
      ElMessage.success("新增成功");
    }
    handleCloseDialog();
    selectorVersion.value++;
    await fetchData(true);
  } finally {
    btnLoading.value = false;
  }
}

function handleDelete(districtId?: number): void {
  const ids = districtId ? [String(districtId)] : selectIds.value;
  if (!ids || ids.length === 0) {
    ElMessage.warning("请勾选删除项");
    return;
  }

  ElMessageBox.confirm("确认删除已选中的数据项?", "警告", {
    confirmButtonText: "确定",
    cancelButtonText: "取消",
    type: "warning",
  }).then(
    () => {
      loading.value = true;
      DistrictAPI.deleteByIds(ids)
        .then(() => {
          ElMessage.success("删除成功");
          return handleResetQuery(true);
        })
        .finally(() => (loading.value = false));
    },
    () => {
      ElMessage.info("已取消删除");
    }
  );
}

function handleCloseDialog() {
  dialog.visible = false;
}

onMounted(() => fetchData());
</script>
