<template>
  <div class="auth-view">
    <div class="auth-view__ambient" aria-hidden="true"></div>
    <header class="auth-view__header">
      <div class="auth-brand">
        <WorkspaceBrandMark />
        <span class="auth-brand__name">{{ appConfig.title }}</span>
        <span v-if="tenantEnabled" class="auth-brand__badge">{{ t("login.tenantBadge") }}</span>
      </div>

      <div class="auth-view__toolbar">
        <el-tooltip :content="t('login.themeToggle')" placement="bottom">
          <div class="toolbar-item">
            <ThemeSwitch />
          </div>
        </el-tooltip>
        <el-tooltip :content="t('login.languageToggle')" placement="bottom">
          <div class="toolbar-item">
            <LangSelect size="text-18px" />
          </div>
        </el-tooltip>
      </div>
    </header>

    <section class="auth-feature" aria-labelledby="auth-workspace-title">
      <h1 id="auth-workspace-title">{{ t("login.welcome") }}</h1>
      <p class="auth-feature__description">{{ t("login.workspaceLead") }}</p>
    </section>

    <main class="auth-panel">
      <div class="auth-panel__surface">
        <transition name="fade-slide" mode="out-in">
          <component :is="formComponents[component]" v-model="component" />
        </transition>
      </div>

      <footer v-if="appConfig.copyright || appConfig.icp" class="auth-panel__footer">
        <span v-if="appConfig.copyright">{{ appConfig.copyright }}</span>
        <a
          v-if="appConfig.icp"
          href="https://beian.miit.gov.cn/"
          target="_blank"
          rel="noopener noreferrer"
        >
          {{ appConfig.icp }}
        </a>
      </footer>
    </main>
  </div>
</template>

<script setup lang="ts">
import WorkspaceBrandMark from "@/components/WorkspaceBrandMark/index.vue";
import { appConfig } from "@/settings";
import ThemeSwitch from "@/components/ThemeSwitch/index.vue";

type LayoutMap = "login" | "register" | "resetPwd";

const { t } = useI18n();
const component = ref<LayoutMap>("login");

const tenantEnabled = appConfig.tenantEnabled;

const formComponents = {
  login: defineAsyncComponent(() => import("./components/Login.vue")),
  register: defineAsyncComponent(() => import("./components/Register.vue")),
  resetPwd: defineAsyncComponent(() => import("./components/ResetPwd.vue")),
};
</script>

<style lang="scss" scoped>
@use "@/views/login/workspace-auth";
</style>
