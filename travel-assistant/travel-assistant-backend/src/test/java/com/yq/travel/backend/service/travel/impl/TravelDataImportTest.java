package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.common.runner.RolePermsCacheRunner;
import com.yq.travel.backend.controller.travel.TravelSearchTestController;
import com.yq.travel.backend.security.model.SysUserDetails;
import com.yq.travel.backend.security.service.PermissionService;
import com.yq.travel.backend.service.travel.TravelKnowledgeBaseService;
import com.yq.travel.backend.service.travel.vector.TravelSearch;
import com.yq.travel.backend.service.travel.vector.TravelVectors;
import com.yq.travel.dao.travel.TravelDocumentDAO;
import com.yq.travel.dao.travel.TravelFaqDAO;
import com.yq.travel.dao.travel.TravelIndexDAO;
import com.yq.travel.entity.domain.travel.TravelDocumentDO;
import com.yq.travel.entity.dto.travel.TravelKnowledgeBaseDTO;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.RoleMenuService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.redisson.spring.data.connection.RedissonConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 使用打包的真实资料和业务 DDL，外部存储及鉴权依赖全部隔离。 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:travelimport;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.initialSize=1", "spring.datasource.minIdle=1", "spring.datasource.filters=stat",
        "spring.sql.init.mode=never", "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=1",
        "TRAVEL_ASSISTANT_MINIO_ENDPOINT=http://127.0.0.1:19000",
        "TRAVEL_ASSISTANT_MINIO_ACCESS_KEY=local-test", "TRAVEL_ASSISTANT_MINIO_SECRET_KEY=local-test-only",
        "TRAVEL_ASSISTANT_WX_MINIAPP_APP_ID=test-app", "TRAVEL_ASSISTANT_AI_MODEL=none",
        "TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER=none", "qdrant.enabled=false"
})
class TravelDataImportTest {
    @MockitoBean RedissonConnectionFactory redisConnectionFactory;
    @MockitoBean RedissonClient redisson;
    @MockitoBean RolePermsCacheRunner permissionWarmup;
    @MockitoBean RoleMenuService roleMenuService;
    @MockitoBean(name="ss") PermissionService permissions;
    @MockitoBean TravelDocumentStorage storage;
    @MockitoBean TravelVectors vectors;
    @MockitoBean TravelIndexWorker scheduledWorker;
    @Autowired JdbcTemplate db;
    @Autowired io.minio.MinioClient minio;
    @Autowired TravelSearchTestController api;
    @Autowired TravelKnowledgeBaseService libraries;
    @Autowired TravelIndexDAO index;
    @Autowired TravelFaqDAO faq;
    @Autowired TravelDocumentDAO documents;
    @Autowired TransactionTemplate tx;

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private void schema() throws Exception {
        String ddl = new ClassPathResource("business-schema.sql").getContentAsString(StandardCharsets.UTF_8);
        // 复用业务表定义，只去掉 H2 不支持的 MySQL 索引选项、字符集和注释。
        var create = Pattern.compile("(?s)CREATE TABLE `travel_\\w+` \\(.*?PRIMARY KEY \\(`id`\\)").matcher(ddl);
        while (create.find()) {
            db.execute(create.group().replaceAll(" COMMENT '[^']*'", "").replace(" COLLATE utf8mb4_bin", "")
                    .replace(" ON UPDATE CURRENT_TIMESTAMP", "").replace(" VIRTUAL", "") + ")");
        }
        db.execute("create table sys_district(id bigint primary key,name varchar(100),level int,parent_id bigint)");
        db.update("insert into sys_district values(430000,'湖南省',1,0)");
        db.update("insert into sys_district values(430100,'长沙市',2,430000),(430200,'株洲市',2,430000)");
    }

    @Test
    void seedWaitsForTheClaimedBatchButDoesNotRequeueFailuresOrStalePoints() {
        var states = mock(JdbcTemplate.class);
        when(states.queryForObject(contains("index_revision=?"), eq(Integer.class),
                eq(99L), eq(1), eq(9007199254740991L), eq(9007199254740991L)))
                .thenReturn(3, 4, 5, 0);
        Runnable wait = () -> TravelSeedCommand.awaitReady(states, TravelVectors.Kind.DOCUMENT, 99, 1);
        wait.run();
        assertThatThrownBy(wait::run).hasMessageContaining("Check index state");
        assertThatThrownBy(wait::run).hasMessageContaining("Check index state");
    }

