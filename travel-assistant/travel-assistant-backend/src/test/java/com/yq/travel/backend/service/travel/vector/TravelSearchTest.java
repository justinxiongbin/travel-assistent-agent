package com.yq.travel.backend.service.travel.vector;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.backend.config.property.QdrantProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TravelSearchTest {
    private final SingleConnectionDataSource source =
            new SingleConnectionDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", true);
    private final JdbcTemplate db = new JdbcTemplate(source);
    private final TravelVectors vectors = mock(TravelVectors.class);
    private final QdrantProperties config = new QdrantProperties();
    private final TravelSearch search = new TravelSearch(db, vectors, config, 0.8);

    @AfterEach
    void close() { source.destroy(); }

    @Test
    void faqRejectsOutdatedDisabledAndUnknownVariantsAndUsesActualAnswer() throws Exception {
        config.setDistance(QdrantProperties.Distance.COSINE);
        db.execute("create table travel_faq(id bigint, index_revision int, category varchar, question varchar, "
                + "answer varchar, is_delete int, status int, index_state int)");
        db.execute("create table travel_faq_variant(id bigint, faq_id bigint, question varchar)");
        db.update("insert into travel_faq values(1,2,'门票','标准问题','当前答案',0,0,2),(2,1,'门票','下线','不可见',0,1,2)");
        db.update("insert into travel_faq_variant values(7,1,'近义问法')");
        when(vectors.query(eq(TravelVectors.Kind.FAQ),anyString(),anyInt(),anyList())).thenReturn(
                new ObjectMapper().readTree("""
                        [{"score":1,"payload":{"faq_id":1,"index_revision":1}},
                         {"score":0.99,"payload":{"faq_id":2,"index_revision":1}},
                         {"score":0.95,"payload":{"faq_id":1,"index_revision":2,"variant_id":9}},
                         {"score":0.79,"payload":{"faq_id":1,"index_revision":2,"variant_id":7,"answer":"旧答案"}},
                         {"score":0.78,"payload":{"faq_id":1,"index_revision":2,"variant_id":0}}]
                        """));
        var query = new TravelSearch.Query("FAQ","提问",5,null,null,null,"门票");
        var result = search.query(query);
        assertThat(result.matched()).isFalse();
        assertThat(result.hits()).singleElement().satisfies(hit -> {
            assertThat(hit.matchedQuestion()).isEqualTo("近义问法");
            assertThat(hit.text()).isEqualTo("当前答案");
            assertThat(hit.score()).isEqualTo(0.79);
        });
        db.update("update travel_faq set is_delete=1 where id=1");
        assertThat(search.query(query).hits()).isEmpty();
    }

    @Test
    void documentRequiresTheRightParentAndCurrentRevision() throws Exception {
        db.execute("create table sys_district(id bigint, level int,parent_id bigint)");
        db.execute("create table travel_knowledge_base(id bigint,district_id bigint,is_delete int,status int)");
        db.execute("create table travel_document(id bigint,knowledge_base_id bigint,file_name varchar,source varchar,"
                + "index_revision int,is_delete int,status int,index_state int)");
        db.execute("create table travel_document_chunk(id bigint,document_id bigint,index_revision int,content varchar,source_locator varchar)");
        db.update("insert into sys_district values(430100,2,430000),(440100,2,440000)");
        db.update("insert into travel_knowledge_base values(2,430100,0,0)");
        db.update("insert into travel_document values(3,2,'原文.md','出处',2,0,0,4)");
        db.update("insert into travel_document_chunk values(4,3,2,'正文','章节')");
        when(vectors.query(eq(TravelVectors.Kind.DOCUMENT),anyString(),anyInt(),anyList())).thenReturn(
                new ObjectMapper().readTree("""
                        [{"score":0.98,"payload":{"document_id":3,"chunk_id":4,"index_revision":1}},
                         {"score":0.92,"payload":{"document_id":3,"chunk_id":4,"index_revision":2}}]
                        """));
        var query = new TravelSearch.Query("DOCUMENT","提问",5,430000L,430100L,2L,null);
        assertThat(search.query(query).hits()).singleElement().satisfies(hit -> {
            assertThat(hit.score()).isEqualTo(0.92);
            assertThat(hit.text()).isEqualTo("正文");
            assertThat(hit.locator()).isEqualTo("章节");
        });
        var province = new TravelSearch.Query("DOCUMENT","提问",5,430000L,null,null,null);
        assertThat(search.query(province).hits()).hasSize(1);
        verify(vectors).query(eq(TravelVectors.Kind.DOCUMENT), anyString(), anyInt(),
                eq(java.util.List.of(java.util.Map.of("key","district_id","match",java.util.Map.of("any",java.util.List.of(430100L))))));
        var stale = new TravelSearch.Query("DOCUMENT","提问",5,440000L,null,null,null);
        assertThat(search.query(stale).hits()).isEmpty();
        var different = new TravelSearch.Query("DOCUMENT","提问",5,430000L,440100L,null,null);
        assertThat(search.query(different).hits()).isEmpty();
        db.update("update travel_knowledge_base set status=1");
        assertThat(search.query(query).hits()).isEmpty();
    }
}
