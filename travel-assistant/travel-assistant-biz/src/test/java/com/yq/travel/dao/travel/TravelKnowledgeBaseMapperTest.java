package com.yq.travel.dao.travel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.assembler.dovsdto.system.DistrictDTODOConverterAssembler;
import com.yq.travel.assembler.dovsdto.travel.TravelKnowledgeBaseDTODOConverterAssembler;
import com.yq.travel.assembler.dovsvo.travel.TravelKnowledgeBaseVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.travel.TravelKnowledgeBaseDTOQueryConverterAssembler;
import com.yq.travel.dao.system.DistrictDAO;
import com.yq.travel.entity.domain.system.DistrictDO;
import com.yq.travel.entity.domain.travel.TravelDocumentChunkDO;
import com.yq.travel.entity.domain.travel.TravelDocumentDO;
import com.yq.travel.entity.domain.travel.TravelIndexJobDO;
import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.entity.dto.system.DistrictDTO;
import com.yq.travel.entity.dto.travel.TravelKnowledgeBaseDTO;
import com.yq.travel.entity.query.system.DistrictQuery;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.impl.DistrictServiceImpl;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TravelKnowledgeBaseMapperTest {
    private SqlSession session;

    @BeforeEach
    void setUp() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:;MODE=MySQL");
        var config = new Configuration(new Environment("test", new JdbcTransactionFactory(), source));
        config.setMapUnderscoreToCamelCase(true);
        for (var type : List.of(TravelKnowledgeBaseDO.class, TravelKnowledgeBaseQuery.class, TravelDocumentDO.class,
                TravelDocumentChunkDO.class, TravelIndexQuery.class, TravelIndexJobDO.class, DistrictDO.class, DistrictQuery.class)) {
            config.getTypeAliasRegistry().registerAlias(type);
        }
        config.addMapper(TravelCatalogStatusDAO.class);
        for (var name : List.of("travel/travel-knowledge-base", "travel/travel-document", "travel/travel-index", "system/district")) {
            var resource = "mybatis/mapper/" + name + "-mapper.xml";
            try (var input = Resources.getResourceAsStream(resource)) {
                new XMLMapperBuilder(input, config, resource, config.getSqlFragments()).parse();
            }
        }
        session = new SqlSessionFactoryBuilder().build(config).openSession(false);
        try (var sql = session.getConnection().createStatement()) {
            sql.execute("""
                    create table sys_district(id bigint primary key, parent_id bigint, level int, name varchar(100));
                    insert into sys_district values
                        (430000,0,1,'湖南省'),(430100,430000,2,'长沙市'),(420000,0,1,'湖北省'),(420100,420000,2,'武汉市');
                    create table travel_knowledge_base(
                        id bigint auto_increment primary key, district_id bigint not null, name varchar, status int default 0,
                        is_delete int default 0, create_by bigint, update_by bigint, create_at datetime, update_at datetime);
                    insert into travel_knowledge_base(id,district_id,name) values (21,430100,'长沙攻略'),(22,420100,'武汉攻略');
                    create table travel_document(
                        id bigint primary key, knowledge_base_id bigint, index_state int, is_delete int, index_revision int default 1,
                        status int default 0, update_by bigint default 1, file_name varchar, file_type varchar, source varchar,
                        progress_percent int, failure_reason varchar, create_at datetime, update_at datetime, object_key varchar);
                    insert into travel_document(id,knowledge_base_id,index_state,is_delete) values
                        (31,21,4,0),(32,21,5,0),(33,21,4,1);
                    """);
        }
    }

    @AfterEach
    void close() {
        if (session != null) session.close();
    }

    @Test
    void derivesProvinceFromCityOnInsertAndUpdate() {
        var dao = session.getMapper(TravelKnowledgeBaseDAO.class);
        var input = new TravelKnowledgeBaseDTO();
        input.setName("亲子游");
        input.setDistrictId(420100L);
        var row = new TravelKnowledgeBaseDTODOConverterAssembler().dtoToDO(input);
        assertThat(dao.insert(row)).isOne();
        assertThat(dao.queryById(row.getId()).getProvinceName()).isEqualTo("湖北省");
        row.setDistrictId(430100L);
        assertThat(dao.updateById(row)).isOne();
        var form = new TravelKnowledgeBaseVODOConverterAssembler().completeVO(dao.queryById(row.getId()));
        assertThat(form.getProvinceName()).isEqualTo("湖南省");
        assertThat(form.getCityName()).isEqualTo("长沙市");
        var json = new ObjectMapper().valueToTree(form);
        assertThat(json.get("provinceId").textValue()).isEqualTo("430000");
        assertThat(json.get("districtId").textValue()).isEqualTo("430100");
    }

    @Test
    void filtersProvinceAndCityBeforePagingAndKeepsStatistics() {
        var libraries = session.getMapper(TravelKnowledgeBaseDAO.class);
        var library = new TravelKnowledgeBaseDTO();
        library.setProvinceId(430000L);
        var q = new TravelKnowledgeBaseDTOQueryConverterAssembler().completeQuery(library);
        assertThat(libraries.queryCount(q)).isOne();
        assertThat(libraries.queryForPage(q)).singleElement().satisfies(row -> {
            assertThat(row.getCityName()).isEqualTo("长沙市");
            assertThat(row.getDocumentCount()).isEqualTo(2);
            assertThat(row.getReadyCount()).isOne();
            assertThat(row.getFailedCount()).isOne();
        });
        q.setDistrictId(420100L);
        assertThat(libraries.queryCount(q)).isZero();
        assertThat(libraries.queryForPage(q)).isEmpty();
        q.setProvinceId(null);
        assertThat(libraries.queryList(q)).extracting(TravelKnowledgeBaseDO::getCityName).containsExactly("武汉市");
    }

    @Test
    void documentsInheritDistrictAndRespectLibraryStatus() {
        var documents = session.getMapper(TravelDocumentDAO.class);
        var index = session.getMapper(TravelIndexDAO.class);
        assertThat(documents.queryById(31L).getDistrictId()).isEqualTo(430100L);
        assertThat(documents.lockActiveKnowledgeBase(21L)).isEqualTo(21L);
        assertThat(index.nextReady(true, 0L).id()).isEqualTo(31L);
        assertThat(session.getMapper(TravelCatalogStatusDAO.class).knowledgeBase(21L, 1, 1L)).isOne();
        assertThat(documents.lockActiveKnowledgeBase(21L)).isNull();
        assertThat(index.nextReady(true, 0L)).isNull();
    }

    @Test
    void linkedCityAndProvinceAllowEditsButNotReassignment() {
        var dao = session.getMapper(DistrictDAO.class);
        var service = new DistrictServiceImpl(dao, new DistrictDTODOConverterAssembler());
        var input = new DistrictDTO();
        input.setId(430100L);
        input.setName("长沙");
        input.setLevel(2);
        input.setParentId(430000L);
        assertThat(service.updateById(input).getIsSuccess()).isTrue();
        input.setParentId(420000L);
        assertThatThrownBy(() -> service.updateById(input)).isInstanceOf(BusinessException.class);
        assertThat(dao.queryById(430100L).getParentId()).isEqualTo(430000L);
        input.setId(430000L);
        input.setParentId(null);
        assertThatThrownBy(() -> service.updateById(input)).isInstanceOf(BusinessException.class);
        assertThat(dao.queryById(430000L).getLevel()).isOne();
    }

    @Test
    void deletionChecksWholeBatchAndIgnoresOnlyDeletedLibraries() {
        var dao = session.getMapper(DistrictDAO.class);
        var service = new DistrictServiceImpl(dao, new DistrictDTODOConverterAssembler());
        session.getMapper(TravelCatalogStatusDAO.class).knowledgeBase(21L, 1, 1L);
        var deletion = new TravelKnowledgeBaseQuery();
        deletion.setIdList(List.of(22L));
        deletion.setUpdateBy(1L);
        session.getMapper(TravelKnowledgeBaseDAO.class).deleteByIds(deletion);
        for (long protectedId : List.of(430100L, 430000L, 999999L)) {
            assertThatThrownBy(() -> service.deleteByIds(List.of(420100L, protectedId)))
                    .isInstanceOf(BusinessException.class);
            assertThat(dao.queryById(420100L)).isNotNull();
        }
        assertThat(service.deleteByIds(List.of(420000L, 420100L, 420100L)).getIsSuccess()).isTrue();
        assertThat(dao.queryById(420100L)).isNull();
        assertThat(dao.queryById(420000L)).isNull();
    }
}