    @Test
    void authenticatedImportIsRepeatableAndAllGuidesCanBeIndexed() throws Exception {
        schema();
        var admin = new SysUserDetails();
        admin.setUserId(17L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
        when(permissions.hasPerm(anyString())).thenAnswer(call -> !"travel:document:create".equals(call.getArgument(0)));
        assertThatThrownBy(api::importData).isInstanceOf(AccessDeniedException.class);
        assertThat(count("knowledge_base")).isZero();
        when(permissions.hasPerm(anyString())).thenReturn(true);

        Map<String,byte[]> objects = new HashMap<>();
        when(storage.upload(any())).thenAnswer(call -> {
            MultipartFile file = call.getArgument(0);
            var doc = new TravelDocumentDO();
            doc.setFileName(file.getOriginalFilename());
            doc.setFileType("md");
            doc.setObjectKey(UUID.randomUUID() + ".md");
            objects.put(doc.getObjectKey(), file.getBytes());
            return doc;
        });
        when(storage.read(anyString())).thenAnswer(call -> objects.get(call.getArgument(0)));
        var invalid = new TravelKnowledgeBaseDTO();
        invalid.setName("景点攻略");
        invalid.setDistrictId(430000L);
        assertThatThrownBy(() -> libraries.insert(invalid)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("市级行政区划");
        invalid.setProvinceId(440000L);
        invalid.setDistrictId(430100L);
        assertThatThrownBy(() -> libraries.insert(invalid)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("不属于");
        var expected = Map.of("景点攻略", 5, "美食攻略", 3, "住宿攻略", 3, "交通攻略", 3, "行程攻略", 4, "出行注意事项", 3);
        assertThat(api.importData().getData().inserted()).isEqualTo(49);
        assertThat(db.queryForList("select name from travel_knowledge_base where district_id=430100", String.class))
                .containsExactlyInAnyOrderElementsOf(expected.keySet());
        db.update("update travel_knowledge_base set name='博物馆与展览' where name='景点攻略'");
        assertThatThrownBy(api::importData).isInstanceOf(BusinessException.class).hasMessageContaining("本次未写入");
        assertThat(count("knowledge_base")).isEqualTo(6);
        db.update("update travel_knowledge_base set name='景点攻略' where name='博物馆与展览'");
        db.update("update travel_faq set answer='管理员补充' where id=1");
        var again = api.importData().getData();
        assertThat(again.inserted()).isZero();
        assertThat(again.skipped()).isEqualTo(49);
        assertThat(db.queryForObject("select answer from travel_faq where id=1", String.class))
                .isEqualTo("管理员补充");
        assertThat(objects).hasSize(21);
        assertThat(count("sensitive_word")).isEqualTo(10);
        assertThat(count("faq_variant")).isEqualTo(24);
        assertThat(count("faq")).isEqualTo(12);
        assertThat(count("document")).isEqualTo(21);
        for (String table : List.of("user", "preference", "conversation", "message", "trip", "trip_activity", "trip_cost")) {
            assertThat(count(table)).as(table).isZero();
        }
        var move = new TravelKnowledgeBaseDTO();
        move.setDistrictId(430200L);
        move.setName("景点攻略");
        assertThatThrownBy(() -> libraries.updateById(1L, move)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("关联攻略");
        assertThatThrownBy(() -> libraries.deleteByIds(List.of(1L))).isInstanceOf(BusinessException.class);

        Map<String,Integer> stored = new HashMap<>();
        when(vectors.ready()).thenReturn(true);
        doAnswer(call -> {
            var kind = (TravelVectors.Kind)call.getArgument(0);
            List<TravelVectors.Entry> entries = call.getArgument(1);
            for (var entry : entries) {
                var payload = entry.payload();
                Object id = payload.get(kind == TravelVectors.Kind.FAQ ? "faq_id" : "document_id");
                stored.merge(kind + ":" + id + ":" + payload.get("index_revision"), 1, Integer::sum);
            }
            return null;
        }).when(vectors).upsert(any(),any());
        when(vectors.count(any(),anyLong(),anyLong())).thenAnswer(call ->
                stored.getOrDefault(call.getArgument(0) + ":" + call.getArgument(1) + ":" + call.getArgument(2), 0).longValue());
        TravelIndexWorker worker = new TravelIndexWorker(index, faq, documents, storage, vectors, tx);
        for (int i = 0; i < 7; i++) worker.consume();
        assertThat(db.queryForObject("select count(*) from travel_faq where index_state=2",Integer.class)).isEqualTo(12);
        assertThat(db.queryForObject("select count(*) from travel_document where index_state=4",Integer.class)).isEqualTo(21);
        assertThat(count("document_chunk")).isGreaterThanOrEqualTo(21);
        assertThat(db.queryForObject("select count(*) from travel_document_chunk where create_by=17",Integer.class))
                .isEqualTo(count("document_chunk"));
        var page = new TravelKnowledgeBaseQuery();
        page.setCurPage(1);
        page.setPageSize(20);
        page.setIsDelete(0);
        assertThat(libraries.queryForPage(page).getData()).hasSize(6).allSatisfy(row -> {
            assertThat(row.getDistrictId()).isEqualTo(430100L);
            assertThat(row.getProvinceId()).isEqualTo(430000L);
            assertThat(row.getReadyCount()).isEqualTo(expected.get(row.getName()));
            assertThat(row.getDocumentCount()).isEqualTo(expected.get(row.getName()));
            assertThat(row.getFailedCount()).isZero();
            assertThat(row.getProcessingCount()).isZero();
        });
        assertThat(api.index("FAQ",1).getData().actual()).isEqualTo(3);
        var q = new TravelSearch.Query("DOCUMENT","湖南博物院",5,430000L,430100L,null,null);
        var wrongProvince = new TravelSearch.Query("DOCUMENT","湖南博物院",5,440000L,430100L,null,null);
        assertThat(api.query(wrongProvince).getData().hits()).isEmpty();
        when(permissions.hasPerm("travel:document:list")).thenReturn(false);
        assertThatThrownBy(() -> api.query(q)).isInstanceOf(AccessDeniedException.class);
        System.out.println("TravelImport: " + count("document_chunk") + " document chunks, " + stored.size() + " indexed owners");
    }

    private int count(String table) {
        return db.queryForObject("select count(*) from travel_" + table, Integer.class);
    }
}
