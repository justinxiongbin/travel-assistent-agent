package com.yq.travel.service.visitor.impl;

import com.yq.travel.dao.visitor.VisitorAccountDAO;
import com.yq.travel.framework.exception.VisitorException;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VisitorAccountServiceTest {

    /**
     * 通过真实映射检查注册资料、历史账号、同账号多设备令牌与匿名凭证失效。
     *
     * @throws Exception 无法初始化内存库或执行查询
     */
    @Test
    void onlyRegisteredUsersHaveAccessAndLogoutOnlyRevokesCurrentToken() throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:visitor-account;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
        var config = new Configuration(new Environment("test", new SpringManagedTransactionFactory(), db));
        String mapper = "mybatis/mapper/visitor/visitor-account-mapper.xml";
        try (var input = Resources.getResourceAsStream(mapper)) {
            new XMLMapperBuilder(input, config, mapper, config.getSqlFragments()).parse();
        }
        var sql = new SqlSessionTemplate(new SqlSessionFactoryBuilder().build(config));
        var accounts = new VisitorAccountServiceImpl(sql.getMapper(VisitorAccountDAO.class),
                new TransactionTemplate(new DataSourceTransactionManager(db)));
        try (var connection = db.getConnection(); var stmt = connection.createStatement()) {
            stmt.execute("""
                    create table travel_user(id bigint auto_increment primary key,username varchar_ignorecase(64) unique,
                        password_hash varchar not null,nickname varchar,avatar blob,status int default 0,session_epoch bigint default 0,
                        workspace_version bigint default 0,active_chat varchar,memory_enabled int default 0,
                        is_delete int default 0,update_actor_type int,create_by bigint,update_by bigint);
                    create table travel_user_session(token_hash varchar primary key,user_id bigint,session_epoch bigint,expires_at timestamp);
                    """);
            // 注册前校验，保留旧匿名命名空间，防止冒用历史账号。
            assertThatThrownBy(() -> accounts.register("  Guest_Me  ", "password", "昵称"))
                    .isInstanceOf(VisitorException.class).hasMessageContaining("guest_");
            assertThatThrownBy(() -> accounts.register("traveler", "password", "  "))
                    .isInstanceOf(VisitorException.class).hasMessageContaining("昵称");
            assertThatThrownBy(() -> accounts.register("traveler", "1234567", "昵称"))
                    .isInstanceOf(VisitorException.class).hasMessageContaining("密码");

            var first = accounts.register("  traveler ", "password", "  旅行者  ");
            assertThat(first.user().username()).isEqualTo("traveler");
            assertThat(first.user().nickname()).isEqualTo("旅行者");
            assertThat(first.user().avatar()).isNull();
            assertThatThrownBy(() -> accounts.login("traveler", "wrong-password"))
                    .isInstanceOf(VisitorException.class).hasMessageContaining("密码");
            var second = accounts.login("traveler", "password");
            assertThat(second.user()).isEqualTo(first.user());
            String auth = "Bearer " + first.token();
            assertThat(accounts.identity(auth, false).profile()).isEqualTo(first.user());
            accounts.logout(auth);
            assertThatThrownBy(() -> accounts.identity(auth, false)).isInstanceOf(VisitorException.class);
            String remaining = "Bearer " + second.token();
            assertThat(accounts.identity(remaining, false).profile()).isEqualTo(second.user());

            // 模拟升级前的正式账号与旧匿名口令标记，不要求已有用户重新注册。
            stmt.executeUpdate("UPDATE travel_user SET avatar = X'FFD8FFD9'");
            assertThat(accounts.login("traveler", "password").user().avatar()).isEqualTo("/9j/2Q==");
            assertThat(accounts.identity(remaining, false).profile().avatar()).isEqualTo("/9j/2Q==");
            stmt.executeUpdate("UPDATE travel_user SET avatar = NULL, nickname = NULL");
            var existing = accounts.login("traveler", "password");
            assertThat(existing.user().nickname()).isEqualTo("traveler");
            assertThat(existing.user().avatar()).isNull();
            stmt.executeUpdate("UPDATE travel_user SET password_hash = '!guest'");
            assertThatThrownBy(() -> accounts.identity(remaining, true)).isInstanceOf(VisitorException.class);
            assertThatThrownBy(() -> accounts.login("traveler", "password")).isInstanceOf(VisitorException.class);
        }
    }

}
