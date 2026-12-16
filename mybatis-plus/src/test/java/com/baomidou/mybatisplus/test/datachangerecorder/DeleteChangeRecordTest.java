package com.baomidou.mybatisplus.test.datachangerecorder;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor.OperationResult;
import com.baomidou.mybatisplus.test.DbTestSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.plugin.Interceptor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@Tag("integration")
class DeleteChangeRecordTest extends DbTestSupport<DeleteChangeRecordTest.DeliveryMapper> {

    private final ObjectMapper json = new ObjectMapper();
    private final List<OperationResult> results = new ArrayList<>();

    private String changedData() {
        assertThat(results).extracting(OperationResult::isRecordStatus).containsExactly(true);
        return results.get(0).getChangedData();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Left at reception", "Left at \"reception\"\nFloor 2\\desk"})
    void recordsTheOriginalRowsOfABatchDelete(String note) throws Exception {
        jdbcTemplate.update(
                "INSERT INTO delivery_note (id, note) VALUES (1, ?), (2, ?), (3, ?)", note, "Delivered", "In transit");

        doTestAutoCommit(mapper -> assertThat(mapper.deleteByIds(List.of(1L, 2L))).isEqualTo(2));

        JsonNode rows = json.readTree(changedData());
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
        note.setNote(after);
        doTestAutoCommit(mapper -> assertThat(mapper.updateById(note)).isOne());
        assertThat(results).extracting(OperationResult::getOperation).containsExactly("insert", "update");
        assertThat(json.readTree(results.get(0).toString()).at("/changedData/0/NOTE").textValue())
                .isEqualTo("null->" + before);
        assertThat(json.readTree(results.get(1).toString()).at("/changedData/0/NOTE").textValue())
                .isEqualTo(before + "->" + after);
    }

    @Test
    void recordsEachInsertedRowWithItsBoundValues() throws Exception {
        List<NoteInput> notes = List.of(new NoteInput(42L, "Alpha"), new NoteInput(43L, "Beta"));
        doTestAutoCommit(mapper -> assertThat(mapper.insertNotes(notes)).isEqualTo(2));

        assertThat(jdbcTemplate.queryForList("SELECT note FROM delivery_note ORDER BY id", String.class))
                .containsExactly("Alpha?", "Beta?");
        JsonNode rows = json.readTree(changedData());
        assertThat((Iterable<JsonNode>) rows)
                .extracting(row -> row.get("ID").textValue(), row -> row.get("NOTE").textValue()).containsExactly(
                        tuple("null->42", "null->CONCAT(Alpha, '?')"), tuple("null->43", "null->CONCAT(Beta, '?')"));
    }

    @Test
    void reportsUnknownInsertedValuesForInsertSelect() {
        jdbcTemplate.update("INSERT INTO delivery_note (id, note) VALUES (42, 'source')");
        doTestAutoCommit(mapper -> assertThat(mapper.copyNote(43L, 42L)).isOne());

        assertThat(jdbcTemplate.queryForObject("SELECT note FROM delivery_note WHERE id = 43", String.class))
                .isEqualTo("source");
        assertThat(results).extracting(OperationResult::isRecordStatus, OperationResult::getChangedData)
                .containsExactly(tuple(false, null));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void recordsTheNewLogicalDeleteValue(boolean batch) throws Exception {
        jdbcTemplate.update("INSERT INTO audit_logical_note (id, deleted) VALUES (42, 0)");
        AuditLogicalNote note = new AuditLogicalNote();
        note.setId(42L);
        try (var session = sqlSession(null)) {
            LogicalNoteMapper logicalNoteMapper = session.getMapper(LogicalNoteMapper.class);
            int deleted = batch ? logicalNoteMapper.deleteByIds(List.of(42L)) : logicalNoteMapper.deleteById(note);
            assertThat(deleted).isOne();
            session.commit();
        }

        assertThat(jdbcTemplate.queryForObject("SELECT deleted FROM audit_logical_note WHERE id = 42", Integer.class))
                .isEqualTo(1);
        assertThat(json.readTree(changedData()).at("/0/DELETED").textValue()).isEqualTo("0->1");
    }

    @Test
    void recordsTheOldValueWhenSetContainsAParameterizedExpression() throws Exception {
        jdbcTemplate.update("INSERT INTO delivery_note (id, note) VALUES (42, 'old'), (43, 'other')");
        doTestAutoCommit(mapper -> assertThat(mapper.updateNoteWithExpression("xx", "oo", 42L)).isOne());

        assertThat(jdbcTemplate.queryForObject("SELECT note FROM delivery_note WHERE id = 42", String.class))
                .isEqualTo("xxoo");
        JsonNode row = json.readTree(changedData()).get(0);
        assertThat(row.get("ID").textValue()).isEqualTo("42");
        assertThat(row.get("NOTE").textValue()).isEqualTo("old->CONCAT(xx, oo)");
    }

    @Test
    void recordsQuotedColumnAndPrimaryKey() {
        jdbcTemplate.update("INSERT INTO delivery_note (id, note) VALUES (42, 'old')");
        doTestAutoCommit(mapper -> assertThat(mapper.updateQuotedNote(42L, "new")).isOne());

        assertThat(changedData()).isEqualTo("[{\"ID\":\"42\",\"NOTE\":\"old->new\"}]");
    }

    @Test
    void recordsSingleTimestampParameter() {
        jdbcTemplate.execute("ALTER TABLE delivery_note ADD updated_at TIMESTAMP");
        jdbcTemplate.update("INSERT INTO delivery_note (id, updated_at) VALUES (42, '2026-01-01 12:00:00')");
        doTestAutoCommit(mapper -> assertThat(mapper.updateTimestamp(LocalDateTime.of(2026, 1, 2, 12, 0))).isOne());

        assertThat(changedData()).isEqualTo("[{\"ID\":\"42\",\"UPDATED_AT\":\"2026-01-01T12:00->2026-01-02T12:00\"}]");
    }

    @Test
    void limitsTheAuditLookupWhenTheUpdateUsesABoundLimit() throws Exception {
        jdbcTemplate.update("INSERT INTO delivery_note (id, note) VALUES (42, 'old'), (43, 'old')");
        doTestAutoCommit(mapper -> assertThat(mapper.updateNoteWithLimit(42L, "new", 1)).isOne());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM delivery_note WHERE note = 'new'", Integer.class))
                .isOne();
        JsonNode rows = json.readTree(changedData());
        assertThat(rows.size()).isOne();
        assertThat(rows.get(0).get("NOTE").textValue()).isEqualTo("old->new");
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS delivery_note",
                "CREATE TABLE delivery_note (id BIGINT PRIMARY KEY, note VARCHAR(100))",
                "DROP TABLE IF EXISTS audit_logical_note",
                "CREATE TABLE audit_logical_note (id BIGINT PRIMARY KEY, deleted INT NOT NULL)");
    }

    @Override
    protected List<Class<?>> otherMapper() {
        return List.of(LogicalNoteMapper.class);
    }

    @Override
    protected List<Interceptor> interceptors() {
        var interceptor = new MybatisPlusInterceptor();
        var recorder = new DataChangeRecorderInnerInterceptor() {

            @Override
            protected void dealOperationResult(OperationResult result) {
                results.add(result);
            }
        };
        interceptor.addInnerInterceptor(recorder);
        return List.of(interceptor);
    }

    interface DeliveryMapper extends BaseMapper<DeliveryNote> {

        @Insert("<script>INSERT INTO delivery_note (id, note) VALUES "
                + "<foreach collection='notes' item='row' separator=','>"
                + "(#{row.key}, CONCAT(#{row.memo}, '?'))</foreach></script>")
        int insertNotes(@Param("notes") List<NoteInput> notes);

        @Insert("INSERT INTO delivery_note (id, note) SELECT #{target}, note FROM delivery_note WHERE id = #{source}")
        int copyNote(@Param("target") long target, @Param("source") long source);

        @Update("UPDATE delivery_note SET note = CONCAT(#{prefix}, #{suffix}) "
                + "WHERE id IN (SELECT id FROM delivery_note WHERE id = #{id})")
        int updateNoteWithExpression(@Param("prefix") String prefix, @Param("suffix") String suffix,
                @Param("id") long id);

        @Update("UPDATE delivery_note SET note = #{note} WHERE id >= #{id} LIMIT #{limit}")
        int updateNoteWithLimit(@Param("id") long id, @Param("note") String note, @Param("limit") int limit);

        @Update("UPDATE `delivery_note` SET `note` = #{note} WHERE `id` = #{id}")
        int updateQuotedNote(@Param("id") long id, @Param("note") String note);

        @Update("UPDATE delivery_note SET updated_at = #{timestamp} WHERE id = 42")
        int updateTimestamp(LocalDateTime timestamp);
    }

    record NoteInput(long key, String memo) {
    }

    interface LogicalNoteMapper extends BaseMapper<AuditLogicalNote> {
    }

    @Data
    static class AuditLogicalNote {

        private Long id;
        @TableLogic
        private Integer deleted;
    }

    @Data
    static class DeliveryNote {

        private Long id;
        private String note;
    }
}
