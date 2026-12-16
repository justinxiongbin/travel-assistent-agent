import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { enableAutoUnmount, flushPromises, mount } from "@vue/test-utils";
import ElementPlus, { ElMessageBox } from "element-plus";
import SearchPage from "@/views/travel/search-test/index.vue";
import IndexCheck from "@/views/travel/components/TravelIndexCheck.vue";
import Source from "@/views/travel/components/TravelSource.vue";

// 仅以隔离的返回值测试页面交互，任何未声明的请求均不访问网络。
const { request, perms, route } = vi.hoisted(() => ({
  request: vi.fn(),
  perms: new Set<string>(),
  route: { query: {} as Record<string, string> },
}));
vi.mock("@/utils/request", () => ({ default: request }));
vi.mock("@/utils/auth", () => ({ hasPerm: (name: string) => perms.has(name) }));
vi.mock("vue-router", async (original) => ({
  ...(await original<typeof import("vue-router")>()),
  useRoute: () => route,
}));

const prefix = "/api/v1/admin/travel-search-test";
const ready = { enabled: true, ready: true, embeddingReady: true, collections: [] };
const global = { plugins: [ElementPlus] };
enableAutoUnmount(afterEach);
beforeEach(() => {
  request.mockReset().mockRejectedValue(new Error("Unexpected request"));
  perms.clear();
  perms.add("travel:search-test:list");
  route.query = {};
});
afterEach(() => vi.restoreAllMocks());

