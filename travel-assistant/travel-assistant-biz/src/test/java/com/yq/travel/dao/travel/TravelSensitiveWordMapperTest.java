package com.yq.travel.dao.travel;

import com.yq.travel.entity.domain.travel.TravelSensitiveWordDO;
import com.yq.travel.entity.query.travel.TravelSensitiveWordQuery;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class TravelSensitiveWordMapperTest {

    private static final String MAPPER = "mybatis/mapper/travel/travel-sensitive-word-mapper.xml";

    @Test
    void disabledWordsRemainUniqueAndOnlySoftDeletionReleasesTheKey() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:;MODE=MySQL");
        var configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), source));
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.getTypeAliasRegistry().registerAlias(TravelSensitiveWordDO.class);
        configuration.getTypeAliasRegistry().registerAlias(TravelSensitiveWordQuery.class);
        configuration.addMapper(TravelCatalogStatusDAO.class);
        try (var input = Resources.getResourceAsStream(MAPPER)) {
            new XMLMapperBuilder(input, configuration, MAPPER, configuration.getSqlFragments()).parse();
        }
        try (var session = new SqlSessionFactoryBuilder().build(configuration).openSession(true);
             var statement = session.getConnection().createStatement()) {
            // H2 生成列省略 MySQL 的 VIRTUAL 和字符集声明，保留原归一化表达式和唯一约束。
            statement.execute("""
                    CREATE TABLE travel_sensitive_word (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY, word VARCHAR(100) NOT NULL, remark VARCHAR(255),
                        status TINYINT NOT NULL DEFAULT 0, is_delete TINYINT NOT NULL DEFAULT 0,
                        create_by BIGINT NOT NULL, update_by BIGINT NOT NULL, create_at DATETIME, update_at DATETIME,
                        word_key VARCHAR(100) AS (CASE WHEN is_delete = 0 THEN LOWER(TRIM(word)) ELSE NULL END),
                        CONSTRAINT uk_sensitive_word_key UNIQUE (word_key))
                    """);
            var dao = session.getMapper(TravelSensitiveWordDAO.class);
            var status = session.getMapper(TravelCatalogStatusDAO.class);
            var original = word("Example");
            assertThat(dao.insert(original)).isOne();
            for (String duplicate : List.of("EXAMPLE", "  Example  ")) {
                assertThatThrownBy(() -> dao.insert(word(duplicate)))
                        .hasRootCauseInstanceOf(SQLIntegrityConstraintViolationException.class);
            }
            assertThat(status.sensitiveWord(original.getId(), 1, 22L)).isOne();
            assertThat(dao.queryById(original.getId()).getUpdateBy()).isEqualTo(22L);
            assertThatThrownBy(() -> dao.insert(word("example")))
                    .hasRootCauseInstanceOf(SQLIntegrityConstraintViolationException.class);
            var other = word("Other");
            dao.insert(other);
            other.setWord(" EXAMPLE ");
            assertThatThrownBy(() -> dao.updateById(other))
                    .hasRootCauseInstanceOf(SQLIntegrityConstraintViolationException.class);
            assertThat(dao.queryById(other.getId()).getWord()).isEqualTo("Other");

            var query = new TravelSensitiveWordQuery();
            query.setIsDelete(0);
            query.setStatus(1);
            assertThat(dao.queryList(query)).extracting(TravelSensitiveWordDO::getId).containsExactly(original.getId());
            for (int i = 0; i < 2; i++) {
                var deletion = new TravelSensitiveWordQuery();
                deletion.setIdList(List.of(original.getId()));
                deletion.setUpdateBy(33L);
                assertThat(dao.deleteByIds(deletion)).isOne();
                assertThat(dao.deleteByIds(deletion)).isZero();
                assertThat(dao.queryById(original.getId())).isNull();
                assertThat(status.sensitiveWord(original.getId(), 0, 44L)).isZero();
                original = word("Example");
                assertThat(dao.insert(original)).isOne();
            }
            assertThat(dao.queryCount(query)).isZero();
            query.setStatus(0);
            query.setCurPage(1);
            query.setPageSize(10);
            assertThat(dao.queryForPage(query)).extracting(TravelSensitiveWordDO::getId)
                    .containsExactly(original.getId(), other.getId());
            query.setIsDelete(1);
            query.setStatus(null);
            assertThat(dao.queryList(query)).extracting(TravelSensitiveWordDO::getCreateBy, TravelSensitiveWordDO::getUpdateBy)
                    .containsExactly(tuple(11L, 33L), tuple(11L, 33L));
        }
    }

    private static TravelSensitiveWordDO word(String value) {
        var row = new TravelSensitiveWordDO();
        row.setWord(value);
        row.setCreateBy(11L);
        row.setUpdateBy(11L);
        return row;
    }
}
