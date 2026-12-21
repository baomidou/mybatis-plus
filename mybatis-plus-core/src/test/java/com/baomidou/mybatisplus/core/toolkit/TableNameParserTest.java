package com.baomidou.mybatisplus.core.toolkit;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TableNameParser Test
 *
 * @author Nadeem Mohammad
 * @since 2019-04-22
 */
@Tag("unit")
public class TableNameParserTest {

    private static final String SQL_SELECT_SUB_QUERY = "SELECT /*+ materialize*/ strategy_id" + "FROM"
            + " ( SELECT  strat.cf_strategy_id " + "   FROM strategy strt," + "        doc_sect_ver prodGrp"
            + "  WHERE  strat.src_id               = prodGrp.struct_doc_sect_id"
            + "           AND strat.module_type   IN ('sdfdsf','assdf')" + ")";

    private static final String SQL_SELECT_THREE_JOIN_WITH_ALIASE = "select c.name, s.name, s.id, r.result"
            + " from colleges c " + " join students s" + "   on c.id = s.college_id" + " join results r"
            + "   on s.id = r.student_id" + "where c.id = 3" + "  and r.dt =  to_date('22-09-2005','dd-mm-yyyy')";

    private static final String SQL_COMPLEX_ONE = "INSERT INTO static_product" + "  (" + "   DISCOUNT_ID,"
            + "    CATEGORY_ID," + "    PRODUCT_ID" + "   )" + "  ( SELECT DISTINCT ALLNDC11.BUNDLE_DISCOUNT_ID,"
            + "     ALLNDC11.PRODUCT_ID," + "     ALLNDC11.NDC11" + "  FROM ITEM ITEM" + " INNER JOIN"
            + "   (SELECT NODE.SOURCE_ID NDC11," + "    PR.PRODUCT_ID," + "     BD1.BUNDLE_DISCOUNT_ID"
            + "    FROM DR_BUNDLE B," + "      DR_BUNDLE_DISCOUNT BD1," + "        DR_BD_PRODUCT PR,"
            + "       map_edge_ver node"
            + "     WHERE B.DATE_ACTIVATED BETWEEN NODE.EFF_START_DATE AND NODE.EFF_END_DATE"
            + "     AND B.DATE_ACTIVATED BETWEEN NODE.VER_START_DATE AND NODE.VER_END_DATE"
            + "      AND B.BUNDLE_ID             =BD1.BUNDLE_ID" + "    AND B.BUNDLE_STATUS         =3"
            + "    AND PR.BUNDLE_DISCOUNT_ID   =BD1.BUNDLE_DISCOUNT_ID" + "     AND BD1.IS_DYNAMIC_CATEGORY!= 1"
            + "     AND NODE.EDGE_TYPE          = 1" + "      START WITH" + "      ("
            + "        NODE.DEST_ID              = PR.PRODUCT_ID" + "      AND B.BUNDLE_ID             =BD1.BUNDLE_ID"
            + "      AND B.BUNDLE_STATUS         =3" + "      AND PR.BUNDLE_DISCOUNT_ID   =BD1.BUNDLE_DISCOUNT_ID"
            + "     AND BD1.IS_DYNAMIC_CATEGORY!= 1" + "      AND NODE.EDGE_TYPE          = 1"
            + "      AND B.DATE_ACTIVATED BETWEEN NODE.EFF_START_DATE AND NODE.EFF_END_DATE"
            + "      AND B.DATE_ACTIVATED BETWEEN NODE.VER_START_DATE AND NODE.VER_END_DATE" + "     )"
            + "       CONNECT BY ( PRIOR NODE.SOURCE_ID=NODE.DEST_ID" + "    AND PRIOR NODE.EDGE_TYPE           = 1"
            + "    AND PRIOR B.DATE_ACTIVATED BETWEEN NODE.EFF_START_DATE AND NODE.EFF_END_DATE"
            + "   AND PRIOR B.DATE_ACTIVATED BETWEEN NODE.VER_START_DATE AND NODE.VER_END_DATE"
            + "    AND prior bd1.bundle_discount_id= bd1.bundle_discount_id)" + "    ) ALLNDC11"
            + "  ON (ALLNDC11.NDC11 = ITEM.CAT_MAP_ID)" + "  UNION" + "   ( SELECT BD1.BUNDLE_DISCOUNT_ID,"
            + "      PR.PRODUCT_ID," + "     ITEM.CAT_MAP_ID" + "    FROM DR_BUNDLE B,"
            + "      DR_BUNDLE_DISCOUNT BD1," + "     DR_BD_PRODUCT PR," + "    ITEM ITEM"
            + "    WHERE B.BUNDLE_ID           =BD1.BUNDLE_ID" + "   AND B.BUNDLE_STATUS         =3"
            + "   AND PR.BUNDLE_DISCOUNT_ID   =BD1.BUNDLE_DISCOUNT_ID" + "    AND BD1.IS_DYNAMIC_CATEGORY!= 1"
            + "   AND item.cat_map_id         =pr.product_id" + "    )";

