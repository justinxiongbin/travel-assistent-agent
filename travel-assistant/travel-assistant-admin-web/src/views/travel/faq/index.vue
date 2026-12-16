<template>
  <div v-if="canList" class="app-container">
    <div class="filter-section">
      <el-form :model="queryParams" inline @submit.prevent="handleQuery">
        <el-form-item label="问法" prop="keywords">
          <el-input
            v-model.trim="queryParams.keywords"
            placeholder="标准问题或相似问法"
            clearable
          />
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <TravelCategory v-model.trim="queryParams.category" :rows="pageData" />
        </el-form-item>
        <el-form-item label="索引" prop="indexState">
          <el-select
            v-model="queryParams.indexState"
            style="width: 132px"
            placeholder="全部阶段"
            clearable
          >
            <el-option
              v-for="(state, value) in indexStates"
              :key="value"
              :label="state"
              :value="value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select
            v-model="queryParams.status"
            style="width: 120px"
            placeholder="全部状态"
            clearable
          >
            <el-option label="启用" :value="0" />
            <el-option label="停用" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item class="search-buttons">
          <el-button
            v-hasPerm="['travel:faq:list']"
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
            v-hasPerm="['travel:faq:create']"
            type="primary"
            icon="plus"
            :disabled="saving"
            @click="handleOpenDialog()"
          >
            新增问答
          </el-button>
          <el-button icon="refresh" :disabled="loading || saving" @click="fetchData">
            刷新进度
          </el-button>
          <el-button
            v-if="hasPerm('travel:search-test:list') && $router.hasRoute('TravelSearchTest')"
            icon="search"
            @click="$router.push({ name: 'TravelSearchTest', query: { mode: 'FAQ' } })"
          >
            检索测试
          </el-button>
          <el-text type="info" size="small">
            标准问题和相似问法自动建立索引，服务未配置时保持待处理。
          </el-text>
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
        <el-table-column type="expand" width="46">
          <template #default="{ row }">
            <el-descriptions :column="1" border>
              <el-descriptions-item label="标准问题">{{ row.question }}</el-descriptions-item>
              <el-descriptions-item label="标准答案">
                <div class="faq-content">{{ row.answer }}</div>
              </el-descriptions-item>
              <el-descriptions-item label="相似问法">
                <div v-for="(variant, index) in row.variants" :key="index">
                  {{ Number(index) + 1 }}. {{ variant }}
                </div>
                <span v-if="!row.variants?.length">暂无相似问法</span>
              </el-descriptions-item>
              <el-descriptions-item label="向量同步">
                <TravelIndexCheck
                  :id="row.id"
                  mode="FAQ"
                  :revision="row.indexRevision"
                  :state="row.indexState"
                />
              </el-descriptions-item>
            </el-descriptions>
          </template>
        </el-table-column>
        <el-table-column prop="category" label="分类" min-width="105" show-overflow-tooltip />
        <el-table-column prop="question" label="标准问题" min-width="210" show-overflow-tooltip />
        <el-table-column prop="answer" label="标准答案" min-width="180" show-overflow-tooltip />
        <el-table-column label="问法总数" width="100" align="center">
          <template #default="{ row }">{{ (row.variants?.length ?? 0) + 1 }} 条</template>
        </el-table-column>
        <el-table-column prop="indexState" label="索引阶段" width="146">
          <template #default="{ row }">
            <el-tag
              :type="row.indexState === 3 ? 'danger' : row.indexState === 2 ? 'success' : 'info'"
            >
              {{ indexStates[row.indexState] }} · 第 {{ row.indexRevision }} 批
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          prop="failureReason"
          label="失败原因"
          min-width="130"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ row.failureReason || "—" }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="84" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'">
              {{ row.status === 0 ? "启用" : "停用" }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="updateAt" label="更新时间" width="180" />
        <el-table-column
          fixed="right"
          align="right"
          label="操作"
          width="270"
          class-name="workspace-action-column"
        >
          <template #default="{ row }">
            <el-button
              v-hasPerm="['travel:faq:update']"
              type="primary"
              size="small"
              link
              :disabled="saving"
              @click="handleOpenDialog(row.id)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPerm="['travel:faq:status']"
              type="primary"
              size="small"
              link
              :disabled="saving"
              @click="changeRow(row.id, 'status', row.question)"
            >
              {{ row.status === 0 ? "停用" : "启用" }}
            </el-button>
            <el-button
              v-hasPerm="['travel:faq:reindex']"
              type="primary"
              size="small"
              link
              :disabled="saving"
              @click="reindex(row.id, row.question)"
            >
              重建索引
            </el-button>
            <el-button
              v-hasPerm="['travel:faq:delete']"
              type="danger"
              size="small"
              link
              :disabled="saving"
              @click="changeRow(row.id, 'delete', row.question)"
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
      :title="editing ? '编辑标准问答' : '新增标准问答'"
      width="min(660px,94vw)"
      destroy-on-close
      :close-on-click-modal="false"
      :show-close="!saving"
      :close-on-press-escape="!saving"
    >
      <el-form
        ref="dataFormRef"
        :model="formData"
        :rules="rules"
        label-width="94px"
        @submit.prevent
      >
        <el-form-item label="分类" prop="category">
          <TravelCategory v-model.trim="formData.category" :rows="pageData" />
        </el-form-item>
        <el-form-item label="标准问题" prop="question">
          <el-input
            v-model.trim="formData.question"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="输入用户常问的问题"
          />
        </el-form-item>
        <el-form-item label="标准答案" prop="answer">
          <el-input
            v-model.trim="formData.answer"
            type="textarea"
            :rows="5"
            placeholder="命中时将直接展示该答案"
          />
        </el-form-item>
        <el-form-item label="相似问法" prop="variants">
          <el-input
            v-model="variantLines"
            type="textarea"
            :rows="4"
            placeholder="每行一条问法，每条最多 500 个字符"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="saveFaq">确定</el-button>
        <el-button :disabled="saving" @click="visible = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
  <el-empty v-else description="未获得标准问答查看权限" />
</template>

<script setup lang="ts">
import { computed } from "vue";
import { ElMessage, ElMessageBox, type FormRules } from "element-plus";
import { hasPerm } from "@/utils/auth";
import TravelFaqAPI from "@/api/travel/faq";
import type { TravelFaqForm, TravelFaqItem } from "@/types/api";
import { useTravelCatalog } from "../useTravelCatalog";
import TravelCategory from "../components/TravelCategory.vue";
import TravelIndexCheck from "../components/TravelIndexCheck.vue";
import { useTravelIndexRefresh } from "../useTravelIndexRefresh";

defineOptions({ name: "TravelFaq", inheritAttrs: false });
const indexStates = ["待处理", "处理中", "就绪", "失败"];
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
  refreshData,
  handleQuery,
  handleResetQuery,
  handleOpenDialog,
  handleSubmit,
  changeRow,
} = useTravelCatalog(
  TravelFaqAPI,
  "travel:faq",
  (row?: TravelFaqItem): TravelFaqForm => ({
    category: row?.category ?? "",
    question: row?.question ?? "",
    answer: row?.answer ?? "",
    variants: [...(row?.variants ?? [])],
  })
);

