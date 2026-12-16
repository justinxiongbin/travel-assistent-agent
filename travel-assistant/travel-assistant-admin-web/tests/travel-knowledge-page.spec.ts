import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { enableAutoUnmount, flushPromises, mount, type VueWrapper } from "@vue/test-utils";
import ElementPlus, { ElOption, ElSelect } from "element-plus";
import KnowledgeBase from "@/views/travel/knowledge-base/index.vue";

const { request, perms, route, push } = vi.hoisted(() => ({
  request: vi.fn(),
  perms: new Set<string>(),
  route: { query: {} as Record<string, string> },
  push: vi.fn(),
}));
vi.mock("@/utils/request", () => ({ default: request }));
vi.mock("@/utils/auth", () => ({ hasPerm: (name: string) => perms.has(name) }));
vi.mock("vue-router", async (original) => ({
  ...(await original<typeof import("vue-router")>()),
  useRoute: () => route,
  useRouter: () => ({ hasRoute: () => true, push }),
}));

const knowledge = "/api/v1/admin/travel-knowledge-bases";
const documents = "/api/v1/admin/travel-documents";
const assignment = documents + "/123/knowledge-base";
const guide = { id: "123", fileName: "路线.md", knowledgeBaseId: "23", status: 0, indexState: 4 };
let showGuide = false;
const city = { provinceId: "430000", districtId: "430100" };
const bases = [
  { ...city, id: "23", name: "景点攻略", status: 0, failedCount: 1, documentCount: 4 },
  { ...city, id: "24", name: "行程攻略", status: 0, failedCount: 0, documentCount: 4 },
  { ...city, id: "25", name: "交通攻略", status: 1, failedCount: 0, documentCount: 4 },
];

enableAutoUnmount(afterEach);
beforeEach(() => {
  showGuide = false;
  push.mockReset();
  route.query = {};
  perms.clear();
  perms.add("travel:knowledge-base:list").add("travel:document:list");
  request.mockReset().mockImplementation(async ({ url, params, method }) => {
    if (url === "/api/v1/districts/list") return [];
    if (url === knowledge) {
      const data = bases.filter((base) => !params.id || params.id === base.id);
      return { data, page: { total: data.length } };
    }
    if (url === knowledge + "/23/form") return bases[0];
    if (url === assignment) {
      showGuide = false;
      return;
    }
    if (url === documents && showGuide) return { data: [guide], page: { total: 1 } };
    if (url === documents) return method === "post" ? "99" : { data: [], page: { total: 0 } };
    throw new Error("Unexpected request: " + url);
  });
});

async function openPage() {
  const view = mount(KnowledgeBase, {
    attachTo: document.body,
    global: {
      plugins: [ElementPlus],
      stubs: { Pagination: true },
      directives: { hasPerm: () => undefined },
    },
  });
  await flushPromises();
  return view;
}
const calls = (url: string) => request.mock.calls.map(([req]) => req).filter((r) => r.url === url);
const lastQuery = () => calls(documents).at(-1).params;
const button = (view: VueWrapper, label: string, scope = ".documents") =>
  view.findAll(scope + " button").find((btn) => btn.text().includes(label))!;
async function click(view: VueWrapper, label: string, scope?: string) {
  await button(view, label, scope).trigger("click");
  await flushPromises();
}

