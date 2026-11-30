package com.baomidou.mybatisplus.generator.config.converts;

import com.baomidou.mybatisplus.generator.config.DataSourceConfig;
import com.baomidou.mybatisplus.generator.config.StrategyConfig;
import com.baomidou.mybatisplus.generator.config.builder.ConfigBuilder;
import com.baomidou.mybatisplus.generator.query.SQLQuery;
import org.apache.ibatis.type.TypeHandlerRegistry;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class SqliteTypeConvertTest {

    @Test
    void roundTripsGeneratedLobPropertiesWithTheSqliteDriver(@TempDir Path dir) throws Exception {
        String url = "jdbc:sqlite:" + dir.resolve("documents.db");
        try (var connection = DriverManager.getConnection(url); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE document (payload BLOB, body CLOB)");
            var dataSource = new DataSourceConfig.Builder(url, "", "").databaseQueryClass(SQLQuery.class).build();
            var strategy = new StrategyConfig.Builder().addInclude("document").build();
            var config = new ConfigBuilder(null, dataSource, strategy, null, null, null);
            var fields = config.getTableInfoList().get(0).getFields();
            assertThat(fields).extracting(field -> field.getPropertyType()).containsExactly("byte[]", "String");
            var registry = new TypeHandlerRegistry();
            try (var insert = connection.prepareStatement("INSERT INTO document VALUES (?, ?)")) {
                registry.getTypeHandler(byte[].class).setParameter(insert, 1, new byte[]{0, -1, 1}, null);
                registry.getTypeHandler(String.class).setParameter(insert, 2, "notes", null);
                assertThat(insert.executeUpdate()).isOne();
            }
            try (var rows = statement.executeQuery("SELECT payload, body FROM document")) {
                assertThat(rows.next()).isTrue();
                assertThat(registry.getTypeHandler(byte[].class).getResult(rows, "payload")).containsExactly(0, -1, 1);
                assertThat(registry.getTypeHandler(String.class).getResult(rows, "body")).isEqualTo("notes");
            }
        }
    }
}
