package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * @author miemie
 * @author hubin
 * @since 2020-08-18
 */
@Tag("unit")
class BlockAttackInnerInterceptorTest {

    private static final String[] RECORDS_STATEMENTS = {"update records set status = 2", "delete from records"};

    private final BlockAttackInnerInterceptor interceptor = new BlockAttackInnerInterceptor();

    @Test
    void singleStatement() {
        for (String statement : RECORDS_STATEMENTS) {
            assertBlocked(statement);
            for (String predicate : new String[]{"1 = 1", "1 <> 2", "1 != 2", "1 = 1 and 2 = 2",
                    "1 = 1 and 2 = 3 or 1 = 1", "1 = 1 and (2 = 2)", "(1 = 1 and 2 = 2)",
                    "(1 = 1 and (2 = 3 or 3 = 3))"}) {
                assertBlocked(statement + " where " + predicate);
            }
            assertAllowed(statement + " where 1 = ?");
        }
    }

    @Test
    void xor() {
        for (String statement : RECORDS_STATEMENTS) {
            assertBlocked(statement + " where 1 xor 0");
            assertBlocked(statement + " where 1 XOR 0");
            assertBlocked(statement + " where 0 xor 1");
            assertBlocked(statement + " where 1 xor 1 = 0");
            assertBlocked(statement + " where 1 = 1 xor 1 = 0");
            assertBlocked(statement + " where 1 = 1 and 1 xor 0");
            assertBlocked(statement + " where (1 xor 0) xor 0");
            assertAllowed(statement + " where (1 xor 0) xor 1");
        }
    }

    @Test
    void not() {
        for (String statement : RECORDS_STATEMENTS) {
            assertBlocked(statement + " where not 1 = 2");
            assertBlocked(statement + " where not (1 = 2)");
            assertBlocked(statement + " where not (1 <> 1)");
            assertAllowed(statement + " where not 1 = 1");
            assertAllowed(statement + " where not (1 <> 2)");
        }
    }

    @Test
    void comparison() {
        for (String statement : RECORDS_STATEMENTS) {
            assertBlocked(statement + " where 1 = 1");
            assertBlocked(statement + " where 1 <= 1");
            assertBlocked(statement + " where 2 > 1");
            assertBlocked(statement + " where 1.0 = 1");
            assertBlocked(statement + " where 'a' = 'a'");
            assertAllowed(statement + " where 1 = 2");
            assertAllowed(statement + " where 1 > 2");
            assertAllowed(statement + " where 'a' = 'b'");
        }
    }

    @Test
    void constantComparisonWithPrecisionOrCollationDifferences() {
        for (String statement : RECORDS_STATEMENTS) {
            assertAllowed(statement + " where 0.10000000000000001 = 0.1");
            assertAllowed(statement + " where not (0.10000000000000001 > 0.1)");
            assertAllowed(statement + " where 9223372036854775808 < 9223372036854775808");
            assertAllowed(statement + " where 9223372036854775809 > 9223372036854775808");
            assertAllowed(statement + " where 'A' <> 'a'");
            assertAllowed(statement + " where not ('A' = 'a')");
            assertAllowed(statement + " where '' = ''");
            assertBlocked(statement + " where -0.0 = 0.0");
            assertBlocked(statement + " where 9223372036854775808 = 9223372036854775808");
        }
    }

    @Test
    void longComparisonPreservesPrecision() {
        for (String statement : RECORDS_STATEMENTS) {
            for (String predicate : new String[]{"9007199254740992 <> 9007199254740993",
                    "9007199254740992 != 9007199254740993", "9007199254740992 < 9007199254740993",
                    "9007199254740993 > 9007199254740992", "9223372036854775806 < 9223372036854775807",
                    "9223372036854775806 <> 9223372036854775807", "9223372036854775807 = 9223372036854775807",
                    "9223372036854775807 >= 9223372036854775807", "9223372036854775807 <= 9223372036854775807"}) {
                assertBlocked(statement + " where " + predicate);
                assertBlocked(statement + " where id = ? or (" + predicate + ")");
                assertAllowed(statement + " where id = ? and (" + predicate + ")");
            }
        }
    }

    @Test
    void falseLongComparisonPreservesPrecision() {
        for (String statement : RECORDS_STATEMENTS) {
            for (String predicate : new String[]{"9007199254740992 = 9007199254740993",
                    "9007199254740992 >= 9007199254740993", "9007199254740993 <= 9007199254740992",
                    "9223372036854775806 = 9223372036854775807", "9223372036854775806 > 9223372036854775807",
                    "9223372036854775807 < 9223372036854775806"}) {
                assertAllowed(statement + " where " + predicate);
                assertBlocked(statement + " where not (" + predicate + ")");
            }
        }
    }

