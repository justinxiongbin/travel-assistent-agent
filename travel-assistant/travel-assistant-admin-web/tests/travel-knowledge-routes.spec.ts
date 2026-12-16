import { createPinia, setActivePinia } from "pinia";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { createMemoryHistory, createRouter } from "vue-router";
import MenuAPI from "@/api/system/menu";
import { usePermissionStore } from "@/store/modules/permission";
import type { RouteItem } from "@/types/api/menu";

vi.mock("@/api/system/menu", () => ({ default: { getRoutes: vi.fn() } }));
vi.mock("@/router", () => ({ constantRoutes: [], default: { removeRoute: vi.fn() } }));
vi.mock("@/store", () => ({ store: undefined }));

function page(path: string, name: string, title: string): RouteItem {
  return { path, name, meta: { title }, component: `travel/${path}/index`, children: [] };
}

const base = page("knowledge-base", "TravelKnowledgeBase", "知识库管理");
const document = page("document", "TravelDocument", "攻略文档");
const faq = page("faq", "TravelFaq", "常见问答");

async function routes(children: RouteItem[]) {
  vi.mocked(MenuAPI.getRoutes).mockResolvedValue([
    { path: "/travel", component: "Layout", children },
  ]);
  const [root] = await usePermissionStore().generateRoutes();
  return root.children ?? [];
}

describe("合并知识库管理和攻略文档的动态路由", () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  it.each([
    { label: "升级前两个菜单", menus: [base, document] },
    { label: "仅有原攻略文档菜单", menus: [document] },
    { label: "升级后的菜单", menus: [base] },
  ])("$label：只显示知识库管理，旧书签保留筛选条件", async ({ menus }) => {
    const children = await routes([faq, ...menus]);
    const visible = children.filter((item) => !item.meta?.hidden);
    expect(visible.map((item) => item.name)).toEqual(["TravelFaq", "TravelKnowledgeBase"]);
    expect(visible[1]).toMatchObject({ path: "knowledge-base", meta: { title: "知识库管理" } });
    expect(visible[1].component).toBeTypeOf("function");
    // 替代懒加载的视图，保留实际生成的重定向规则。
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        {
          path: "/travel",
          component: {},
          children: children.map((item) => (item.component ? { ...item, component: {} } : item)),
        },
      ],
    });
    await router.push("/travel/document?knowledgeBaseId=23&indexState=5#chunks");
    expect(router.currentRoute.value.fullPath).toBe(
      "/travel/knowledge-base?knowledgeBaseId=23&indexState=5#chunks"
    );
  });

  it("无任一页面授权时，不添加知识库入口或旧址重定向", async () => {
    expect((await routes([faq])).map((item) => item.path)).toEqual(["faq"]);
  });

  it("自定义页面占用旧址时不覆盖其路由", async () => {
    const custom = { ...document, name: "CustomDocument", component: "custom/documents" };
    expect((await routes([base, custom])).map((item) => item.name)).toEqual([
      "TravelKnowledgeBase",
      "CustomDocument",
    ]);
  });
});