    private static final String SQL_MERGE_COMPLEX = "MERGE INTO  cf_procedure proc USING" + " ("
            + " WITH NON_STRATEGY_DETAILS AS" + "   (" + "   SELECT /*+ materialize*/ cf_strategy_id" + "    FROM"
            + "     ( SELECT  strat.cf_strategy_id" + "        FROM cf_strategy strat,"
            + "             struct_doc_Sect_ver prodGrp"
            + "        WHERE  strat.src_id               = prodGrp.struct_doc_sect_id"
            + "                 AND strat.src_mgr_id     = prodGrp.mgr_id"
            + "                 AND strat.src_ver_num    = prodGrp.ver_num"
            + "                 AND strat.module_type   IN ('COMPL','PRCMSTR')" + "   )  ),"
            + "   NON_STRATEGY_COMPS AS" + "   (" + "   SELECT /*+ materialize*/ cf_component_id" + "   FROM" + "   ("
            + "     SELECT comp.cf_component_id AS cf_component_id" + "     FROM   cf_component comp,"
            + "            tier_basis_ver tb" + "     WHERE  comp.bucket_src_id   = tb.tier_basis_id"
            + "             AND comp.bucket_src_mgr_id  = tb.mgr_id"
            + "             AND comp.bucket_src_ver_num = tb.ver_num"
            + "             AND comp.module_type       IN ('COMPL','PRCMSTR')" + "   )" + "   ) ,"
            + " NON_STRAT_PERIODS AS (" + "   SELECT /*+ materialize*/ cf_period_id" + "   FROM"
            + "         cf_period per," + "         struct_doc_sect_ver prodGrp"
            + "   WHERE  per.src_id            = prodGrp.struct_doc_sect_id"
            + "         AND per.src_mgr_id     = prodGrp.mgr_id" + "         AND per.src_ver_num    = prodGrp.ver_num"
            + "         AND per.module_type    IN ('COMPL','PRCMSTR')"
            + "         AND per.pmt_status NOT IN ('TERM','REV')"

            + "    SELECT DISTINCT cf_procedure_id" + "   FROM" + "     (SELECT /*+ LEADING(comp,proc)*/"
            + "           proc.cf_procedure_id AS cf_procedure_id" + "     FROM  non_strategy_comps comp,"
            + "           cf_procedure proc" + "     WHERE proc.variable_name          ='CALCULATION_LEVEL_RESULT'"
            + "           AND comp.cf_component_id    = proc.cf_component_id" + "    UNION ALL"
            + "     SELECT  /*+ LEADING(strat,proc)*/" + "           proc.cf_procedure_id AS cf_procedure_id"
            + "     FROM  cf_procedure proc," + "           non_strategy_details strat"
            + "     WHERE proc.variable_name       ='CALCULATION_LEVEL_RESULT'"
            + "           AND strat.cf_strategy_id = proc.cf_strategy_id" + "     UNION ALL"
            + "     SELECT  /*+ LEADING(strat,proc)*/" + "          proc.cf_procedure_id AS cf_procedure_id"
            + "     FROM cf_procedure proc," + "          non_strat_periods periods"
            + "     WHERE proc.variable_name       ='CALCULATION_LEVEL_RESULT'"
            + "           AND periods.CF_PERIOD_ID = proc.period_id" + "     )"
            + "      )TMP ON (proc.cf_procedure_id = tmp.cf_procedure_id)" + " WHEN MATCHED THEN"
            + "   UPDATE SET proc.variable_name = 'TierResultSSName';";