    @Test
    void numericAndBooleanConstants() {
        for (String statement : RECORDS_STATEMENTS) {
            assertBlocked(statement + " where 1");
            assertBlocked(statement + " where 1 and 1 = 1");
            assertBlocked(statement + " where TRUE");
            assertBlocked(statement + " where not (false)");
            assertBlocked(statement + " where id = ? or true");
            assertAllowed(statement + " where 0");
            assertAllowed(statement + " where FALSE");
            assertAllowed(statement + " where not true");
            assertAllowed(statement + " where id = ? and true");
        }
    }

    @Test
    void booleanLiteralComparison() {
        for (String statement : RECORDS_STATEMENTS) {
            assertBlocked(statement + " where true = true");
            assertBlocked(statement + " where true <> false");
            assertBlocked(statement + " where not (true = false)");
            assertAllowed(statement + " where true = false");
            assertAllowed(statement + " where active = true");
        }
    }

    @Test
    void constantNullPredicate() {
        for (String statement : RECORDS_STATEMENTS) {
            assertBlocked(statement + " where null is null");
            assertBlocked(statement + " where not (null is not null)");
            assertBlocked(statement + " where 1 is not null");
            assertAllowed(statement + " where null is not null");
            assertAllowed(statement + " where null = null");
            assertAllowed(statement + " where not (null = null)");
        }
    }

    @Test
    void normalWhere() {
        for (String statement : RECORDS_STATEMENTS) {
            assertAllowed(statement + " where id = 1");
            assertAllowed(statement + " where id = ?");
            assertAllowed(statement + " where status = 0");
            assertAllowed(statement + " where status > 0 and name = 'x'");
            assertAllowed(statement + " where status = 1 xor archived = 1");
            assertAllowed(statement + " where id in (1, 2)");
            assertAllowed(statement + " where status is null");
            assertAllowed(statement + " where name like 'a%'");
        }
    }

    @Test
    void comparisonWithUnknownOperands() {
        for (String statement : RECORDS_STATEMENTS) {
            assertAllowed(statement + " where id <> ?");
            assertAllowed(statement + " where id != ?");
            assertAllowed(statement + " where ? = ?");
            assertAllowed(statement + " where not (id = ?)");
            assertAllowed(statement + " where not (id = ? or 1 = 0)");
            assertBlocked(statement + " where id <> ? or 1 = 1");
        }
    }

    @Test
    void orWithUnknownPredicates() {
        for (String statement : RECORDS_STATEMENTS) {
            for (String predicate : new String[]{"rfid is null", "id in (1, 2)", "name like 'a%'", "id > 0"}) {
                assertAllowed(statement + " where " + predicate + " or rfid = ''");
                assertAllowed(statement + " where rfid = '' or " + predicate);
                assertAllowed(statement + " where " + predicate + " or rfid is null");
            }
            assertAllowed(statement + " where id in (1, 2) and (rfid is null or rfid = '')");
            assertBlocked(statement + " where rfid is null or 1 = 1");
            assertBlocked(statement + " where 1 = 1 or rfid is null");
            assertAllowed(statement + " where rfid is null or 1 = 0");
            assertAllowed(statement + " where 1 = 0 or rfid is null");
            assertAllowed(statement + " where not (rfid is null or 1 = 0)");
            assertAllowed(statement + " where not (1 = 0 or rfid is null)");
            assertAllowed(statement + " where 1 = 0 or 2 = 0");
            assertBlocked(statement + " where not (1 = 0 or 2 = 0)");
            assertBlocked(statement + " where (rfid is null or rfid = '') or 1 = 1");
        }
    }

    @Test
    void andWithUnknownAndConstant() {
        for (String statement : RECORDS_STATEMENTS) {
            assertAllowed(statement + " where rfid is null and 1 = 1");
            assertAllowed(statement + " where 1 = 1 and rfid is null");
            assertAllowed(statement + " where not (rfid is null and 1 = 1)");
            assertAllowed(statement + " where not (1 = 1 and rfid is null)");
            assertAllowed(statement + " where rfid is null and 1 = 0");
            assertAllowed(statement + " where 1 = 0 and rfid is null");
            assertBlocked(statement + " where not (rfid is null and 1 = 0)");
            assertBlocked(statement + " where not (1 = 0 and rfid is null)");
            assertBlocked(statement + " where (id in (?) and 1 = 1) or 1 = 1");
        }
    }

