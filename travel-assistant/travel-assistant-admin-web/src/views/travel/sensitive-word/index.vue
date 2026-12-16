<template>
  <div v-if="canList" class="app-container">
    <div class="filter-section">
      <el-form :model="queryParams" inline @submit.prevent="handleQuery">
        <el-form-item label="敏感词" prop="word">
          <el-input
            v-model.trim="queryParams.word"
            placeholder="输入完整敏感词"
            maxlength="100"
            clearable
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select
            v-model="queryParams.status"
            placeholder="全部状态"
            clearable
            style="width: 120px"
          >
            <el-option label="启用" :value="0" />
            <el-option label="停用" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item class="search-buttons">
          <el-button
            v-hasPerm="['travel:sensitive-word:list']"
            type="primary"
            icon="search"
            native-type="submit"
          >
            搜索
          </el-button>
          <el-button icon="refresh" @click="handleResetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-card shadow="hover" class="table-section">
      <div class="table-section__toolbar">
        <div class="table-section__toolbar--actions">
          <el-button
            v-hasPerm="['travel:sensitive-word:create']"
            type="primary"
            icon="plus"
            :disabled="saving"
            @click="handleOpenDialog()"
          >
            新增敏感词
          </el-button>
        </div>
      </div>
      <el-table
        v-loading="loading"
        :data="pageData"
        row-key="id"
        class="table-section__content"
        border
        highlight-current-row
      >
        <el-table-column prop="id" label="ID" min-width="110" show-overflow-tooltip />
        <el-table-column prop="word" label="敏感词" min-width="200" show-overflow-tooltip />
        <el-table-column prop="remark" label="备注" min-width="220" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'">
              {{ row.status === 0 ? "启用" : "停用" }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createAt" label="创建时间" width="180" />
        <el-table-column prop="updateAt" label="更新时间" width="180" />
        <el-table-column
          fixed="right"
          align="right"
          label="操作"
          width="190"
          class-name="workspace-action-column"
        >
          <template #default="{ row }">
            <el-button
              v-hasPerm="['travel:sensitive-word:update']"
              type="primary"
              size="small"
              link
              :disabled="saving"
              @click="handleOpenDialog(row.id)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPerm="['travel:sensitive-word:status']"
              type="primary"
              size="small"
              link
              :disabled="saving"
              @click="changeRow(row.id, 'status', row.word)"
            >
              {{ row.status === 0 ? "停用" : "启用" }}
            </el-button>
            <el-button
              v-hasPerm="['travel:sensitive-word:delete']"
              type="danger"
              size="small"
              link
              :disabled="saving"
              @click="changeRow(row.id, 'delete', row.word)"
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

    <el-dialog
      v-model="visible"
      :title="editing ? '编辑敏感词' : '新增敏感词'"
      width="min(560px, 94vw)"
      destroy-on-close
      :close-on-click-modal="false"
      :show-close="!saving"
      :close-on-press-escape="!saving"
    >
      <el-form
        ref="dataFormRef"
        :model="formData"
        :rules="rules"
        label-width="100px"
        @submit.prevent
      >
        <el-form-item label="敏感词" prop="word">
          <el-input
            v-model.trim="formData.word"
            placeholder="请输入敏感词"
            maxlength="100"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input
            v-model.trim="formData.remark"
            type="textarea"
            :rows="3"
            placeholder="选填"
            maxlength="255"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="handleSubmit">确定</el-button>
        <el-button :disabled="saving" @click="visible = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
  <el-empty v-else description="未获得敏感词查看权限" />
</template>

<script setup lang="ts">
import type { FormRules } from "element-plus";
import TravelSensitiveWordAPI from "@/api/travel/sensitive-word";
import type { TravelSensitiveWordForm, TravelSensitiveWordItem } from "@/types/api";
import { useTravelCatalog } from "../useTravelCatalog";

defineOptions({ name: "TravelSensitiveWord", inheritAttrs: false });

const {
  canList,
  queryParams,
  pageData,
  total,
  loading,
  saving,
  visible,
  editing,
  dataFormRef,
  formData,
  fetchData,
  handleQuery,
  handleResetQuery,
  handleOpenDialog,
  handleSubmit,
  changeRow,
} = useTravelCatalog(
  TravelSensitiveWordAPI,
  "travel:sensitive-word",
  (row?: TravelSensitiveWordItem): TravelSensitiveWordForm => ({
    word: row?.word ?? "",
    remark: row?.remark ?? "",
  })
);

const rules: FormRules<TravelSensitiveWordForm> = {
  word: [
    { required: true, whitespace: true, message: "请输入敏感词", trigger: "blur" },
    { max: 100, message: "敏感词不能超过100个字符", trigger: "blur" },
  ],
  remark: [{ max: 255, message: "备注不能超过255个字符", trigger: "blur" }],
};
</script>
