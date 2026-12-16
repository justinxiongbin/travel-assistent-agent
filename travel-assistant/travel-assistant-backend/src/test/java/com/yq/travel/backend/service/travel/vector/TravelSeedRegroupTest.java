package com.yq.travel.backend.service.travel.vector;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.yq.travel.backend.config.property.QdrantProperties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

class TravelSeedRegroupTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void protectsManagedDataAndResumesAfterFailedPayloadUpdateWithoutReembedding(boolean threeTopics) throws Exception {
        var json = new ObjectMapper();
        var files = new HashMap<String, byte[]>();
        var labels = new ConcurrentHashMap<Long, Long>();
        var writes = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/collections/travel_document_chunk/points/", exchange -> {
            try (exchange) {
                var body = json.readTree(exchange.getRequestBody());
                Map<String, Long> filter = new HashMap<>();
                for (var condition : body.required("filter").required("must")) {
                    filter.put(condition.required("key").asText(), condition.required("match").required("value").asLong());
                }
                if (filter.size() != 4 || filter.get("district_id") != 430100L || filter.get("index_revision") != 2L) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                long id = filter.get("document_id"), library = filter.get("knowledge_base_id");
                boolean matches = labels.get(id) == library;
                if (exchange.getRequestURI().getPath().endsWith("/payload")) {
                    if (!"wait=true".equals(exchange.getRequestURI().getQuery()) || body.required("payload").size() != 1) {
                        exchange.sendResponseHeaders(400, -1);
                        return;
                    }
                    if (matches) labels.put(id, body.required("payload").required("knowledge_base_id").asLong());
                    if (writes.incrementAndGet() == 2) { // 模拟服务端已写入但请求失败
                        exchange.sendResponseHeaders(500, -1);
                        return;
                    }
                }
                var bytes = json.writeValueAsBytes(Map.of("status", "ok", "result", Map.of("count", matches ? 1 : 0)));
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try (var source = new SingleConnectionDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", true)) {
            var db = new JdbcTemplate(source);
            db.execute("create table travel_knowledge_base(id bigint primary key, name varchar, district_id int, create_by bigint, update_by bigint, status int, is_delete int)");
            db.execute("create table travel_document(id bigint, knowledge_base_id bigint, file_name varchar, source varchar, file_type varchar, object_key varchar, index_revision int, index_state int, create_by bigint, update_by bigint, status int, is_delete int)");
            db.execute("create table travel_document_chunk(document_id bigint, index_revision int, create_by bigint, update_by bigint)");
            var guides = json.readTree(new ClassPathResource("travel-data/changsha.json").getContentAsByteArray()).required("documents");
            var topics = new HashMap<String, Long>();
            long n = 0;
            for (var guide : guides) {
                if (!guide.has("legacyKnowledgeBase")) continue;
                String path = guide.required("file").asText();
                files.put(path, new ClassPathResource("travel-data/" + path).getContentAsByteArray());
                n++;
                String previous = guide.required("previousKnowledgeBase").asText();
                String legacy = guide.required("legacyKnowledgeBase").asText();
                topics.putIfAbsent(previous, n);
                long library = threeTopics ? topics.get(previous) : n;
                db.update("insert into travel_knowledge_base values(?,?,430100,88,88,0,?)",
                        n, threeTopics && library == n ? previous : legacy, library == n ? 0 : 1);
                db.update("insert into travel_document values(?,?,?,?,'md',?,2,4,88,88,0,0)",
                        100 + n, library, path.substring(7), guide.required("source").asText(), path);
                db.update("insert into travel_document_chunk values(?,2,88,88)", 100 + n);
                labels.put(100 + n, library);
            }
            var config = new QdrantProperties();
            config.setEnabled(true);
            config.setDocumentCollection("travel_document_chunk");
            config.setUrl(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
            var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
            Runnable run = () -> TravelSeedRegroup.run(db, tx, config, 88, files::get);
            db.update("update travel_knowledge_base set update_by=17 where id=12");
            assertThatThrownBy(run::run).isInstanceOf(IllegalStateException.class);
            assertThat(writes).hasValue(0);
            db.update("update travel_knowledge_base set update_by=88 where id=12");
            var before = Map.copyOf(labels);
            assertThatThrownBy(run::run).hasMessageContaining("HTTP 500");
            assertThat(labels).isEqualTo(before);
            assertThat(db.queryForObject("select count(*) from travel_knowledge_base where is_delete=0", Integer.class))
                    .isEqualTo(threeTopics ? 3 : 12);
            assertThat(db.queryForObject("select count(*) from travel_knowledge_base", Integer.class)).isEqualTo(12);
            labels.put(112L, 13L); // 断线：新 ID 已写入 Qdrant，但 MySQL 新库尚未提交。
            run.run();
            var active = new HashMap<String, Long>();
            db.query("select id,name from travel_knowledge_base where is_delete=0", rs -> {
                active.put(rs.getString("name"), rs.getLong("id"));
            });
            assertThat(active).isEqualTo(Map.of("景点攻略", 1L, "行程攻略", 5L, "交通攻略", 6L,
                    "美食攻略", 13L, "住宿攻略", 14L, "出行注意事项", 15L));
            assertThat(db.queryForObject("select count(*) from travel_knowledge_base where is_delete=1", Integer.class)).isEqualTo(9);
            assertThat(db.queryForList("""
                    select count(d.id) from travel_knowledge_base k left join travel_document d on d.knowledge_base_id=k.id
                    where k.is_delete=0 group by k.id order by k.id
                    """, Integer.class)).containsExactly(5, 3, 1, 1, 0, 2);
            labels.forEach((id, library) -> assertThat(db.queryForObject(
                    "select knowledge_base_id from travel_document where id=? and index_revision=2", Long.class, id)).isEqualTo(library));
            int changes = writes.get();
            run.run();
            // 补齐九篇后，六库完整版本同样只校验、不再重写原批次或归属。
            for (var guide : guides) {
                if (guide.has("legacyKnowledgeBase")) continue;
                String path = guide.required("file").asText();
                files.put(path, new ClassPathResource("travel-data/" + path).getContentAsByteArray());
                long library = active.get(guide.required("knowledgeBase").asText());
                n++;
                db.update("insert into travel_document values(?,?,?,?,'md',?,2,4,88,88,0,0)",
                        100 + n, library, path.substring(7), guide.required("source").asText(), path);
                db.update("insert into travel_document_chunk values(?,2,88,88)", 100 + n);
                labels.put(100 + n, library);
            }
            run.run();
            assertThat(labels).hasSize(21);
            assertThat(writes).hasValue(changes);
        } finally {
            server.stop(0);
        }
    }
}