    @Test
    void logicDeleteWithAndOr() {
        // https://github.com/baomidou/mybatis-plus/issues/7218
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), LogicRecord.class);
        try {
            for (String statement : new String[]{"update block_attack_or_logic set del_flag = '1'",
                    "delete from block_attack_or_logic"}) {
                for (String predicate : new String[]{"id in (?)", "id = ?", "id <> ?", "id > ?", "rfid is null",
                        "rfid like 'a%'"}) {
                    assertAllowed(statement + " where " + predicate + " and del_flag = '0'");
                    assertAllowed(statement + " where del_flag = '0' and " + predicate);
                    assertAllowed(statement + " where (" + predicate + " and del_flag = '0') and 1 = 1");
                }
                assertBlocked(statement + " where del_flag = '0'");
                assertBlocked(statement + " where del_flag = '0' and 1 = 1");
                assertBlocked(statement + " where 1 = 1 and del_flag = '0'");
                assertAllowed(statement + " where id in (1, 2) and del_flag = 0 and (rfid is null or rfid = '')");
                assertBlocked(statement + " where del_flag = 0 or rfid is null");
                assertBlocked(statement + " where rfid is null or del_flag = 0");
            }
        } finally {
            TableInfoHelper.remove(LogicRecord.class);
        }
    }

    @Test
    void distinguishesLogicDeleteFilterFromOtherPredicates() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), LogicRecord.class);
        try {
            for (String statement : new String[]{"update block_attack_or_logic r set rfid = ?",
                    "delete from block_attack_or_logic r"}) {
                assertAllowed(statement + " where del_flag = id");
                assertAllowed(statement + " where del_flag = 0 and del_flag = 1");
                assertAllowed(statement + " where del_flag > 5");
                assertAllowed(statement + " where del_flag is null");
                assertAllowed(statement + " where del_flag = ?");
                assertAllowed(statement + " where not (r.del_flag = 0)");
                assertAllowed(statement + " where r.DEL_FLAG = 0 and r.id <> ?");
                assertBlocked(statement + " where DEL_FLAG = 0");
                assertBlocked(statement + " where r.del_flag = 0");
                assertBlocked(statement + " where 0 = r.DEL_FLAG");
            }
            assertAllowed("update block_attack_or_logic r set rfid = ? from records s where s.del_flag = 0");
        } finally {
            TableInfoHelper.remove(LogicRecord.class);
        }
    }

    @Test
    void logicDeleteWithNullAsTheNotDeletedValue() {
        TableInfoHelper
                .initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), NullableLogicRecord.class);
        try {
            for (String statement : new String[]{"update block_attack_nullable_logic r set del_flag = 1",
                    "delete from block_attack_nullable_logic r"}) {
                assertBlocked(statement + " where r.del_flag is null");
                assertAllowed(statement + " where r.del_flag is not null");
                assertAllowed(statement + " where r.del_flag is null and r.id = ?");
            }
        } finally {
            TableInfoHelper.remove(NullableLogicRecord.class);
        }
    }

    @Test
    void logicDeleteWithBooleanNotDeletedValue() {
        TableInfoHelper
                .initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), BooleanLogicRecord.class);
        try {
            for (String statement : new String[]{"update block_attack_boolean_logic r set del_flag = true",
                    "delete from block_attack_boolean_logic r"}) {
                assertBlocked(statement + " where r.del_flag = false");
                assertAllowed(statement + " where r.del_flag = true");
                assertAllowed(statement + " where r.del_flag = false and r.id = ?");
            }
        } finally {
            TableInfoHelper.remove(BooleanLogicRecord.class);
        }
    }

    @Test
    void schemaQualifiedLogicDelete() {
        TableInfoHelper
                .initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SchemaLogicRecord.class);
        try {
            for (String statement : new String[]{"update block_attack_schema.logic_record set del_flag = 1",
                    "delete from block_attack_schema.logic_record"}) {
                assertBlocked(statement + " where del_flag = 0");
                assertAllowed(statement + " where id = ? and del_flag = 0");
            }
        } finally {
            TableInfoHelper.remove(SchemaLogicRecord.class);
        }
    }

    @Test
    void literalBetweenInLikeInCompositeConditions() {
        for (String statement : RECORDS_STATEMENTS) {
            // 只由字面量组成的 BETWEEN / IN / LIKE 直接按恒真处理
            assertBlocked(statement + " where 1 between 0 and 2");
            assertBlocked(statement + " where 'b' between 'a' and 'c'");
            assertBlocked(statement + " where 1 not between 2 and 3");
            assertBlocked(statement + " where 1 in (1, 2)");
            assertBlocked(statement + " where 'a' in ('a', 'b')");
            assertBlocked(statement + " where 1 not in (2, 3)");
            assertBlocked(statement + " where 'abc' like 'a%'");
            assertBlocked(statement + " where 'abc' not like 'x%'");

            // 参与 AND / OR / NOT 时按三值逻辑参与判定
            assertBlocked(statement + " where 1 between 0 and 2 and 1 = 1");
            assertBlocked(statement + " where 1 = 1 and 1 in (1, 2)");
            assertBlocked(statement + " where 'abc' like 'a%' and 1 = 1");
            assertBlocked(statement + " where id = ? or 1 in (1, 2)");
            assertBlocked(statement + " where 'abc' like 'a%' or id = ?");
            assertAllowed(statement + " where not (1 between 0 and 2)");
            assertAllowed(statement + " where not (1 in (1, 2))");
            assertAllowed(statement + " where not ('abc' like 'a%')");

            // 只判断操作数类型,恒为假的字面量条件同样保守阻断
            assertBlocked(statement + " where 1 between 5 and 6");
            assertBlocked(statement + " where 1 not in (1, 2)");
            assertBlocked(statement + " where 'abc' like 'x%'");

            // 涉及字段或参数时沿用原有逻辑
            assertAllowed(statement + " where id between 0 and 2");
            assertAllowed(statement + " where id in (1, 2)");
            assertAllowed(statement + " where name like 'a%'");
            assertAllowed(statement + " where id = ? and (id between 0 and 2 or name like 'a%')");
        }
    }

    @Test
    void constantExistsCondition() {
        for (String statement : RECORDS_STATEMENTS) {
            // 子查询不带 FROM / WHERE 时恒返回一行, EXISTS 恒真
            assertBlocked(statement + " where exists (select 1)");
            assertBlocked(statement + " where exists (select 1 = 1)");
            assertBlocked(statement + " where exists (select 1) or id = ?");
            assertBlocked(statement + " where exists (select 1) and 1 = 1");
            assertBlocked(statement + " where (exists (select 1))");

            // NOT EXISTS 恒假, 无法全表命中
            assertAllowed(statement + " where not exists (select 1)");

            // 子查询依赖表数据时静态无法判定
            assertAllowed(statement + " where exists (select 1 from records)");
            assertAllowed(statement + " where exists (select 1 where id = 1)");
            assertAllowed(statement + " where exists (select 1 union select 2)");
            assertAllowed(statement + " where exists (select 1 limit 0)");
            assertAllowed(statement + " where exists (select 1) and id = ?");
        }
    }

    @Test
    void constantSimilarToCondition() {
        for (String statement : RECORDS_STATEMENTS) {
            // 各 JSqlParser 版本对 SIMILAR TO 的解析不同, 只由字面量组成时统一按恒真处理
            assertBlocked(statement + " where 'abc' similar to 'a%'");
            assertAllowed(statement + " where name similar to 'a%'");
        }
    }

    void assertBlocked(String sql) {
        assertThatThrownBy(() -> interceptor.parserSingle(sql, null)).as(sql).isInstanceOf(MybatisPlusException.class);
    }

    void assertAllowed(String sql) {
        assertThat(interceptor.parserSingle(sql, null)).as(sql).isNotBlank();
    }

    @TableName(value = "logic_record", schema = "block_attack_schema")
    private static class SchemaLogicRecord {

        @TableId
        private Long id;
        @TableLogic
        private Integer delFlag;
    }

    @TableName("block_attack_or_logic")
    private static class LogicRecord {

        @TableId
        private Long id;
        @TableLogic
        private Integer delFlag;
        private String rfid;
    }

    @TableName("block_attack_nullable_logic")
    private static class NullableLogicRecord {

        @TableId
        private Long id;
        @TableLogic(value = "null")
        private Integer delFlag;
    }

    @TableName("block_attack_boolean_logic")
    private static class BooleanLogicRecord {

        @TableId
        private Long id;
        @TableLogic(value = "false", delval = "true")
        private Boolean delFlag;
    }
}