    private static final String SQL_MERGE_COMPLEX_TWO = " MERGE INTO cf_procedure_ver procVer USING"
            + "   (SELECT cf_procedure_id" + "    FROM cf_procedure proc"
            + "    WHERE proc.variable_name                  = 'TierResultSSName'"
            + "   ) proc_main ON (proc_main.cf_procedure_id = procVer.cf_procedure_id )" + " WHEN MATCHED THEN"
            + "   UPDATE SET procVer.variable_name = 'TierResultSSName'"
            + "   WHERE procVer.variable_name <> 'TierResultSSName';";

    @Test
    public void shouldParseSingleTableFromSelect() {
        String sql = "SELECT name, age FROM table1 group by xyx";
        Assertions.assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
    }

    @Test
    public void shouldParseTwoTablesFromSelect() {
        String sql = "SELECT name, age FROM table1,table2";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseThreeTablesFromSelect() {
        String sql = "SELECT name, age FROM table1,table2,table3 group by xyx";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2", "table3"));
    }

    @Test
    public void shouldParseSelectWithTableAlias() {
        String sql = "SELECT name, age FROM table1 t1 whatever group by xyx";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
    }

    @Test
    public void shouldParseTwoTablesWithAliases() {
        String sql = "SELECT name, age FROM table1 t1,table2 t2 whatever group by xyx";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseTwoTablesWithAliasesAndNoCondition() {
        String sql = "select xx from table1 a,table2 b";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseThreeTablesWithAliases() {
        String sql = "SELECT name, age FROM table1 t1,table2 t2, table3 t3 whatever group by xyx";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2", "table3"));
    }

    @Test
    public void shouldParseTablesFromSubQuery() {
        assertThat(new TableNameParser(SQL_SELECT_SUB_QUERY).tables()).isEqualTo(asSet("strategy", "doc_sect_ver"));
    }

    @Test
    public void shouldParseTablesFromJoin() {
        String sql = "SELECT coluname(s) FROM table1 join table2 ON table1.coluname=table2.coluname";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseTablesFromJoinWithAliases() {
        String sql = "SELECT coluname(s) FROM table1 t1 join table2 t2 ON t1.coluname=t2.coluname";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseTablesFromLeftJoin() {
        String sql = "SELECT coluname(s) FROM table1 left outer join table2 ON table1.coluname=table2.coluname";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldIgnoreDualTable() {
        String sql = "select * from dual";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet());
    }

    @Test
    public void shouldParseMultipleJoinWithAliases() {
        assertThat(new TableNameParser(SQL_SELECT_THREE_JOIN_WITH_ALIASE).tables())
                .isEqualTo(asSet("colleges", "students", "results"));
    }

    @Test
    public void shouldParseTableFromInsertWithValues() {
        String sql = "INSERT INTO table_name VALUES (value1,value2,value3,...)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table_name"));
    }

    @Test
    public void shouldParseTablesFromComplexInsert() {
        assertThat(new TableNameParser(SQL_COMPLEX_ONE).tables()).isEqualTo(
                asSet("static_product", "DR_BD_PRODUCT", "DR_BUNDLE", "map_edge_ver", "ITEM", "DR_BUNDLE_DISCOUNT"));
    }

    @Test
    public void shouldParseTablesFromInsertWithSelect() {
        String sql = "INSERT INTO Customers (CustomerName, Country) SELECT SupplierName, Country FROM Suppliers;";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("Customers", "Suppliers"));
    }

    @Test
    public void shouldParseTableFromDelete() {
        String sql = "DELETE FROM validation_task WHERE task_name = 'ValidateSoldToCustId' AND conf_id IN (SELECT conf_id FROM validation_conf WHERE conf_name IN ('SaleValidation'))";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("validation_task", "validation_conf"));
    }

    @Test
    public void shouldParseTableFromOracleSpecialDelete() {
        String sql = "delete table1 where column_name=xyz";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
    }

    @Test
    public void shouldParseMultiTableDelete() {
        String sql = "DELETE o, i FROM t_order o JOIN t_order_item i ON o.id = i.order_id";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order", "t_order_item"));
    }

    @Test
    public void shouldParseSingleTableDeleteWithJoin() {
        String sql = "DELETE t_order FROM t_order JOIN t_order_item ON t_order.id = t_order_item.order_id";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order", "t_order_item"));
    }

    @Test
    public void shouldNotTreatSubQueryFromAsMultiTableDelete() {
        String sql = "DELETE t_order WHERE id IN (SELECT order_id FROM t_order_archive)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order"));
    }

    @Test
    public void shouldParseMultiTableUpdate() {
        String sql = "UPDATE t_order, t_order_item SET t_order.status = 1";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order", "t_order_item"));
    }

    @Test
    public void shouldParseMultiTableUpdateWithAliases() {
        String sql = "UPDATE t_order o, t_order_item i SET o.status = 1";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order", "t_order_item"));
    }

    @Test
    public void shouldNotTreatSetColumnsAsTables() {
        String sql = "UPDATE t_order SET status = 1, amount = 2 WHERE id = 1";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order"));
    }

    @Test
    void shouldKeepJoinAfterUpdateTableList() {
        // Copilot review on PR #7370 (2026-12-05): 逗号表列表不能挡住后面的 JOIN
        String sql = "UPDATE t_order o JOIN t_order_item i ON o.id = i.order_id, t_order_log l SET o.status = 1";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order", "t_order_item", "t_order_log"));
    }

    @Test
    void shouldNotReportDerivedTableAliasInUpdateTableList() {
        // Copilot review on PR #7370 (2026-12-05): 派生表后面的隐式别名不是表名
        String sql = "UPDATE t_order o, (SELECT order_id FROM t_order_item) i SET o.status = i.order_id";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("t_order", "t_order_item"));
    }

    @Test
    void shouldVisitDeleteTargetBeforeFromTable() {
        // Copilot review on PR #7370 (2026-12-05): 删除目标是真实表名时要一并回调，动态表名才能改得一致
        List<String> names = new ArrayList<>();
        new TableNameParser("DELETE t_order FROM t_order").accept(token -> names.add(token.getValue()));
        assertThat(names).containsExactly("t_order", "t_order");
    }

    @Test
    public void shouldParseTableFromAlter() {
        String sql = "ALTER TABLE Persons ADD UNIQUE (P_Id)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("Persons"));
    }

    @Test
    public void shouldParseTableFromAlterModify() {
        String sql = "ALTER TABLE table_name MODIFY coluname datatype";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table_name"));
    }

    @Test
    public void shouldParseTableFromDrop() {
        String sql = "DROP table tname;\n\r";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("tname"));
    }

    @Test
    public void shouldReturnEmptyForDropFunction() {
        String sql = "DROP FUNCTION functionName;";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet());
    }

    @Test
    public void shouldReturnEmptyForDropProcedure() {
        String sql = "drop procedure procedureName";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet());
    }

    @Test
    public void shouldReturnEmptyForDropView() {
        String sql = "DROP VIEW viewName";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet());
    }

    @Test
    public void shouldReturnEmptyForDropIndex() {
        String sql = "DROP INDEX indexName";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet());
    }

    @Test
    public void shouldParseTablesFromUnionAll() {
        String sql = "SELECT coluname(s) FROM table1 UNION ALL SELECT coluname(s) FROM table2;";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseTablesFromMerge() {
        String sql = "MERGE INTO employees e  USING hr_records h  ON (e.id = h.emp_id) WHEN MATCHED THEN  UPDATE SET e.address = h.address  WHEN NOT MATCHED THEN    INSERT (id, address) VALUES (h.emp_id, h.address);";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("employees", "hr_records"));
    }

    @Test
    public void shouldParseTablesFromMergeUsingQuery() {
        String sql = "MERGE INTO employees e USING (SELECT * FROM hr_records WHERE start_date > ADD_MONTHS(SYSDATE, -1)) h  ON (e.id = h.emp_id)  WHEN MATCHED THEN  UPDATE SET e.address = h.address WHEN NOT MATCHED THEN INSERT (id, address) VALUES (h.emp_id, h.address)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("employees", "hr_records"));
    }

    @Test
    public void shouldParseTablesFromComplexMerge() {
        assertThat(new TableNameParser(SQL_MERGE_COMPLEX).tables()).isEqualTo(
                asSet(
                        "non_strategy_comps", "cf_procedure", "struct_doc_Sect_ver", "cf_period", "cf_component",
                        "cf_strategy", "tier_basis_ver", "non_strategy_details", "cf_procedure", "non_strat_periods"));
    }

    @Test
    public void shouldParseTablesFromSecondComplexMerge() {
        assertThat(new TableNameParser(SQL_MERGE_COMPLEX_TWO).tables())
                .isEqualTo(asSet("cf_procedure_ver", "cf_procedure"));
    }

    @Test
    public void shouldParseTableFromCreateTable() {
        String sql = "CREATE TABLE Persons(PersonID int,LastName varchar(255),FirstName varchar(255),Address varchar(255),City varchar(255));";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("Persons"));
    }

    @Test
    public void shouldParseTableFromCreateGlobalTemporaryTable() {
        String sql = "CREATE GLOBAL TEMPORARY TABLE excl_cust (gen_name VARCHAR2(100),run_date TIMESTAMP(3), item_root_uuid  VARCHAR2(22), owner_member_id  NUMBER(20)) ON COMMIT DELETE ROWS";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("excl_cust"));
    }

    @Test
    public void shouldParseTableFromCreateIndex() {
        String sql = "CREATE INDEX temp_name_idx ON table1(name) NOLOGGING PARALLEL (DEGREE 8);";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
    }

    @Test
    public void shouldParseTableFromCreateView() {
        String sql = "CREATE VIEW dept AS SELECT * FROM dept;";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("dept"));
    }

    @Test
    public void shouldParseTablesFromCreateViewWithJoin() {
        String sql = "CREATE VIEW division1_staff AS SELECT ename, empno, job, dname FROM emp, dept WHERE emp.deptno IN (10, 30) AND emp.deptno = dept.deptno;";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("dept", "emp"));
    }

    @Test
    public void shouldReturnEmptyForCreateType() {
        String sql = "CREATE OR REPLACE TYPE TYPE_NAME IS TABLE OF VARCHAR2(100)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet());
    }

    @Test
    public void shouldParseTableFromUpdate() {
        String sql = "UPDATE tableName SET column1 = expression1, column2 = expression2";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("tableName"));
    }

    @Test
    public void shouldParseTablesFromUpdateWithSubQuery() {
        String sql = "UPDATE table1 SET table1.value = (SELECT table2.CODE FROM table2 WHERE table1.value = table2.DESC) WHERE table1.UPDATETYPE='blah' AND EXISTS (SELECT table2.CODE  FROM table2    WHERE table1.value = table2.DESC);";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseTablesFromUpdateWithInlineSubQuery() {
        String sql = "UPDATE (SELECT table1.value as OLD, table2.CODE as NEW FROM table1 INNER JOIN table2 ON table1.value = table2.DESC  WHERE table1.UPDATETYPE='blah' ) t SET t.OLD = t.NEW";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    public void shouldParseTableFromUpdateWithOracleHint() {
        String sql = "update /*+ PARALLEL OPT_PARAM('parallel_min_percent','0') */ eligible ec set ec.END_DATE = ec.END_DATE + INTERVAL '0 0:0:0.999' DAY TO SECOND";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("eligible"));
    }

    @Test
    public void shouldParseTableFromTruncate() {
        String sql = "truncate table eligible_item";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("eligible_item"));
    }

    @Test
    public void shouldParseTableIgnoringTrailingComment() {
        String sql = "select * from foo -- this is a comment";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo"));
    }

    @Test
    public void shouldParseTableIgnoringCommentContainingKeyword() {
        String sql = "select * from foo -- what happens if I say update in a comment";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo"));
    }

    @Test
    public void shouldParseTableIgnoringCommentEndingWithKeyword() {
        String sql = "select * from foo -- what happens if I end a comment with an update";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo"));
    }

    @Test
    public void shouldParseTableWithCommentInMiddle() {
        String sql = "select * -- I like stars \n from foo";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo"));
    }

    @Test
    public void shouldParseTableWithCommentInMiddleAndEnd() {
        String sql = "select * -- I like stars \n from foo -- comment ending with update";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo"));
    }

    @Test
    public void shouldParseTableWithMultipleInlineComments() {
        String sql = "select * -- I like stars \n from foo f -- I like foo \n join bar b -- I also like bar \n on f.id = b.id";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo", "bar"));
    }

    @Test
    public void shouldParseTableWithMultipleCommentsAndBlankLines() {
        String sql = "select * -- I like stars \n from foo f -- I like foo \n\n join bar b -- I also like bar \n on f.id = b.id";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo", "bar"));
    }

    @Test
    public void shouldParseTableWithMultipleCommentsEndingWithKeyword() {
        String sql = "select * -- I like stars \n from foo f -- I like foo \n join bar b -- I also like bar \n on f.id = b.id -- comment ending with update";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("foo", "bar"));
    }

    @Test
    void shouldParseTableFromSelectForUpdate() {
        //TODO 暂时解决不能使用的问题,当碰到for update nowait这样的,后面的 nowait 会被当做成表但也不是很影响苗老板的动态表过滤.
        assertThat(new TableNameParser("select * from mp where id = 1 for update").tables()).isEqualTo(asSet("mp"));
    }

    @Test
    public void shouldParseTableFromInsertOnDuplicateKeyUpdate() {
        String sql = "INSERT INTO cf_procedure (_id,password) VALUES ('1','password') ON DUPLICATE KEY UPDATE id = 'UpId', password = 'upPassword';";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("cf_procedure"));
    }

    @Test
    public void shouldParseTableFromUpdateIgnore() {
        String sql = "update ignore student set name = 'abc' where id = 4";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("student"));

        sql = "UPDATE IGNORE student set name = 'abc' where id = 4";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("student"));
    }

    @Test
    public void shouldParseTableFromInsertIgnore() {
        String sql = "INSERT IGNORE INTO student (userid,username) VALUES (2,'swan'),(4,'bear') ;";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("student"));
    }

    @Test
    void shouldParseTableFromCreateTableIfNotExists() {
        var sql = """
                CREATE TABLE IF NOT EXISTS `user_info` (
                    `id` INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
                    `username` VARCHAR(50) NOT NULL UNIQUE,
                    `email` VARCHAR(100) NOT NULL UNIQUE,
                    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """;
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("`user_info`"));
    }

    @Test
    void shouldParseTableFromCreateUniqueIndex() {
        var sql = "CREATE UNIQUE INDEX index_name ON table1 (a, b)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
        sql = "ALTER TABLE table1 ADD UNIQUE INDEX `a`(`a`)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
    }

    @Test
    void shouldParseTableFromCreateFullTextIndex() {
        var sql = "CREATE FULLTEXT INDEX index_name ON table1 (a, b)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
        sql = "ALTER TABLE table1 ADD FULLTEXT INDEX `a`(`a`)";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1"));
    }

    @Test
    void shouldParseMultiTablesWithAsAliases() {
        String sql = "SELECT t1.id, t2.name FROM table1 AS t1, table2 as t2 WHERE t1.id = t2.id";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    void shouldParseMultiTablesWithMixedAliases() {
        String sql1 = "SELECT * FROM table1, table2 t2, table3 AS t3 WHERE table1.id = t2.id";
        assertThat(new TableNameParser(sql1).tables()).isEqualTo(asSet("table1", "table2", "table3"));

        String sql2 = "SELECT * FROM table1 t1, table2, table3 WHERE t1.id = table2.id";
        assertThat(new TableNameParser(sql2).tables()).isEqualTo(asSet("table1", "table2", "table3"));

        String sql3 = "SELECT * FROM table1 AS t1, table2 t2, table3 WHERE t1.id = t2.id";
        assertThat(new TableNameParser(sql3).tables()).isEqualTo(asSet("table1", "table2", "table3"));
    }

    @Test
    void shouldNotTreatClosingParenBeforeCommaAsAlias() {
        String sql = "WITH cte1 AS (SELECT * FROM table1), cte2 AS (SELECT * FROM table2) SELECT * FROM cte1";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2", "cte1"));
    }

    @Test
    void shouldParseOuterTablesAfterDerivedTable() {
        String sql1 = "SELECT * FROM (SELECT * FROM table1), table2";
        assertThat(new TableNameParser(sql1).tables()).isEqualTo(asSet("table1", "table2"));

        String sql2 = "SELECT * FROM (SELECT * FROM table1) AS sub, table2 AS t2";
        assertThat(new TableNameParser(sql2).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    void shouldIgnoreTableValuedFunctionsInFromClause() {
        String sql1 = "SELECT u.id, j.value FROM t_user AS u, json_each(u.tags) AS j";
        assertThat(new TableNameParser(sql1).tables()).isEqualTo(asSet("t_user"));

        String sql2 = "SELECT u.id, j.value, o.id FROM json_each(u.tags) AS j, t_user AS u, t_order o";
        assertThat(new TableNameParser(sql2).tables()).isEqualTo(asSet("t_user", "t_order"));

        String sql3 = "SELECT * FROM t_user (NOLOCK)";
        assertThat(new TableNameParser(sql3).tables()).isEqualTo(asSet("t_user"));

        String sql4 = "SELECT * FROM t_user (NOLOCK), t_order (READPAST)";
        assertThat(new TableNameParser(sql4).tables()).isEqualTo(asSet("t_user", "t_order"));
    }

    @Test
    void shouldVisitDerivedAndOuterTablesInSqlOrder() {
        List<String> names = new ArrayList<>();
        new TableNameParser("SELECT * FROM (SELECT * FROM table1), table2")
                .accept(token -> names.add(token.getValue()));
        assertThat(names).containsExactly("table1", "table2");
    }

    @Test
    void shouldIgnoreParenthesisInsideStringLiteralInDerivedTable() {
        // Codex review on PR #7353 (2026-12-02): '(' inside a string literal must not count as a bracket.
        String sql = "SELECT * FROM (SELECT '(' AS label FROM table1), table2";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));

        String sql2 = "SELECT * FROM (SELECT 'a,b' AS label FROM table1), table2";
        assertThat(new TableNameParser(sql2).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    void shouldParseTablesWithQuotedAliasContainingComma() {
        // Codex review on PR #7353 (2026-12-02): the comma inside "a,b" is part of the alias, not a table separator.
        String sql = "SELECT * FROM table1 AS \"a,b\", table2";
        assertThat(new TableNameParser(sql).tables()).isEqualTo(asSet("table1", "table2"));
    }

    @Test
    void shouldReturnEmptyForBlankOrCommentOnlySql() {
        assertThat(new TableNameParser("").tables()).isEmpty();
        assertThat(new TableNameParser("   ").tables()).isEmpty();
        assertThat(new TableNameParser("-- only a comment").tables()).isEmpty();
    }

    private static Collection<String> asSet(String... a) {
        Set<String> result = new HashSet<>();
        Collections.addAll(result, a);
        return result;
    }

}