useTravelIndexRefresh(
  () =>
    canList.value &&
    !loading.value &&
    !saving.value &&
    !visible.value &&
    pageData.value.some((row) => row.indexState < 2 && row.status === 0),
  refreshData
);

const variantLines = computed({
  get: () => formData.value.variants.join("\n"),
  set: (text: string) => {
    formData.value.variants = text.split(/\r?\n/);
  },
});
const rules: FormRules<TravelFaqForm> = {
  category: [{ required: true, message: "请输入分类", trigger: "blur" }],
  question: [{ required: true, message: "请输入标准问题", trigger: "blur" }],
  answer: [
    { required: true, message: "请输入标准答案", trigger: "blur" },
    {
      validator: (_rule, value, callback) =>
        callback(
          new TextEncoder().encode(value).length > 65535
            ? new Error("答案超过 65535 字节，请精简")
            : undefined
        ),
      trigger: "blur",
    },
  ],
  variants: [
    {
      validator: (_rule, values: string[], callback) =>
        callback(
          values.some((v) => v.trim().length > 500)
            ? new Error("单条相似问法不能超过 500 个字符")
            : undefined
        ),
      trigger: "blur",
    },
  ],
};

function saveFaq() {
  const normalized = formData.value.variants
    .map((v) => v.trim())
    .filter((v) => v && v !== formData.value.question);
  formData.value.variants = [...new Set(normalized)];
  return handleSubmit();
}

async function reindex(id: string, question: string) {
  if (!canList.value || saving.value || !hasPerm("travel:faq:reindex")) return;
  const ok = await ElMessageBox.confirm(
    `确认重建“${question}”及其相似问法的索引？新批次将进入待处理状态。`,
    "重建索引",
    {
      confirmButtonText: "确认重建",
      cancelButtonText: "取消",
      type: "warning",
    }
  ).catch(() => false);
  if (!ok || saving.value || !canList.value || !hasPerm("travel:faq:reindex")) return;
  saving.value = true;
  try {
    await TravelFaqAPI.reindex(id);
    ElMessage.success("已提交重建请求，索引待处理");
    await fetchData();
  } finally {
    saving.value = false;
  }
}
</script>

<style scoped>
.faq-content {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
</style>
