package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.security.model.SysUserDetails;
import com.yq.travel.backend.service.travel.vector.TravelVectors;
import com.yq.travel.dao.travel.TravelDocumentDAO;
import com.yq.travel.dao.travel.TravelFaqDAO;
import com.yq.travel.dao.travel.TravelIndexDAO;
import com.yq.travel.dao.travel.TravelKnowledgeBaseDAO;
import com.yq.travel.entity.dto.travel.TravelFaqDTO;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static com.yq.travel.backend.service.travel.vector.TravelVectors.Kind.DOCUMENT;
import static com.yq.travel.backend.service.travel.vector.TravelVectors.Kind.FAQ;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 内存数据库执行生产 Mapper，存储和模型都不访问外部服务。 */
class TravelIndexWorkerTest {
    private final SingleConnectionDataSource ds =
            new SingleConnectionDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", true);
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);
    private final TravelVectors vectors = mock(TravelVectors.class);
    private final TravelDocumentStorage storage = mock(TravelDocumentStorage.class);
    private TravelIndexWorker worker;
    private TravelFaqDAO faqs;
    private TravelDocumentDAO docs;
    private TravelKnowledgeBaseDAO bases;

    @BeforeEach
    void prepare() throws Exception {
        String fields = """
                status int default 0, is_delete int default 0, index_state int default 0,
                index_revision int default 1, failure_reason varchar(500), update_by bigint default 9,
                create_at timestamp default current_timestamp, update_at timestamp default current_timestamp)
                """;
        jdbc.execute("create table travel_faq(id bigint primary key, category varchar(50), question varchar(500),"
                + "answer varchar(500)," + fields);
        jdbc.execute("""
                create table travel_faq_variant(id bigint auto_increment primary key, faq_id bigint,
                    question varchar(500), create_by bigint, update_by bigint)
                """);
        jdbc.execute("create table sys_district(id bigint primary key, name varchar(100), parent_id bigint, level int)");
        jdbc.execute("""
                create table travel_knowledge_base(id bigint primary key, district_id bigint,
                    name varchar(120), status int default 0, is_delete int default 0,
                    create_by bigint, update_by bigint, create_at datetime, update_at datetime)
                """);
        jdbc.execute("""
                create table travel_document(id bigint primary key, knowledge_base_id bigint,
                    file_name varchar(255), file_type varchar(12), object_key varchar(255),
                    source varchar(512), progress_percent int default 0,
                """ + fields);
        jdbc.execute("""
                create table travel_document_chunk(id bigint auto_increment primary key, document_id bigint,
                    index_revision int, chunk_no int, content text, source_locator varchar(255),
                    create_by bigint, update_by bigint, unique(document_id, index_revision, chunk_no))
                """);
        var cfg = new Configuration();
        cfg.setMapUnderscoreToCamelCase(true);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setConfiguration(cfg);
        factory.setTypeAliasesPackage("com.yq.travel.entity.domain.travel,com.yq.travel.entity.query.travel");
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/travel/travel-index-mapper.xml"),
                new ClassPathResource("mybatis/mapper/travel/travel-faq-mapper.xml"),
                new ClassPathResource("mybatis/mapper/travel/travel-document-mapper.xml"),
                new ClassPathResource("mybatis/mapper/travel/travel-knowledge-base-mapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        faqs = session.getMapper(TravelFaqDAO.class);
        docs = session.getMapper(TravelDocumentDAO.class);
        bases = session.getMapper(TravelKnowledgeBaseDAO.class);
        worker = new TravelIndexWorker(session.getMapper(TravelIndexDAO.class), faqs, docs, storage, vectors,
                new TransactionTemplate(new DataSourceTransactionManager(ds)));
        when(vectors.ready()).thenReturn(true);
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        ds.destroy();
    }

    private void seedFaq() {
        jdbc.update("insert into travel_faq(id,category,question,answer) values(1,'出行','路线？','原答案')");
        faqs.insertVariants(1L, List.of("如何前往？"), 9L);
    }

    private void seedDoc() {
        jdbc.update("insert into sys_district values(430000,'湖南省',0,1), (430100,'长沙市',430000,2)");
        jdbc.update("insert into travel_knowledge_base(id,district_id,name) values(12,430100,'攻略')");
        jdbc.update("""
                insert into travel_document(id,knowledge_base_id,file_name,file_type,object_key)
                values(1,12,'测试.md','md','stored')
                """);
        when(storage.read("stored")).thenReturn("# 攻略\n\n## 概况\n景点\n## 交通\n路线".getBytes(UTF_8));
    }

    @Test
    void keepsVariantIdsForAnswerOnlyButRebuildsWhenCategoryChanges() {
        seedFaq();
        when(vectors.count(FAQ, 1, 1)).thenReturn(2L);
        worker.consume();
        verify(vectors).upsert(eq(FAQ), argThat(rows -> rows.size() == 2
                && rows.get(0).key().equals("faq:1:1:main")
                && rows.get(1).key().equals("faq:1:1:variant:1")
                && rows.get(1).payload().get("category").equals("出行")));
        var admin = new SysUserDetails();
        admin.setUserId(9L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
        var service = new TravelFaqServiceImpl(faqs);
        var variants = List.of("如何前往？");
        service.updateById(1L, new TravelFaqDTO("出行", "路线？", "新答案", variants));
        assertEquals(2, faqs.queryById(1L).getIndexState());
        assertEquals(1, faqs.queryById(1L).getIndexRevision());
        assertEquals("新答案", faqs.queryById(1L).getAnswer());
        assertEquals(1L, faqs.queryVariants(List.of(1L)).get(0).id());
        service.updateById(1L, new TravelFaqDTO("交通", "路线？", "新答案", variants));
        assertEquals(0, faqs.queryById(1L).getIndexState());
        assertEquals(2, faqs.queryById(1L).getIndexRevision());
        faqs.deleteByIds(List.of(1L), 9L);
        worker.consume();
        worker.consume();
        verify(vectors).delete(FAQ, 1, Long.MAX_VALUE);
        assertNull(faqs.queryById(1L));
    }

    @Test
    void ignoresInactiveParentsAndRequeuesOnlyWhenReadyDataIsMissing() {
        seedDoc();
        jdbc.update("update travel_knowledge_base set status=1");
        worker.consume();
        verifyNoInteractions(storage);
        jdbc.update("update travel_knowledge_base set status=0");
        when(vectors.count(DOCUMENT, 1, 1)).thenReturn(2L, 1L);
        worker.consume();
        verify(vectors).upsert(eq(DOCUMENT), argThat(rows -> rows.size() == 2
                && rows.get(0).key().equals("chunk:1:1:1")
                && rows.get(0).text().startsWith("测试.md\n概况\n")
                && rows.get(1).payload().get("district_id").equals(430100L)));
        assertEquals(4, docs.queryById(1L).getIndexState());
        assertEquals(100, docs.queryById(1L).getProgressPercent());
        assertEquals(2, docs.countChunks(1L));
        var query = new TravelKnowledgeBaseQuery();
        query.setCurPage(1);
        query.setPageSize(10);
        assertEquals(1, bases.queryForPage(query).get(0).getReadyCount());
        worker.reconcile();
        assertEquals(0, docs.queryById(1L).getIndexState());
        assertEquals(2, docs.queryById(1L).getIndexRevision());
        assertEquals(0, docs.countChunks(1L));
        assertEquals(1, bases.queryForPage(query).get(0).getProcessingCount());
        when(vectors.count(DOCUMENT, 1, 2)).thenReturn(2L);
        worker.consume();
        verify(vectors).delete(DOCUMENT, 1, 2);
        assertEquals(2, jdbc.queryForObject("select count(*) from travel_document_chunk", Integer.class));
        docs.deleteByIds(List.of(1L), 9L);
        worker.consume();
        assertEquals(0, jdbc.queryForObject("select count(*) from travel_document_chunk", Integer.class));
        assertEquals(0, bases.queryForPage(query).get(0).getDocumentCount());
    }

    @Test
    void neverPublishesOrRemovesNewRevisionWhenRebuiltDuringUpsert() {
        seedDoc();
        doAnswer(call -> {
            docs.reindex(1L, 9L);
            return null;
        }).when(vectors).upsert(eq(DOCUMENT), anyList());
        worker.consume();
        assertEquals(2, docs.queryById(1L).getIndexRevision());
        assertEquals(0, docs.queryById(1L).getIndexState());
        assertEquals(0, docs.countChunks(1L));
        verify(vectors).delete(DOCUMENT, 1, 2);
        verify(vectors, never()).count(any(), anyLong(), anyLong());
    }

    @Test
    void handlesInterruptedAndDisabledBatchesWithoutRunawayRetries() {
        seedFaq();
        seedDoc();
        jdbc.update("update travel_faq set index_state=1, update_at=timestampadd(minute,-20,current_timestamp)");
        when(vectors.ready()).thenReturn(false, true);
        worker.consume();
        verifyNoInteractions(storage);
        worker.reconcile();
        assertEquals(2, faqs.queryById(1L).getIndexRevision());
        assertEquals(0, faqs.queryById(1L).getIndexState());
        when(vectors.count(FAQ, 1, 2)).thenReturn(2L);
        doAnswer(call -> {
            docs.changeStatus(1L, 1, 9L);
            return null;
        }).when(vectors).upsert(eq(DOCUMENT), anyList());
        worker.consume();
        assertEquals(2, faqs.queryById(1L).getIndexState());
        assertEquals(2, docs.queryById(1L).getIndexRevision());
        assertEquals(0, docs.queryById(1L).getIndexState());
        worker.consume();
        verify(storage, times(1)).read("stored");
        verify(vectors, never()).count(eq(DOCUMENT), anyLong(), anyLong());
    }

    @Test
    void limitsRetriesMasksFailuresAndDoesNotFakeReadyForIncompleteCounts() {
        seedFaq();
        seedDoc();
        doThrow(new IllegalStateException("private token")).when(vectors).upsert(eq(FAQ), anyList());
        when(vectors.count(DOCUMENT, 1, 1)).thenReturn(1L);
        worker.consume();
        worker.consume();
        verify(vectors, times(3)).upsert(eq(FAQ), anyList());
        var faq = faqs.queryById(1L);
        assertEquals(3, faq.getIndexState());
        assertFalse(faq.getFailureReason().contains("private token"));
        assertEquals(5, docs.queryById(1L).getIndexState());
        assertTrue(docs.queryById(1L).getProgressPercent() < 100);
    }
}