describe("知识库目录与攻略文档联动", () => {
  it("缺少知识库编辑权时不显示调整归属", async () => {
    perms.add("travel:document:reindex");
    showGuide = true;
    const view = await openPage();
    expect(view.text()).toContain("路线.md");
    expect(view.text()).not.toContain("调整归属");
  });

  it.each([true, false])(
    "仅选同城已启用的其他类型并提交原归属，刷新计数和文档（全部文档=%s）",
    async (all) => {
      perms.add("travel:knowledge-base:update").add("travel:document:reindex");
      showGuide = true;
      const view = await openPage();
      if (all) await click(view, "全部文档", ".directory");
      await click(view, "调整归属");
      expect(calls(knowledge + "/23/form")).toHaveLength(all ? 1 : 0);
      expect(calls(knowledge).at(-1).params.districtId).toBe(city.districtId);
      const select = view.get(".el-dialog").getComponent(ElSelect);
      const options = select.findAllComponents(ElOption);
      expect(options).toHaveLength(6);
      expect(options.filter((o) => !o.props("disabled")).map((o) => o.props("value"))).toEqual([
        "24",
      ]);
      expect(button(view, "确认调整").attributes("disabled")).toBeDefined();
      select.vm.$emit("update:modelValue", "24");
      await flushPromises();
      await click(view, "确认调整");
      expect(calls(assignment)).toEqual([
        {
          url: assignment,
          method: "put",
          data: { originalKnowledgeBaseId: "23", knowledgeBaseId: "24" },
        },
      ]);
      expect(calls(knowledge)).toHaveLength(3);
      expect(lastQuery().knowledgeBaseId).toBe(all ? undefined : "23");
      expect(view.find(".file-name").exists()).toBe(false);
    }
  );

  it("默认只查首库，切库后搜索和重置保留选中项，全部文档才清空归属条件", async () => {
    const view = await openPage();
    expect(calls(documents)).toHaveLength(1);
    expect(lastQuery().knowledgeBaseId).toBe("23");
    await click(view, "行程攻略", ".directory");
    expect(lastQuery()).toMatchObject({ knowledgeBaseId: "24", curPage: 1 });
    await view.get('input[placeholder="输入文件名"]').setValue("岳麓山");
    await view.get(".documents form").trigger("submit");
    await flushPromises();
    expect(lastQuery()).toMatchObject({ knowledgeBaseId: "24", keywords: "岳麓山" });
    await click(view, "重置");
    expect(lastQuery().keywords).toBeUndefined();
    expect(lastQuery().knowledgeBaseId).toBe("24");
    await click(view, "全部文档", ".directory");
    expect(lastQuery().knowledgeBaseId).toBeUndefined();
  });

  it("失败数按当前库筛选，文档总数恢复全部阶段", async () => {
    const view = await openPage();
    await click(view, "失败");
    expect(lastQuery()).toMatchObject({ knowledgeBaseId: "23", indexState: 5 });
    await click(view, "文档总数");
    expect(lastQuery().indexState).toBeUndefined();
    expect(lastQuery().knowledgeBaseId).toBe("23");
  });

  it("只读目录不调用文档接口", async () => {
    perms.delete("travel:document:list");
    const view = await openPage();
    expect(view.text()).toContain("未获得攻略文档查看权限");
    expect(button(view, "失败").attributes("disabled")).toBeDefined();
    expect(calls(documents)).toHaveLength(0);
  });

  it("仅可查看文档时忽略书签库编号，不加载目录或省市", async () => {
    perms.delete("travel:knowledge-base:list");
    route.query = { knowledgeBaseId: "24" };
    const view = await openPage();
    expect(view.find(".directory").exists()).toBe(false);
    expect(request).toHaveBeenCalledTimes(1);
    expect(lastQuery().knowledgeBaseId).toBeUndefined();
  });

  it("旧书签定位失败文档，停用库禁止上传和检索", async () => {
    perms.add("travel:document:create").add("travel:search-test:list");
    route.query = { knowledgeBaseId: "25", indexState: "5" };
    const view = await openPage();
    expect(calls(knowledge)[0].params.id).toBe("25");
    expect(lastQuery()).toMatchObject({ knowledgeBaseId: "25", indexState: 5 });
    expect(button(view, "上传文档").attributes("disabled")).toBeDefined();
    expect(button(view, "检索测试").attributes("disabled")).toBeDefined();
  });

  it("检索和上传均带入选中库，上传后刷新目录计数及该库文档", async () => {
    perms.add("travel:document:create").add("travel:search-test:list");
    const view = await openPage();
    await click(view, "行程攻略", ".directory");
    await click(view, "检索测试");
    expect(push).toHaveBeenCalledWith({
      name: "TravelSearchTest",
      query: { mode: "DOCUMENT", knowledgeBaseId: "24", ...city },
    });
    await click(view, "上传文档");
    expect(view.get<HTMLInputElement>(".el-dialog input[readonly]").element.value).toBe("行程攻略");
    const input = view.get('.el-dialog input[type="file"]');
    Object.defineProperty(input.element, "files", { value: [new File(["岳麓山"], "攻略.md")] });
    await input.trigger("change");
    await flushPromises();
    await click(view, "上传", ".el-dialog__footer");
    expect(
      calls(documents)
        .find((req) => req.method === "post")
        ?.data.get("knowledgeBaseId")
    ).toBe("24");
    expect(calls(knowledge)).toHaveLength(2);
    expect(lastQuery().knowledgeBaseId).toBe("24");
  });
});
