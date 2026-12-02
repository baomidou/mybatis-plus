package com.baomidou.mybatisplus.generator.config.querys;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.sqlite.Function;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class SqlServerQueryTest {

    @Test
    void readsSysnameAndAliasColumnsUsingTheirBaseTypes() throws SQLException {
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:");
                var ddl = connection.createStatement()) {
            Function.create(connection, "object_id", new Function() {

                @Override
                protected void xFunc() throws SQLException {
                    result(1);
                }
            });
            ddl.executeUpdate(
                    String.join(
                            ";", "ATTACH ':memory:' AS sys", "CREATE TABLE sys.tables(name, object_id)",
                            "CREATE TABLE sys.views(name, object_id)",
                            "CREATE TABLE sys.columns(name, object_id, column_id, user_type_id, system_type_id, is_identity)",
                            "CREATE TABLE sys.types(name, user_type_id)",
                            "CREATE TABLE sys.extended_properties(major_id, minor_id, value)",
                            "CREATE TABLE syscolumns(id, name, colid, xusertype)",
                            "CREATE TABLE sysobjects(name, xtype, parent_obj)",
                            "CREATE TABLE sysindexes(id, name, indid)", "CREATE TABLE sysindexkeys(id, indid, colid)",
                            "CREATE TABLE systypes(xusertype)", "INSERT INTO sys.tables VALUES ('shipment', 1)",
                            "INSERT INTO sys.types VALUES ('nvarchar',231),('sysname',256),('bigint',127),('tracking_no',257)",
                            "INSERT INTO sys.columns VALUES ('owner',1,1,256,231,0),('tracking',1,2,257,127,0)"));
            var query = new SqlServerQuery();
            try (var rows = ddl.executeQuery(String.format(query.tableFieldsSql(), "shipment"))) {
                var types = new HashMap<String, String>();
                while (rows.next()) {
                    types.put(rows.getString(query.fieldName()), rows.getString(query.fieldType()));
                }
                assertThat(types).containsEntry("owner", "nvarchar").containsEntry("tracking", "bigint");
            }
        }
    }
}
