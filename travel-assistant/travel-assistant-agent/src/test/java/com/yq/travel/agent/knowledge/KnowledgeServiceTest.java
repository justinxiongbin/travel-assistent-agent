package com.yq.travel.agent.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.yq.travel.agent.config.AgentModelConfiguration;
import com.yq.travel.agent.planning.HarnessRunner;
import com.yq.travel.dao.visitor.TravelEvidenceDAO;
import com.yq.travel.entity.dto.visitor.Evidence;
import com.yq.travel.framework.exception.VisitorException;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AgentScope 对话、Spring AI 向量均通过回环 HTTP 验证；使用内存库，不加载项目密钥和真实资料。 */
class KnowledgeServiceTest {

    private final ObjectMapper json = new ObjectMapper();

    private final List<String> calls = Collections.synchronizedList(new ArrayList<>());

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();

    private HttpServer server;

    private SqlSession session;

    private volatile boolean remoteFaq;

    private volatile boolean chatError;

    private volatile String embeddingRequest;

    private volatile String chatRequest;

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:traveler_search;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
        Configuration config = new Configuration(new Environment("test", new JdbcTransactionFactory(), db));
        String mapper = "mybatis/mapper/visitor/travel-evidence-mapper.xml";
        try (InputStream in = Resources.getResourceAsStream(mapper)) {
            new XMLMapperBuilder(in, config, mapper, config.getSqlFragments()).parse();
        }
        session = new SqlSessionFactoryBuilder().build(config).openSession(true);
        try (Statement stmt = session.getConnection().createStatement()) {
            stmt.execute("""
                    create table travel_faq(id bigint, question varchar, answer varchar, index_revision int,
                        is_delete int, status int, index_state int);
                    create table travel_faq_variant(id bigint,faq_id bigint,question varchar);
                    insert into travel_faq values(1,'参观要预约吗？','查看官方公告',3,0,0,2);
                    insert into travel_faq_variant values(6,1,'如何预约？');
                    create table sys_district(id bigint,short_name varchar,level int);
                    insert into sys_district values (10,'长沙',2),(11,'成都',2);
                    create table travel_knowledge_base(id bigint,district_id bigint,status int,is_delete int);
                    insert into travel_knowledge_base values(5,10,0,0);
                    create table travel_document(id bigint,knowledge_base_id bigint,index_revision int,
                        file_name varchar,source varchar,status int,is_delete int,index_state int);
                    insert into travel_document values(8,5,4,'拍照指南.md','馆方说明',0,0,4);
                    create table travel_document_chunk(id bigint,document_id bigint,index_revision int,content varchar,source_locator varchar);
                    insert into travel_document_chunk values(9,8,4,'拍摄时{不要开闪光灯}','第2段');
                    """);
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::serve);
        server.start();
    }

    private KnowledgeService start(boolean enableModels) {
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        MockEnvironment env = new MockEnvironment();
        if (enableModels) {
            env.setProperty("TRAVEL_ASSISTANT_AI_MODEL", "openai");
            env.setProperty("TRAVEL_ASSISTANT_AI_BASE_URL", base + "/chat-provider/v1");
            env.setProperty("TRAVEL_ASSISTANT_AI_CHAT_MODEL", "chat-model");
            env.setProperty("TRAVEL_ASSISTANT_AI_API_KEY", "test-chat-key");
            env.setProperty("TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER", "openai");
            env.setProperty("TRAVEL_ASSISTANT_AI_EMBEDDING_BASE_URL", base + "/embedding-provider/v1");
            env.setProperty("TRAVEL_ASSISTANT_AI_EMBEDDING_API_KEY", "test-embedding-key");
            env.setProperty("TRAVEL_ASSISTANT_AI_EMBEDDING_MODEL", "embedding-model");
            env.setProperty("TRAVEL_ASSISTANT_AI_EMBEDDING_DIMENSIONS", "2");
            env.setProperty("TRAVEL_ASSISTANT_QDRANT_ENABLED", "true");
            env.setProperty("TRAVEL_ASSISTANT_QDRANT_VECTOR_SIZE", "2");
            env.setProperty("TRAVEL_ASSISTANT_QDRANT_URL", base);
        }
        context.setEnvironment(env);
        context.registerBean(TravelEvidenceDAO.class, () -> session.getMapper(TravelEvidenceDAO.class));
        context.register(AgentModelConfiguration.class, TravelVectorSearch.class,
                KnowledgeService.class, HarnessRunner.class);
        context.refresh();
        return context.getBean(KnowledgeService.class);
    }

    private void serve(HttpExchange request) throws IOException {
        String path = request.getRequestURI().getPath();
        calls.add(path);
        String raw = new String(request.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String authorization = request.getRequestHeaders().getFirst("Authorization");
        JsonNode submitted = json.readTree(raw);
        int status = 200;
        String body;
        switch (path) {
            case "/embedding-provider/v1/embeddings" -> {
                embeddingRequest = raw;
                if (!"Bearer test-embedding-key".equals(authorization) || submitted.path("dimensions").asInt() != 2
                        || !"embedding-model".equals(submitted.path("model").asText())) {
                    status = 400;
                }
                body = """
                        {"object":"list","data":[{"object":"embedding","index":0,"embedding":[0.1,0.2]}],
                            "model":"embedding-model","usage":{"prompt_tokens":2,"total_tokens":2}}
                        """;
            }
            case "/collections/travel_faq/points/query" -> {
                if (submitted.path("query").size() != 2) {
                    status = 400;
                }
                body = """
                        {"status":"ok","result":{"points":[
                            {"score":0.99,"payload":{"faq_id":1,"variant_id":6,"index_revision":2}},
                            {"score":0.98,"payload":{"faq_id":1,"variant_id":17,"index_revision":3}},
                            {"score":%s,"payload":{"faq_id":1,"variant_id":6,"index_revision":3,"text":"伪造文本"}}
                        ]}}
                        """.formatted(remoteFaq ? "0.89" : "0.45");
            }
            case "/collections/travel_document_chunk/points/query" -> body = """
                    {"status":"ok","result":{"points":[{"score":0.72,"payload":
                        {"chunk_id":9,"document_id":8,"index_revision":4,"text":"伪造文本"}}]}}
                    """;
            case "/chat-provider/v1/chat/completions" -> {
                chatRequest = raw;
                if (!"Bearer test-chat-key".equals(authorization)
                        || !"chat-model".equals(submitted.path("model").asText())) {
                    status = 400;
                } else if (chatError) {
                    status = 503;
                }
                body = """
                        {"object":"chat.completion","id":"chatcmpl-abc","created":1677652288,"model":"chat-model",
                        "choices":[{"index":0,"message":{"role":"assistant","content":"请关闭闪光灯。"},"finish_reason":"stop"}],
                        "usage":{"prompt_tokens":5,"completion_tokens":4,"total_tokens":9}}
                        """;
            }
            default -> {
                status = 404;
                body = "{}";
            }
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        request.getResponseHeaders().set("Content-Type", "application/json");
        request.sendResponseHeaders(status, bytes.length);
        request.getResponseBody().write(bytes);
        request.close();
    }

    @AfterEach
    void close() {
        if (server != null) {
            server.stop(0);
        }
        if (session != null) {
            session.close();
        }
        context.close();
    }

    @Test
    void exactUsesNoModel() {
        KnowledgeService service = start(false);
        assertEquals("查看官方公告", service.exact("如何预约？").text());
        assertNull(service.exact("不知道的问题"));
        assertNull(service.retrieve("室内景点", "成都"));
        assertTrue(calls.isEmpty());
    }

    @Test
    void guidesRequireMatchingDistrictAndDoNotReuseAnotherCityFaq() throws Exception {
        KnowledgeService service = start(true);
        remoteFaq = true;
        assertNull(service.retrieve("如何预约？", "成都"));
        try (Statement stmt = session.getConnection().createStatement()) {
            stmt.execute("update travel_knowledge_base set district_id=11 where id=5");
        }
        session.clearCache();
        assertNotNull(service.retrieve("拍摄规则", "成都市"));
        assertNull(service.retrieve("拍摄规则", "长沙市"));
    }

    @Test
    void exactAndIndexedFaqBypassGenerationAndRejectStaleVariants() {
        KnowledgeService service = start(true);
        assertTrue(service.exact("参观要预约吗？").faq());
        assertTrue(calls.isEmpty());
        remoteFaq = true;
        Evidence hit = service.retrieve("预约", null);
        assertEquals("查看官方公告", hit.text());
        assertTrue(hit.faq());
        assertEquals(2, calls.size());
        assertNull(chatRequest);
    }

    @Test
    void agentScopeGeneratesOnlyFromVerifiedEvidence() throws Exception {
        KnowledgeService service = start(true);
        Evidence hit = service.retrieve("湖南美术馆 拍照 闪光灯", "长沙");
        assertFalse(hit.faq());
        assertTrue(hit.source().contains("拍照指南.md · 第2段 · 馆方说明"));
        assertEquals("拍摄时{不要开闪光灯}", hit.text());
        assertTrue(embeddingRequest.contains("湖南美术馆 拍照 闪光灯"));
        HarnessRunner model = context.getBean(HarnessRunner.class);
        assertEquals("请关闭闪光灯。", model.run("只引用攻略", Map.of("guide", hit.text()), List.of(), null));
        JsonNode request = json.readTree(chatRequest);
        assertFalse(request.hasNonNull("tools"));
        assertFalse(request.path("stream").asBoolean());
        assertEquals(2, request.path("messages").size());
        assertEquals("system", request.at("/messages/0/role").asText());
        assertEquals("user", request.at("/messages/1/role").asText());
        assertTrue(chatRequest.contains("拍摄时{不要开闪光灯}"));
        assertFalse(chatRequest.contains("伪造文本"));
        try (Statement stmt = session.getConnection().createStatement()) {
            stmt.execute("update travel_knowledge_base set status=1 where id=5");
        }
        session.clearCache();
        assertNull(service.retrieve("湖南美术馆拍照", "长沙"));
        assertEquals(1, calls.stream().filter(path -> path.endsWith("completions")).count());
    }

    @Test
    void blankChatKeyDoesNotBlockStartupOrCallProvider() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("TRAVEL_ASSISTANT_AI_MODEL", "openai")
                .withProperty("TRAVEL_ASSISTANT_AI_BASE_URL", "http://127.0.0.1:" + server.getAddress().getPort())
                .withProperty("TRAVEL_ASSISTANT_AI_CHAT_MODEL", "chat-model")
                .withProperty("TRAVEL_ASSISTANT_AI_API_KEY", " ");
        context.setEnvironment(environment);
        context.register(AgentModelConfiguration.class, HarnessRunner.class);
        context.refresh();
        HarnessRunner model = context.getBean(HarnessRunner.class);
        VisitorException exception = assertThrows(VisitorException.class,
                () -> model.run("问题", Map.of("question", "是否开放"), List.of(), null));
        assertEquals(503, exception.status());
        assertTrue(calls.isEmpty());
    }

    record Sample(int index) {
    }

    @Test
    void invalidStructuredReplyGetsOnlyOneCorrection() throws Exception {
        start(true);
        HarnessRunner model = context.getBean(HarnessRunner.class);
        VisitorException exception = assertThrows(VisitorException.class,
                () -> model.structured("只输出 JSON", Map.of("question", "是否开放"), Sample.class, value -> value));
        assertEquals(502, exception.status());
        assertEquals(2, calls.size());
        JsonNode request = json.readTree(chatRequest);
        assertFalse(request.path("stream").asBoolean());
        assertEquals("json_schema", request.at("/response_format/type").asText());
        assertTrue(request.at("/messages/0/content").asText().contains("刚才的数据格式"));
    }

    @Test
    void providerFailureDoesNotRetryOrProduceAFakeReply() {
        start(true);
        chatError = true;
        HarnessRunner model = context.getBean(HarnessRunner.class);
        VisitorException exception = assertThrows(VisitorException.class,
                () -> model.run("问题", Map.of("question", "是否开放"), List.of(), null));
        assertEquals(503, exception.status());
        assertEquals(1, calls.size());
    }

}
