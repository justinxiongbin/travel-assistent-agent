<template>
  <div v-if="canList" class="app-container">
    <div class="filter-section">
      <el-form :model="queryParams" inline @submit.prevent="handleQuery">
        <el-form-item label="会话编号" prop="id">
          <el-input
            v-model.trim="queryParams.id"
            placeholder="请输入会话编号"
            inputmode="numeric"
            maxlength="19"
            clearable
          />
        </el-form-item>
        <el-form-item prop="faqMissOnly">
          <el-checkbox v-model="queryParams.faqMissOnly">只看有 FAQ 未命中的会话</el-checkbox>
        </el-form-item>
        <el-form-item prop="failureOnly">
          <el-checkbox v-model="queryParams.failureOnly">只看有回复失败的会话</el-checkbox>
        </el-form-item>
        <el-form-item class="search-buttons">
          <el-button
            v-hasPerm="['travel:conversation:list']"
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
        <el-table-column prop="id" label="会话编号" min-width="160" />
        <el-table-column prop="hasTrip" label="关联行程" min-width="100" align="center">
          <template #default="{ row }">{{ row.hasTrip ? "已关联" : "未关联" }}</template>
        </el-table-column>
        <el-table-column prop="questionCount" label="游客提问数" min-width="110" align="right" />
        <el-table-column prop="replyCount" label="助手消息数" min-width="110" align="right" />
        <el-table-column prop="stoppedCount" label="已停止数" min-width="95" align="right" />
        <el-table-column prop="failureCount" label="回复失败数" min-width="110" align="right">
          <template #default="{ row }">
            <el-tag v-if="row.failureCount > 0" type="danger">{{ row.failureCount }}</el-tag>
            <span v-else>0</span>
          </template>
        </el-table-column>
        <el-table-column label="FAQ 匹配情况" align="center">
          <el-table-column prop="faqHitCount" label="命中" min-width="90" align="right" />
          <el-table-column prop="faqMissCount" label="未命中" min-width="100" align="right">
            <template #default="{ row }">
              <el-tag v-if="row.faqMissCount > 0" type="warning">{{ row.faqMissCount }}</el-tag>
              <span v-else>0</span>
            </template>
          </el-table-column>
          <el-table-column label="未参与匹配" min-width="110" align="right">
            <template #default="{ row }">
              {{ row.questionCount - row.faqHitCount - row.faqMissCount }}
            </template>
          </el-table-column>
        </el-table-column>
        <el-table-column prop="updateAt" label="更新时间" min-width="180" />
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
  <el-empty v-else description="未获得会话查看权限" />
</template>

<script setup lang="ts">
import TravelConversationAPI from "@/api/travel/conversation";
import { useTravelOverview } from "../useTravelOverview";

defineOptions({ name: "TravelConversation", inheritAttrs: false });

const { canList, queryParams, pageData, total, loading, fetchData, handleQuery, handleResetQuery } =
  useTravelOverview(TravelConversationAPI.getPage, "travel:conversation:list");
</script>
