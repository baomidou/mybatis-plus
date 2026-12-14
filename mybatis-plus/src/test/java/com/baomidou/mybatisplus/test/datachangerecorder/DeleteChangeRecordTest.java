package com.baomidou.mybatisplus.test.datachangerecorder;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor.OperationResult;
import com.baomidou.mybatisplus.test.DbTestSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@Tag("integration")
class DeleteChangeRecordTest extends DbTestSupport<DeleteChangeRecordTest.DeliveryMapper> {

    private OperationResult recorded;

    @ParameterizedTest
    @ValueSource(strings = {"Left at reception", "Left at \"reception\"\nFloor 2\\desk"})
    void recordsTheOriginalRowsOfABatchDelete(String note) throws Exception {
        jdbcTemplate.update(
                "INSERT INTO delivery_note (id, note) VALUES (1, ?), (2, ?), (3, ?)", note, "Delivered", "In transit");

        doTestAutoCommit(mapper -> assertThat(mapper.deleteByIds(List.of(1L, 2L))).isEqualTo(2));

        assertThat(recorded.isRecordStatus()).isTrue();
        JsonNode rows = new ObjectMapper().readTree(recorded.toString()).get("changedData");
        assertThat(rows.isArray()).isTrue();
        assertThat((Iterable<JsonNode>) rows)
                .extracting(row -> row.get("ID").textValue(), row -> row.get("NOTE").textValue())
                .containsExactlyInAnyOrder(tuple("1", note), tuple("2", "Delivered"));
    }

    @Test
    void roundTripsInsertAndUpdateAuditValues() throws Exception {
        String before = "desk\nA\\reception";
        String after = "rack\tB \"ready\"";
        var note = new DeliveryNote();
        note.setId(10L);
        note.setNote(before);
        doTestAutoCommit(mapper -> assertThat(mapper.insert(note)).isOne());
        var json = new ObjectMapper();
        assertThat(json.readTree(recorded.toString()).at("/changedData/0/NOTE").textValue())
                .isEqualTo("null->" + before);
        note.setNote(after);
        doTestAutoCommit(mapper -> assertThat(mapper.updateById(note)).isOne());
        assertThat(json.readTree(recorded.toString()).at("/changedData/0/NOTE").textValue())
                .isEqualTo(before + "->" + after);
    }

    @Test
    void recordsLogicDeleteNewValue() throws Exception {
        jdbcTemplate.update("INSERT INTO logic_delivery_note (id, deleted) VALUES (1, 0)");

        try (SqlSession sqlSession = sqlSession(null)) {
            assertThat(sqlSession.getMapper(LogicDeliveryMapper.class).deleteById(1L)).isOne();
            sqlSession.commit();
        }

        assertThat(recorded.isRecordStatus()).isTrue();
        assertThat(new ObjectMapper().readTree(recorded.toString()).at("/changedData/0/DELETED").textValue())
                .isEqualTo("0->1");
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS delivery_note",
                "CREATE TABLE delivery_note (id BIGINT PRIMARY KEY, note VARCHAR(100))",
                "DROP TABLE IF EXISTS logic_delivery_note",
                "CREATE TABLE logic_delivery_note (id BIGINT PRIMARY KEY, deleted INT)");
    }

    @Override
    protected List<Class<?>> otherMapper() {
        return List.of(LogicDeliveryMapper.class);
    }

    @Override
    protected List<Interceptor> interceptors() {
        var interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new DataChangeRecorderInnerInterceptor() {

            @Override
            protected void dealOperationResult(OperationResult result) {
                recorded = result;
            }
        });
        return List.of(interceptor);
    }

    interface DeliveryMapper extends BaseMapper<DeliveryNote> {
    }

    @Data
    static class DeliveryNote {

        private Long id;
        private String note;
    }

    interface LogicDeliveryMapper extends BaseMapper<LogicDeliveryNote> {
    }

    @Data
    @TableName("logic_delivery_note")
    static class LogicDeliveryNote {

        private Long id;
        @TableLogic
        private Integer deleted;
    }
}
