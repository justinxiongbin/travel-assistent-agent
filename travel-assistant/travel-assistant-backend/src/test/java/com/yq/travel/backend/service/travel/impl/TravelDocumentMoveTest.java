package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.controller.travel.TravelDocumentController;
import com.yq.travel.backend.security.model.SysUserDetails;
import com.yq.travel.backend.security.service.PermissionService;
import com.yq.travel.backend.service.travel.TravelDemandType;
import com.yq.travel.backend.service.travel.TravelDocumentService;
import com.yq.travel.backend.service.travel.vector.TravelVectors;
import com.yq.travel.dao.travel.TravelDocumentDAO;
import com.yq.travel.dao.travel.TravelIndexDAO;
import com.yq.travel.entity.domain.travel.TravelDocumentDO;
import com.yq.travel.entity.dto.travel.TravelDocumentMoveDTO;
import com.yq.travel.framework.exception.BusinessException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.yq.travel.backend.service.travel.vector.TravelVectors.Kind.DOCUMENT;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 独立 H2 连接，执行真实方法鉴权、事务及 Mapper；不启动应用或连接外部存储。 */
class TravelDocumentMoveTest {
    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @EnableTransactionManagement
    static class SecurityAndTransaction {}

    private static final TravelDocumentMoveDTO MOVE = new TravelDocumentMoveDTO(9L, 10L);
    private final PermissionService permissions = mock(PermissionService.class);
    private final TravelDocumentStorage storage = mock(TravelDocumentStorage.class);
    private final TravelVectors vectors = mock(TravelVectors.class);
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private Connection keepAlive;
    private JdbcTemplate db;
    private TravelDocumentDAO documents;
    private TravelIndexDAO index;
    private TravelIndexWorker worker;
    private TravelDocumentController controller;

