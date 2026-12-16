<template>
  <div v-if="canList" class="app-container">
    <div class="filter-section">
      <el-form :model="queryParams" inline @submit.prevent="handleQuery">
        <el-form-item label="游客编号" prop="id">
          <el-input
            v-model.trim="queryParams.id"
            placeholder="请输入游客编号"
            inputmode="numeric"
            maxlength="19"
            clearable
          />
        </el-form-item>
        <el-form-item label="账号状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部状态" clearable>
            <el-option label="启用" :value="0" />
            <el-option label="停用" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item class="search-buttons">
          <el-button
            v-hasPerm="['travel:user:list']"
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
      <el-table
        v-loading="loading"
        :data="pageData"
        row-key="id"
        class="table-section__content"
        border
        highlight-current-row
      >
        <el-table-column prop="id" label="游客编号" min-width="160" />
        <el-table-column prop="avatar" label="头像" width="80" align="center">
          <template #default="{ row }">
            <el-avatar v-if="row.avatar" :src="`data:image/jpeg;base64,${row.avatar}`" :size="36">
              —
            </el-avatar>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="用户名" min-width="150" show-overflow-tooltip />
        <el-table-column prop="nickname" label="昵称" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.nickname || "—" }}</template>
        </el-table-column>
        <el-table-column prop="passwordSet" label="密码状态" width="100" align="center">
          <template #default="{ row }">{{ row.passwordSet ? "已设置" : "未设置" }}</template>
        </el-table-column>
        <el-table-column prop="status" label="账号状态" min-width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'">
              {{ row.status === 0 ? "启用" : "停用" }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createAt" label="注册时间" min-width="180" />
        <el-table-column prop="updateAt" label="更新时间" min-width="180" />
        <el-table-column
          v-if="canChangeStatus"
          fixed="right"
          align="right"
          label="操作"
          width="100"
          class-name="workspace-action-column"
        >
          <template #default="{ row }">
            <el-button
              v-hasPerm="['travel:user:status']"
              :type="row.status === 0 ? 'danger' : 'primary'"
              size="small"
              link
              :disabled="saving || loading"
              @click="changeStatus(row.id, row.status)"
            >
              {{ row.status === 0 ? "停用" : "启用" }}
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
  </div>
  <el-empty v-else description="未获得游客查看权限" />
</template>

<script setup lang="ts">
import { computed, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { hasPerm } from "@/utils/auth";
import type { TravelUserItem } from "@/types/api/travel-user";
import TravelUserAPI from "@/api/travel/user";
import { useTravelOverview } from "../useTravelOverview";

defineOptions({ name: "TravelUser", inheritAttrs: false });

const { canList, queryParams, pageData, total, loading, fetchData, handleQuery, handleResetQuery } =
  useTravelOverview(TravelUserAPI.getPage, "travel:user:list");

const canChangeStatus = computed(() => hasPerm("travel:user:status"));
const saving = ref(false);

async function changeStatus(id: string, currentStatus: TravelUserItem["status"]) {
  if (saving.value || !canList.value || !canChangeStatus.value) return;
  const status = currentStatus === 0 ? 1 : 0;
  const action = status === 1 ? "停用" : "启用";
  const notice =
    status === 1
      ? "该账号已登录的设备将无法继续访问，再次启用后需要重新登录。"
      : "该账号可以重新登录，原有行程、对话和偏好不变。";
  const confirmed = await ElMessageBox.confirm(
    `确认${action}游客账号 ${id}？${notice}`,
    "操作确认",
    {
      confirmButtonText: action,
      cancelButtonText: "取消",
      type: "warning",
    }
  ).catch(() => false);
  if (!confirmed || saving.value || !canList.value || !canChangeStatus.value) return;
  saving.value = true;
  try {
    await TravelUserAPI.updateStatus(id, status);
    ElMessage.success(`已${action}游客账号`);
  } catch {
    // 请求拦截器负责错误提示。即便账号已删除或状态已变化，也重新读取服务端状态。
  } finally {
    await fetchData();
    saving.value = false;
  }
}
</script>
