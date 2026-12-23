package com.baomidou.mybatisplus.generator.query;

import com.baomidou.mybatisplus.generator.config.DataSourceConfig;
import com.baomidou.mybatisplus.generator.config.StrategyConfig;
import com.baomidou.mybatisplus.generator.config.builder.ConfigBuilder;
import com.baomidou.mybatisplus.generator.config.po.TableInfo;
import com.baomidou.mybatisplus.generator.config.querys.H2Query;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class SQLQueryTest {

    @Test
    void skipsViewsByTypeAndKeepsTablesWithViewInTheirComment() throws SQLException {
        var source = new DataSourceConfig.Builder("jdbc:h2:mem:view_filter", "sa", "").schema("TEAM_A")
                .dbQuery(new H2Query() {

                    @Override
                    public String tablesSql() {
                        return super.tablesSql() + " AND TABLE_SCHEMA = 'TEAM_A'";
                    }
                }).build();
        try (var connection = source.getConn(); var ddl = connection.createStatement()) {
            ddl.execute("CREATE SCHEMA team_a");
            ddl.execute("CREATE SCHEMA teamxa");
            ddl.execute("SET SCHEMA team_a");
            ddl.execute("CREATE VIEW teamxa.jobs AS SELECT 1 AS id");
            ddl.execute("CREATE TABLE jobs(id INT)");
            ddl.execute("COMMENT ON TABLE jobs IS 'review queue'");
            ddl.execute("CREATE VIEW active_jobs AS SELECT id FROM jobs");
            var strategy = new StrategyConfig.Builder().enableSkipView().addInclude("JOBS", "ACTIVE_JOBS").build();
            var config = new ConfigBuilder(null, source, strategy, null, null, null);
            var query = new SQLQuery(config) {

                @Override
                protected void convertTableFields(TableInfo table) {
                    // 本例只检查表发现，无需读取字段。
                }
            };
            assertThat(query.queryTables()).extracting(TableInfo::getName).containsExactly("JOBS");
        }
    }
}
