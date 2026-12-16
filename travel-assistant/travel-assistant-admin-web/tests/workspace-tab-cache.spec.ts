import { createPinia, setActivePinia } from "pinia";
import { defineComponent, h, nextTick, ref } from "vue";
import { createMemoryHistory, createRouter, useRoute } from "vue-router";
import { enableAutoUnmount, flushPromises, mount } from "@vue/test-utils";
import { afterEach, describe, expect, it, vi } from "vitest";
import LayoutMain from "@/layouts/components/LayoutMain.vue";
import LayoutTagsView from "@/layouts/components/LayoutTagsView.vue";
import Redirect from "@/views/redirect/index.vue";
import MenuAPI from "@/api/system/menu";
import { usePermissionStore } from "@/store/modules/permission";
import { useTagsViewStore } from "@/store/modules/tags-view";

vi.mock("@/api/system/menu", () => ({ default: { getRoutes: vi.fn() } }));
vi.mock("@/store", async () => ({
  useTagsViewStore: (await import("@/store/modules/tags-view")).useTagsViewStore,
  useSettingsStore: () => ({ showTagsView: true }),
  usePermissionStore: () => ({ routes: [] }),
  useAppStore: () => ({ device: "desktop" }),
}));
vi.mock("@/lang/utils", () => ({ translateRouteTitle: (title: string) => title }));
vi.mock("vue-i18n", () => ({ useI18n: () => ({ t: (key: string) => key }) }));
vi.mock("@/styles/variables.module.scss", () => ({ default: {} }));
enableAutoUnmount(afterEach);

const first = "/travel/faq?mode=FAQ#list";

async function workspace() {
  const pinia = createPinia();
  setActivePinia(pinia);
  vi.mocked(MenuAPI.getRoutes).mockResolvedValue([
    {
      path: "/travel",
      component: "Layout",
      children: [
        { path: "faq", component: "travel/faq/index", meta: { title: "A" }, children: [] },
        {
          path: "trip",
          component: "travel/trip/index",
          meta: { title: "B", keepAlive: true },
          children: [],
        },
        {
          path: "user",
          component: "travel/user/index",
          meta: { title: "C", keepAlive: false },
          children: [],
        },
      ],
    },
  ]);
  const [root] = await usePermissionStore().generateRoutes();
  const loads = vi.fn();
  // 真实的菜单转换、页签、路由和缓存容器，只将业务页换成共享组件模拟输入和首查。
  const Page = defineComponent({
    setup() {
      loads(useRoute().fullPath);
      const draft = ref("");
      return () =>
        h("input", {
          value: draft.value,
          onInput: (event: Event) => (draft.value = (event.target as HTMLInputElement).value),
        });
    },
  });
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      ...root.children!.map((item) => ({
        path: root.path + "/" + item.path,
        meta: item.meta,
        component: Page,
      })),
      { path: "/redirect/:path(.*)", component: Redirect },
    ],
  });
  await router.push(first);
  const view = mount(
    { render: () => h("div", [h(LayoutTagsView), h(LayoutMain)]) },
    {
      global: {
        plugins: [pinia, router],
        stubs: {
          ElScrollbar: { template: "<div><slot /></div>" },
          ElBacktop: true,
          teleport: true,
        },
      },
    }
  );
  await flushPromises();
  const go = async (path: string) => {
    await router.push(path);
    await flushPromises();
  };
  const tab = async (title: string) => {
    await view.get(`.workspace-tab__open[title="${title}"]`).trigger("click");
    await flushPromises();
  };
  const input = () => view.get("input");
  return { go, tab, input, view, loads, router, tags: useTagsViewStore(pinia) };
}

describe("后台页签缓存", () => {
  it("未配置和已开启的页面保留各自输入、滚动位置及完整地址，切回不重新加载", async () => {
    const { go, tab, input, view, router, loads } = await workspace();
    const main = view.get(".app-main").element;
    await input().setValue("未提交的条件");
    main.scrollTop = 113;
    await go("/travel/trip");
    expect(main.scrollTop).toBe(0);
    await input().setValue("另一个条件");
    main.scrollTop = 31;
    await tab("A");
    expect(router.currentRoute.value.fullPath).toBe(first);
    expect(input().element.value).toBe("未提交的条件");
    expect(main.scrollTop).toBe(113);
    await tab("B");
    expect(input().element.value).toBe("另一个条件");
    expect(main.scrollTop).toBe(31);
    expect(loads).toHaveBeenCalledTimes(2);
  });

  it("刷新和关闭重开只重建目标页，不能串用同一路径的历史查询", async () => {
    const { go, tab, input, view, tags, router, loads } = await workspace();
    await input().setValue("旧参数草稿");
    await go("/travel/faq?mode=new");
    expect(input().element.value).toBe("");
    expect(tags.cachedViews).toEqual(["/travel/faq?mode=new"]);
    expect(tags.visitedViews).toHaveLength(1);
    await go("/travel/trip");
    await input().setValue("保留");
    await tab("A");
    await view.get(".is-current .workspace-tab__close").trigger("click");
    await flushPromises();
    expect(tags.cachedViews).toEqual(["/travel/trip"]);
    await go(first);
    expect(input().element.value).toBe("");
    await input().setValue("待刷新");
    await view.get(".is-current .workspace-tab__more").trigger("click");
    await view.get(".contextmenu button").trigger("click");
    await flushPromises();
    expect(router.currentRoute.value.fullPath).toBe(first);
    expect(input().element.value).toBe("");
    await tab("B");
    expect(input().element.value).toBe("保留");
    expect(loads).toHaveBeenCalledTimes(5);
  });

  it("明确关闭的菜单不缓存，退出会话时清掉旧页面", async () => {
    const { go, tab, input, tags } = await workspace();
    await input().setValue("旧会话");
    await go("/travel/user");
    await input().setValue("不保留");
    await tab("A");
    await tab("C");
    expect(input().element.value).toBe("");
    expect(tags.cachedViews).toEqual([first]);
    await tags.delAllViews();
    await nextTick();
    await go(first);
    expect(input().element.value).toBe("");
  });
});