describe("旅游检索测试", () => {
  it("无查看权限时不预检、不暴露初始化和导入", async () => {
    perms.clear();
    const view = mount(SearchPage, { global });
    await flushPromises();
    expect(view.text()).toContain("未获得检索测试查看权限");
    expect(request).not.toHaveBeenCalled();
  });

  it("向量服务未就绪时不能提交检索", async () => {
    perms.add("travel:faq:list");
    request.mockResolvedValueOnce({ ...ready, ready: false });
    const view = mount(SearchPage, { global });
    await flushPromises();
    expect(view.text()).toContain("请先检查 Embedding");
    await view.get('input[placeholder^="输入游客问题"]').setValue("长沙");
    await view.get("form").trigger("submit");
    await flushPromises();
    expect(request).toHaveBeenCalledTimes(1);
  });

  it("问答不提交空白问题，低分候选不冒充命中", async () => {
    perms.add("travel:faq:list");
    request.mockResolvedValueOnce(ready).mockResolvedValueOnce({
      matched: false,
      elapsedMs: 4,
      threshold: 0.8,
      hits: [{ id: "1", title: "A", text: "B", score: 0.5, matchedQuestion: "C" }],
    });
    const view = mount(SearchPage, { global });
    await flushPromises();
    await view.get("form").trigger("submit");
    expect(request).toHaveBeenCalledTimes(1);
    await view.get('input[placeholder^="输入游客问题"]').setValue(" A ");
    await view.get("form").trigger("submit");
    await flushPromises();
    expect(request).toHaveBeenLastCalledWith(
      expect.objectContaining({
        url: prefix + "/query",
        data: { mode: "FAQ", question: "A", topK: 5 },
      })
    );
    expect(view.text()).toContain("未达阈值");
    expect(view.text()).toContain("匹配问法：C");
  });

  it("攻略深链接按授权知识库查询并展示出处", async () => {
    perms.add("travel:document:list");
    perms.add("travel:knowledge-base:list");
    route.query = { mode: "DOCUMENT", knowledgeBaseId: "12" };
    request
      .mockResolvedValueOnce({ data: [{ id: "12", status: 0, name: "A" }], page: { total: 1 } })
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce(ready)
      .mockResolvedValueOnce({
        matched: true,
        elapsedMs: 4,
        hits: [{ id: "1", title: "A", text: "B", source: "C", locator: "D" }],
      });
    const view = mount(SearchPage, { global });
    await flushPromises();
    await view.get('input[placeholder^="输入游客问题"]').setValue("A");
    await view.get("form").trigger("submit");
    await flushPromises();
    expect(request).toHaveBeenLastCalledWith(
      expect.objectContaining({
        url: prefix + "/query",
        data: { mode: "DOCUMENT", question: "A", knowledgeBaseId: "12", topK: 5 },
      })
    );
    expect(view.text()).toContain("位置：D");
  });

  it("四项资源缺任一新增权限不展示导入，初始化需单独确认", async () => {
    for (const name of ["faq", "knowledge-base", "document", "sensitive-word"]) {
      perms.add("travel:" + name + ":list");
      if (name !== "sensitive-word") perms.add("travel:" + name + ":create");
    }
    perms.add("travel:search-test:initialize");
    request.mockResolvedValueOnce({ ...ready, ready: false }).mockResolvedValueOnce(ready);
    const confirm = vi.spyOn(ElMessageBox, "confirm").mockResolvedValue("confirm");
    const view = mount(SearchPage, { global });
    await flushPromises();
    expect(view.text()).not.toContain("导入旅游资料");
    await view
      .findAll("button")
      .find((button) => button.text() === "初始化集合")!
      .trigger("click");
    await flushPromises();
    expect(confirm).toHaveBeenCalled();
    expect(request).toHaveBeenLastCalledWith({ url: prefix + "/initialize", method: "post" });
  });

  it("集合未就绪也可导入，取消不写入，确认后展示实际新增和跳过数", async () => {
    for (const name of ["faq", "knowledge-base", "document", "sensitive-word"]) {
      perms.add("travel:" + name + ":list");
      perms.add("travel:" + name + ":create");
    }
    request
      .mockResolvedValueOnce({ ...ready, enabled: false, ready: false })
      .mockResolvedValueOnce({ inserted: 1, skipped: 2, message: "OK" });
    const confirm = vi
      .spyOn(ElMessageBox, "confirm")
      .mockRejectedValueOnce("cancel")
      .mockResolvedValue("confirm");
    const view = mount(SearchPage, { global });
    await flushPromises();
    expect(view.text()).not.toContain("初始化集合");
    const button = view.findAll("button").find((item) => item.text() === "导入旅游资料")!;
    await button.trigger("click");
    await flushPromises();
    expect(confirm.mock.calls[0][0]).toContain("公开问法与攻略");
    expect(confirm.mock.calls[0][0]).toContain("49 条主记录");
    expect(confirm.mock.calls[0][0]).toContain("知识库 6 个、攻略文档 21 篇");
    expect(confirm.mock.calls[0][0]).toContain("计数不含相似问法和文档片段");
    expect(request).toHaveBeenCalledTimes(1);
    await button.trigger("click");
    await flushPromises();
    expect(request).toHaveBeenLastCalledWith({
      url: prefix + "/import",
      method: "post",
      timeout: 300000,
    });
    expect(view.text()).toContain("主记录：新增 1 条，跳过 2 条");
  });

  it("核对向量仅由用户触发，按业务查看权限，跨批次不展示旧计数", async () => {
    perms.clear();
    perms.add("travel:faq:list");
    request.mockResolvedValueOnce({ revision: 2, expected: 3, actual: 3 });
    const view = mount(IndexCheck, {
      global,
      props: { mode: "FAQ", id: "7", revision: 1, state: 2 },
    });
    expect(request).not.toHaveBeenCalled();
    await view.get("button").trigger("click");
    await flushPromises();
    expect(request).toHaveBeenCalledWith({
      url: prefix + "/index",
      method: "get",
      params: { mode: "FAQ", id: "7" },
    });
    expect(view.text()).toContain("批次已更新");
    expect(view.text()).not.toContain("实有");
  });

  it("资料来源只激活无凭据的 HTTP(S) 地址", async () => {
    const view = mount(Source, { props: { source: "javascript:void(0)" } });
    expect(view.find("a").exists()).toBe(false);
    await view.setProps({ source: "https://a:b@example.org" });
    expect(view.find("a").exists()).toBe(false);
    await view.setProps({ source: "https://example.org/page" });
    expect(view.get("a").attributes("rel")).toBe("noopener noreferrer");
  });
});