    @BeforeEach
    void setup() throws Exception {
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;LOCK_TIMEOUT=5000");
        keepAlive = ds.getConnection();
        db = new JdbcTemplate(ds);
        db.execute("""
                create table sys_district(id bigint primary key, name varchar(100), level int);
                insert into sys_district values(430100,'长沙市',2);
                create table travel_knowledge_base(id bigint primary key, district_id bigint, name varchar(120),
                    status int default 0, is_delete int default 0);
                create table travel_document(id bigint primary key, knowledge_base_id bigint, file_name varchar(255),
                    file_type varchar(12) default 'txt', object_key varchar(255) default 'stored', source varchar(512),
                    status int default 0, is_delete int default 0, index_state int default 4, index_revision int default 1,
                    failure_reason varchar(500), progress_percent int default 100, create_by bigint default 3,
                    update_by bigint default 3, create_at timestamp, update_at timestamp);
                create table travel_document_chunk(id bigint auto_increment primary key, document_id bigint,
                    index_revision int, chunk_no int, content text, source_locator varchar(255),
                    create_by bigint, update_by bigint);
                insert into travel_knowledge_base(id,district_id,name) values(10,430100,'旧库');
                insert into travel_document(id,knowledge_base_id,file_name) values(1,10,'游玩.txt');
                insert into travel_document_chunk(document_id,index_revision,chunk_no,content) values(1,1,1,'旧片段');
                """);
        db.update("insert into travel_knowledge_base(id,district_id,name) values(9,430100,?)", TravelDemandType.NAMES.get(0));
        var factory = new SqlSessionFactoryBean();
        var config = new org.apache.ibatis.session.Configuration();
        config.setMapUnderscoreToCamelCase(true);
        factory.setDataSource(ds);
        factory.setConfiguration(config);
        factory.setTypeAliasesPackage("com.yq.travel.entity.domain.travel,com.yq.travel.entity.query.travel");
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/travel/travel-index-mapper.xml"),
                new ClassPathResource("mybatis/mapper/travel/travel-document-mapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        documents = session.getMapper(TravelDocumentDAO.class);
        index = session.getMapper(TravelIndexDAO.class);
        var transactions = new DataSourceTransactionManager(ds);
        worker = new TravelIndexWorker(index, null, documents, storage, vectors, new TransactionTemplate(transactions));
        context.register(SecurityAndTransaction.class, TravelDocumentServiceImpl.class, TravelDocumentController.class);
        context.registerBean(DataSourceTransactionManager.class, () -> transactions);
        context.registerBean(TravelDocumentDAO.class, () -> documents);
        context.registerBean(TravelDocumentStorage.class, () -> storage);
        context.registerBean("ss", PermissionService.class, () -> permissions);
        context.refresh();
        controller = context.getBean(TravelDocumentController.class);
        when(permissions.hasPerm(anyString())).thenReturn(true);
        login();
    }

    private void login() {
        var admin = new SysUserDetails();
        admin.setUserId(17L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
    }

    @AfterEach
    void close() throws Exception {
        SecurityContextHolder.clearContext();
        context.close();
        keepAlive.close();
    }

    @Test
    void movesFromDisabledSourceAndRebuildsOnlyUnderNewKnowledgeBase() {
        db.update("update travel_knowledge_base set status=1 where id=10");
        controller.changeKnowledgeBase(1L, MOVE);
        verifyNoInteractions(storage, vectors);
        var doc = documents.queryById(1L);
        assertThat(doc.getKnowledgeBaseId()).isEqualTo(9L);
        assertThat(doc.getCityName()).isEqualTo("长沙市");
        assertThat(doc.getIndexRevision()).isEqualTo(2);
        assertThat(doc.getIndexState()).isZero();
        assertThat(doc.getProgressPercent()).isZero();
        assertThat(doc.getObjectKey()).isEqualTo("stored");
        assertThat(doc.getUpdateAt()).isNotNull();
        assertThat(documents.countChunks(1L)).isZero();
        assertThat(db.queryForObject("select create_by from travel_document where id=1", Long.class)).isEqualTo(3L);
        var job = index.pending(true).get(0);
        assertThat(job.updateBy()).isEqualTo(17L);
        when(storage.read("stored")).thenReturn("长沙游玩建议".getBytes(UTF_8));
        when(vectors.count(DOCUMENT, 1L, 2L)).thenReturn(1L);
        worker.consumePending(DOCUMENT, job);
        verify(vectors).delete(DOCUMENT, 1L, 2L);
        verify(vectors).upsert(eq(DOCUMENT), argThat(items -> items.size() == 1
                && items.get(0).payload().get("knowledge_base_id").equals(9L)
                && items.get(0).payload().get("index_revision").equals(2)));
        assertThat(documents.queryById(1L).getIndexState()).isEqualTo(4);
        assertThat(documents.countChunks(1L)).isOne();
        assertThatThrownBy(() -> controller.changeKnowledgeBase(1L, MOVE))
                .isInstanceOf(BusinessException.class).hasMessageContaining("归属已变更");
        assertThat(documents.queryById(1L).getIndexRevision()).isEqualTo(2);
    }

    @Test
    void requiresEveryPermissionAndBothPositiveIds() {
        for (var perm : List.of("travel:knowledge-base:list", "travel:knowledge-base:update",
                "travel:document:list", "travel:document:reindex")) {
            when(permissions.hasPerm(perm)).thenReturn(false);
            assertThatThrownBy(() -> controller.changeKnowledgeBase(1L, MOVE)).isInstanceOf(AccessDeniedException.class);
            when(permissions.hasPerm(perm)).thenReturn(true);
        }
        for (var invalid : List.of(new TravelDocumentMoveDTO(null, 10L), new TravelDocumentMoveDTO(9L, null),
                new TravelDocumentMoveDTO(0L, 10L), new TravelDocumentMoveDTO(9L, -1L), new TravelDocumentMoveDTO(10L, 10L))) {
            assertThatThrownBy(() -> controller.changeKnowledgeBase(1L, invalid)).isInstanceOf(BusinessException.class);
        }
        assertThat(documents.queryById(1L).getKnowledgeBaseId()).isEqualTo(10L);
    }

    @Test
    void rejectsUnavailableOrInvalidLibrariesDeletedDocumentsAndInFlightBatches() {
        for (String invalid : List.of("status=1", "district_id=430200", "name='自由命名'", "is_delete=1")) {
            db.update("update travel_knowledge_base set " + invalid + " where id=9");
            assertThatThrownBy(() -> controller.changeKnowledgeBase(1L, MOVE)).isInstanceOf(BusinessException.class);
            db.update("update travel_knowledge_base set status=0,district_id=430100,name=?,is_delete=0 where id=9",
                    TravelDemandType.NAMES.get(0));
        }
        db.update("update travel_knowledge_base set is_delete=1 where id=10");
        assertThatThrownBy(() -> controller.changeKnowledgeBase(1L, MOVE)).hasMessageContaining("原知识库");
        db.update("update travel_knowledge_base set is_delete=0 where id=10");
        for (int state = 0; state < 4; state++) {
            db.update("update travel_document set index_state=? where id=1", state);
            assertThatThrownBy(() -> controller.changeKnowledgeBase(1L, MOVE)).hasMessageContaining("处理");
        }
        assertThat(documents.queryById(1L).getIndexRevision()).isOne();
        db.update("update travel_document set is_delete=1, index_state=4 where id=1");
        assertThatThrownBy(() -> controller.changeKnowledgeBase(1L, MOVE)).hasMessageContaining("已删除");
    }

    @Test
    void legacyLibraryCanOnlyBeASourceNotAnUploadTarget() {
        when(storage.upload(any())).thenReturn(new TravelDocumentDO());
        assertThatThrownBy(() -> context.getBean(TravelDocumentService.class).upload(10L, null, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("需求类型");
    }

    @Test
    void keepsDisabledDocumentDisabledAndIgnoresDeletedNames() {
        db.update("insert into travel_document(id,knowledge_base_id,file_name,is_delete) values(2,9,'游玩.txt',1)");
        db.update("update travel_document set status=1,index_state=5,failure_reason='旧失败' where id=1");
        controller.changeKnowledgeBase(1L, MOVE);
        var doc = documents.queryById(1L);
        assertThat(doc.getStatus()).isOne();
        assertThat(doc.getIndexState()).isZero();
        assertThat(doc.getFailureReason()).isNull();
        assertThat(index.pending(true)).isEmpty();
        var upload = new TravelDocumentDO();
        upload.setFileName("游玩.txt");
        when(storage.upload(any())).thenReturn(upload);
        assertThatThrownBy(() -> context.getBean(TravelDocumentService.class).upload(9L, null, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("同名");
    }

    @Test
    void concurrentSameNameMovesHaveOnlyOneWinner() throws Exception {
        db.update("insert into travel_knowledge_base(id,district_id,name) values(8,430100,'另一旧库')");
        db.update("insert into travel_document(id,knowledge_base_id,file_name) values(2,8,'游玩.txt')");
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var one = pool.submit(() -> tryMove(start, 1L, 10L));
            var two = pool.submit(() -> tryMove(start, 2L, 8L));
            assertThat(List.of(one.get(10, TimeUnit.SECONDS), two.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(db.queryForObject("select count(*) from travel_document where knowledge_base_id=9", Integer.class))
                    .isOne();
        } finally {
            pool.shutdownNow();
        }
    }

    private boolean tryMove(CyclicBarrier start, long id, long originalId) throws Exception {
        login();
        try {
            start.await(5, TimeUnit.SECONDS);
            controller.changeKnowledgeBase(id, new TravelDocumentMoveDTO(9L, originalId));
            return true;
        } catch (BusinessException ex) {
            assertThat(ex).hasMessageContaining("同名");
            return false;
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
