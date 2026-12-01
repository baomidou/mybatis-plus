package com.baomidou.mybatisplus.generator.config.querys;

import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.ResultSet;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("unit")
class DB2QueryTest {

    @ParameterizedTest
    @CsvSource({"1,N,true,false", "1,Y,true,true", ",Y,false,true", "0,N,false,false"})
    void distinguishesPrimaryKeysFromIdentityColumns(String position, String identity, boolean key, boolean generated)
            throws SQLException {
        var row = mock(ResultSet.class);
        when(row.getString("KEYSEQ")).thenReturn(position);
        when(row.getString("IDENTITY")).thenReturn(identity);
        var query = new DB2Query();
        assertThat(new DbQueryDecorator.ResultSetWrapper(row, query, DbType.DB2).isPrimaryKey()).isEqualTo(key);
        assertThat(query.isKeyIdentity(row)).isEqualTo(generated);
    }
}
