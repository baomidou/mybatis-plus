package com.baomidou.mybatisplus.generator.config.querys;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.generator.config.DataSourceConfig;
import com.baomidou.mybatisplus.generator.config.StrategyConfig;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("integration")
class ClickHouseQueryTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"archive", "sales' west"})
    void scopesTablesAndColumnsToOneDatabase(String schema) throws Exception {
        String expected = schema == null || schema.isEmpty() ? "sales" : schema;
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:clickhouse_catalog;NON_KEYWORDS=TABLE,POSITION");
                var statement = connection.createStatement()) {
            var config = mock(DataSourceConfig.class);
            when(config.getDbQuery()).thenReturn(new ClickHouseQuery());
            when(config.getConn()).thenReturn(connection);
            when(config.getDbType()).thenReturn(DbType.CLICK_HOUSE);
            when(config.getSchemaName()).thenReturn(schema);
            var query = new DbQueryDecorator(config, new StrategyConfig.Builder().addInclude("orders").build());
            statement.execute("CREATE SCHEMA system");
            statement.execute("CREATE ALIAS currentDatabase AS 'String currentDatabase() {return \"sales\";}'");
            statement.execute("CREATE TABLE system.tables (database VARCHAR, name VARCHAR)");
            statement.execute(
                    "CREATE TABLE system.columns (database VARCHAR, \"TABLE\" VARCHAR, name VARCHAR, position INT)");
            statement.execute(
                    "INSERT INTO system.tables VALUES ('sales','orders'),('archive','orders'),('sales'' west','orders'),('archive','old')");
            statement.execute(
                    "INSERT INTO system.columns VALUES ('sales','orders','id',1),('archive','orders','id',1),('sales'' west','orders','id',1)");
            try (var rows = statement.executeQuery(query.tablesSql())) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString("database")).isEqualTo(expected);
                assertThat(rows.next()).isFalse();
            }
            try (var rows = statement.executeQuery(query.tableFieldsSql("orders"))) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString("database")).isEqualTo(expected);
                assertThat(rows.getString("name")).isEqualTo("id");
                assertThat(rows.next()).isFalse();
            }
        }
    }
}
