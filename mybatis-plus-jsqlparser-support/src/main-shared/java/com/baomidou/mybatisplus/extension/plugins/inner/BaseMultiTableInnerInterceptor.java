/*
 * Copyright (c) 2011-2025, baomidou (jobob@qq.com).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.baomidou.mybatisplus.extension.plugins.inner;

import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.extension.parser.JsqlParserAdapter;
import com.baomidou.mybatisplus.extension.parser.JsqlParserSupport;
import com.baomidou.mybatisplus.jsqlparser.enums.ExpressionAppendMode;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import net.sf.jsqlparser.expression.*;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.conditional.XorExpression;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.select.*;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 多表条件处理基对象，从原有的 {@link TenantLineInnerInterceptor} 拦截器中提取出来
 *
 * @author houkunlin
 * @since 3.5.2
 */
@Data
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@SuppressWarnings({"rawtypes"})
public abstract class BaseMultiTableInnerInterceptor extends JsqlParserSupport implements InnerInterceptor {

    /**
     * 条件表达式追加模式 (默认放置最后,仅作用于update,delete,select)
     *
     * @since 3.5.11
     */
    private ExpressionAppendMode expressionAppendMode = ExpressionAppendMode.LAST;

    /**
     * 先处理 SELECT 主体，再处理 {@code WITH cte AS (SELECT ...)} 中的查询。 遇到 {@code SELECT ... UNION ALL SELECT ...} 时，逐个处理 UNION
     * 的分支。
     *
     * @param selectBody 查询主体，可以为 {@code null}
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processSelectBody(Select selectBody, final Object context) {
        if (selectBody == null) {
            return;
        }
        if (selectBody instanceof PlainSelect) {
            processPlainSelect((PlainSelect) selectBody, context);
        } else if (selectBody instanceof ParenthesedSelect) {
            ParenthesedSelect parenthesedSelect = (ParenthesedSelect) selectBody;
            processSelectBody(parenthesedSelect.getSelect(), context);
        } else if (selectBody instanceof SetOperationList) {
            SetOperationList operationList = (SetOperationList) selectBody;
            List<Select> selectBodyList = operationList.getSelects();
            if (CollectionUtils.isNotEmpty(selectBodyList)) {
                selectBodyList.forEach(body -> processSelectBody(body, context));
            }
        }
        JsqlParserAdapter.processWithItems(selectBody, withItem -> processSelectBody(withItem, context));
    }

    /**
     * 按 WITH、SET、WHERE 的顺序处理下例中三个括号内的 SELECT。目标表的 WHERE 条件由子类追加。 <pre>{@code
     * WITH enabled AS (SELECT id FROM account WHERE active = 1)
     * UPDATE employee
     * SET quota = (SELECT MAX(amount) FROM allowance)
     * WHERE account_id IN (SELECT id FROM enabled)
     * }</pre>
     *
     * @param update 待处理的 UPDATE 语句
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processUpdateSubSelect(Update update, Object context) {
        JsqlParserAdapter
                .processWithItemsList(update.getWithItemsList(), withItem -> processSelectBody(withItem, context));
        processUpdateSetSubSelect(update.getUpdateSets(), context);
        processSelectExpression(update.getWhere(), context);
    }

    /**
     * 先处理 WITH 中的 SELECT，再处理 WHERE 中的 SELECT。目标表的 WHERE 条件由子类追加。 <pre>{@code
     * WITH expired AS (SELECT id FROM account WHERE active = 0)
     * DELETE FROM employee WHERE account_id IN (SELECT id FROM expired)
     * }</pre>
     *
     * @param delete 待处理的 DELETE 语句
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processDeleteSubSelect(Delete delete, Object context) {
        JsqlParserAdapter
                .processWithItemsList(delete.getWithItemsList(), withItem -> processSelectBody(withItem, context));
        processSelectExpression(delete.getWhere(), context);
    }

    /**
     * 处理赋值等号右侧的子查询。例如 {@code SET quota = (SELECT MAX(amount) FROM allowance)}， 或
     * {@code ON DUPLICATE KEY UPDATE quota = (SELECT MAX(amount) FROM allowance)}。
     *
     * @param updateSets 赋值列表，可以为 {@code null}
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processUpdateSetSubSelect(List<UpdateSet> updateSets, Object context) {
        if (updateSets != null) {
            updateSets.forEach(set -> set.getValues().forEach(value -> processSelectExpression(value, context)));
        }
    }

    /**
     * 将单表的过滤条件与原条件通过 AND 合并。例如将 {@code WHERE id = 2} 改为 {@code WHERE id = 2 AND tenant_id = 1}。
     *
     * @param table 待过滤的表
     * @param where 原 WHERE 条件，可以为 {@code null}
     * @param context SQL 改写上下文，原样传给子类
     * @return 合并后的条件。子类未提供过滤条件时返回原条件
     */
    protected Expression andExpression(Table table, Expression where, final Object context) {
        //获得where条件表达式
        final Expression expression = buildTableExpression(table, where, context);
        if (expression == null) {
            return where;
        }
        if (where != null) {
            if (isLowPrecedence(where)) {
                return appendExpression(JsqlParserAdapter.wrap(where), expression);
            } else {
                return appendExpression(where, expression);
            }
        }
        return expression;
    }

    /**
     * 先遍历 SELECT 列表、WHERE、HAVING 和 ORDER BY 中的子查询，再处理 FROM 和 JOIN。 例如 {@code FROM a LEFT JOIN b ON a.id = b.a_id}，b
     * 的过滤条件追加到 ON，a 的过滤条件追加到 WHERE。
     *
     * @param plainSelect 当前查询
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processPlainSelect(final PlainSelect plainSelect, final Object context) {
        //#3087 github
        List<SelectItem<?>> selectItems = plainSelect.getSelectItems();
        if (CollectionUtils.isNotEmpty(selectItems)) {
            selectItems.forEach(selectItem -> processSelectItem(selectItem, context));
        }

        // 处理 where 中的子查询
        Expression where = plainSelect.getWhere();
        processWhereSubSelect(where, context);
        processSelectExpression(plainSelect.getHaving(), context);
        if (CollectionUtils.isNotEmpty(plainSelect.getOrderByElements())) {
            plainSelect.getOrderByElements().forEach(order -> processSelectExpression(order.getExpression(), context));
        }

        // 处理 fromItem
        FromItem fromItem = plainSelect.getFromItem();
        List<Table> list = processFromItem(fromItem, context);
        List<Table> mainTables = new ArrayList<>(list);

        // 处理 join
        List<Join> joins = plainSelect.getJoins();
        if (CollectionUtils.isNotEmpty(joins)) {
            processJoins(mainTables, joins, context);
        }

        // 当有 mainTable 时，进行 where 条件追加
        if (CollectionUtils.isNotEmpty(mainTables)) {
            plainSelect.setWhere(builderExpression(where, mainTables, context));
        }
    }

    /**
     * 处理 FROM 来源并收集需要在当前层追加条件的表。派生表查询在自身层级处理。
     */
    private List<Table> processFromItem(FromItem fromItem, final Object context) {
        List<Table> mainTables = new ArrayList<>();
        // 无 join 时的处理逻辑
        if (fromItem instanceof Table) {
            Table fromTable = (Table) fromItem;
            mainTables.add(fromTable);
        } else if (fromItem instanceof ParenthesedFromItem) {
            // SubJoin 类型则还需要添加上 where 条件
            List<Table> tables = processSubJoin((ParenthesedFromItem) fromItem, context);
            mainTables.addAll(tables);
        } else {
            // 处理下 fromItem
            processOtherFromItem(fromItem, context);
        }
        return mainTables;
    }

    /**
     * 处理 {@code WHERE id IN (SELECT account_id FROM employee)} 中括号内的 SELECT。
     *
     * @param where 原 WHERE 条件，可以为 {@code null}
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processWhereSubSelect(Expression where, final Object context) {
        processSelectExpression(where, context);
    }

    /**
     * 处理 {@code SELECT id, (SELECT MAX(amount) FROM allowance) FROM employee} 中的第二个查询列。
     *
     * @param selectItem 当前投影项
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processSelectItem(SelectItem selectItem, final Object context) {
        processSelectExpression(selectItem.getExpression(), context);
    }

    /**
     * 遍历表达式中的函数和子查询。遇到 SELECT 时，交给查询遍历逻辑继续处理。
     *
     * @param expression 待遍历的表达式，可以为 {@code null}
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processSelectExpression(Expression expression, final Object context) {
        if (expression == null) {
            return;
        }
        JsqlParserAdapter.visitExpression(
                expression, select -> processSelectBody(select, context),
                function -> processFunction(function, context));
    }

    /**
     * 递归处理函数参数。例如 {@code COALESCE((SELECT MAX(amount) FROM allowance), 0)} 中的 SELECT。
     *
     * @param function 待遍历的函数
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processFunction(Function function, final Object context) {
        ExpressionList<?> parameters = function.getParameters();
        if (parameters != null) {
            parameters.forEach(expression -> processSelectExpression(expression, context));
        }
    }

    /**
     * 在派生表内部处理来源查询，例如 {@code FROM (SELECT id FROM employee) e} 中的 SELECT。
     *
     * @param fromItem 表来源
     * @param context SQL 改写上下文，原样传给子类
     */
    protected void processOtherFromItem(FromItem fromItem, final Object context) {
        // 去除括号
        while (fromItem instanceof ParenthesedFromItem) {
            fromItem = ((ParenthesedFromItem) fromItem).getFromItem();
        }
        if (fromItem instanceof ParenthesedSelect) {
            Select subSelect = (Select) fromItem;
            processSelectBody(subSelect, context);
        }
    }

    /**
     * 处理括号内的 FROM 和 JOIN，返回仍需在外层追加条件的表。 只展开没有 JOIN 的括号层，保留各层的连接关系。
     */
    private List<Table> processSubJoin(ParenthesedFromItem subJoin, final Object context) {
        while (subJoin.getJoins() == null && subJoin.getFromItem() instanceof ParenthesedFromItem) {
            subJoin = (ParenthesedFromItem) subJoin.getFromItem();
        }
        List<Table> tableList = processFromItem(subJoin.getFromItem(), context);
        List<Table> mainTables = new ArrayList<>(tableList);
        if (subJoin.getJoins() != null) {
            processJoins(mainTables, subJoin.getJoins(), context);
        }
        return mainTables;
    }

    /**
     * 依次处理 JOIN 的来源和 ON 表达式，将适用的表条件追加到 ON。
     *
     * @param mainTables 待在 WHERE 中追加条件的主表列表，会随连接类型更新
     * @param joins 当前层级的 JOIN 列表
     * @param context SQL 改写上下文，原样传给子类
     * @return 更新后的主表列表
     */
    private List<Table> processJoins(List<Table> mainTables, List<Join> joins, final Object context) {
        // join 表达式中最终的主表
        Table mainTable = null;
        // 当前 join 的左表
        Table leftTable = null;

        if (mainTables.size() == 1) {
            mainTable = mainTables.get(0);
            leftTable = mainTable;
        }

        //对于 on 表达式写在最后的 join，需要记录下前面多个 on 的表名
        Deque<PendingJoin> onTableDeque = new ArrayDeque<>();
        for (Join join : joins) {
            // 先处理原有 ON 中的子查询，避免再次遍历插件追加的条件。
            join.getOnExpressions().forEach(on -> processSelectExpression(on, context));
            FromItem joinItem = JsqlParserAdapter.getJoinFromItem(join);

            // 获取当前 join 的表，subJoint 可以看作是一张表
            List<Table> joinTables = null;
            if (joinItem instanceof Table) {
                joinTables = new ArrayList<>();
                joinTables.add((Table) joinItem);
            } else if (joinItem instanceof ParenthesedFromItem) {
                joinTables = processSubJoin((ParenthesedFromItem) joinItem, context);
            }

            if (joinTables != null && !joinTables.isEmpty()) {

                // 无需匹配 ON 的连接，保留两侧表供后续 ON 或 WHERE 追加条件。
                if (join.isSimple() || (join.isCross() && join.getOnExpressions().isEmpty()) || isInnerUsingJoin(join)
                        || isNaturalInnerJoin(join)) {
                    mainTables.addAll(joinTables);
                    leftTable = joinTables.get(0);
                    continue;
                }

                // 当前表是否忽略
                Table joinTable = joinTables.get(0);

                List<Table> onTables = null;
                // 如果不要忽略，且是右连接，则记录下当前表
                if (join.isRight()) {
                    onTables = mainTables.isEmpty()
                            ? (leftTable == null ? null : Collections.singletonList(leftTable))
                            : new ArrayList<>(mainTables);
                    mainTable = joinTable;
                    mainTables.clear();
                    mainTables.addAll(joinTables);
                } else if (join.isInner()) {
                    onTables = new ArrayList<>(mainTables);
                    onTables.addAll(joinTables);
                    mainTable = null;
                    mainTables.clear();
                } else {
                    onTables = new ArrayList<>(joinTables);
                }

                if (mainTable != null && !mainTables.contains(mainTable)) {
                    mainTables.add(mainTable);
                }

                // 获取 join 尾缀的 on 表达式列表
                Collection<Expression> originOnExpressions = join.getOnExpressions();
                // 正常 join on 表达式只有一个，立刻处理
                if (originOnExpressions.size() == 1 && onTables != null) {
                    List<Expression> onExpressions = new LinkedList<>();
                    onExpressions.add(builderExpression(originOnExpressions.iterator().next(), onTables, context));
                    join.setOnExpressions(onExpressions);
                    leftTable = mainTable == null ? joinTable : mainTable;
                    continue;
                }
                // 等待后置 ON，同时记住当前主表的末尾，以便按原顺序补回无 ON 的表。
                Table previous = mainTables.isEmpty() ? null : mainTables.get(mainTables.size() - 1);
                onTableDeque.push(new PendingJoin(onTables, isOuterJoin(join), previous));
                // 尾缀多个 on 表达式的时候统一处理
                if (originOnExpressions.size() > 1) {
                    Collection<Expression> onExpressions = new LinkedList<>();
                    for (Expression originOnExpression : originOnExpressions) {
                        PendingJoin pending = onTableDeque.poll();
                        if (pending == null || CollectionUtils.isEmpty(pending.tables)) {
                            onExpressions.add(originOnExpression);
                        } else {
                            onExpressions.add(builderExpression(originOnExpression, pending.tables, context));
                        }
                    }
                    join.setOnExpressions(onExpressions);
                }
                leftTable = joinTable;
            } else {
                processOtherFromItem(joinItem, context);
                leftTable = null;
            }
        }

        // 未匹配到 ON 的内连接改在 WHERE 过滤，外连接的条件不能移入 WHERE。
        for (PendingJoin pending : onTableDeque) {
            if (!pending.outer) {
                mainTables.addAll(mainTables.indexOf(pending.previous) + 1, pending.tables);
            }
        }
        return mainTables;
    }

    @RequiredArgsConstructor
    private static class PendingJoin {

        private final List<Table> tables;
        private final boolean outer;
        private final Table previous;
    }

    private boolean isOuterJoin(Join join) {
        return join.isLeft() || join.isRight() || join.isFull() || join.isOuter();
    }

    private boolean isNaturalInnerJoin(Join join) {
        return join.isNatural() && !isOuterJoin(join);
    }

    /**
     * 判断连接是否为带 USING 的内连接。将涉及的表留给后续 ON 或 WHERE 处理，可保留 USING 对同名列的合并。
     */
    private boolean isInnerUsingJoin(Join join) {
        return CollectionUtils.isNotEmpty(join.getUsingColumns()) && !isOuterJoin(join) && !join.isCross()
                && !join.isNatural();
    }

    /**
     * 逐表构建过滤条件并通过 AND 合并，再与原 WHERE 或 ON 条件合并。
     *
     * @param currentExpression 原 WHERE 或 ON 条件，可以为 {@code null}
     * @param tables 待追加过滤条件的表
     * @param context SQL 改写上下文，原样传给子类
     * @return 合并后的条件。没有新增过滤条件时返回原条件
     */
    protected Expression builderExpression(Expression currentExpression, List<Table> tables, final Object context) {
        // 没有表需要处理直接返回
        if (CollectionUtils.isEmpty(tables)) {
            return currentExpression;
        }
        // 构造每张表的条件
        List<Expression> expressions = tables.stream()
                .map(item -> buildTableExpression(item, currentExpression, context)).filter(Objects::nonNull)
                .collect(Collectors.toList());

        // 没有表需要处理直接返回
        if (CollectionUtils.isEmpty(expressions)) {
            return currentExpression;
        }

        // 注入的表达式
        Expression injectExpression = expressions.get(0);
        // 如果有多表，则用 and 连接
        if (expressions.size() > 1) {
            for (int i = 1; i < expressions.size(); i++) {
                injectExpression = new AndExpression(groupForAnd(injectExpression), groupForAnd(expressions.get(i)));
            }
        }

        if (currentExpression == null) {
            return injectExpression;
        }
        if (isLowPrecedence(currentExpression)) {
            return appendExpression(JsqlParserAdapter.wrap(currentExpression), injectExpression);
        } else {
            return appendExpression(currentExpression, injectExpression);
        }
    }

    /**
     * 判断表达式与 AND 合并前是否需要加括号，以保留 OR 和 XOR 原有的求值顺序。
     *
     * @param expression 待判断的表达式
     * @return 优先级低于 AND 时返回 {@code true}
     */
    protected boolean isLowPrecedence(Expression expression) {
        return expression instanceof OrExpression || expression instanceof XorExpression;
    }

    /**
     * 将原条件与新增条件通过 AND 合并，并按配置决定新增条件的位置。
     *
     * @param currentExpression 原 WHERE 或 ON 条件
     * @param injectExpression 新增过滤条件
     * @return 合并后的条件
     * @since 3.5.11
     */
    protected Expression appendExpression(Expression currentExpression, Expression injectExpression) {
        currentExpression = groupForAnd(currentExpression);
        injectExpression = groupForAnd(injectExpression);
        if (ExpressionAppendMode.LAST == expressionAppendMode || expressionAppendMode == null) {
            return new AndExpression(currentExpression, injectExpression);
        } else {
            return new AndExpression(injectExpression, currentExpression);
        }
    }

    /**
     * 为优先级低于 AND 的表达式加括号。
     */
    private Expression groupForAnd(Expression expression) {
        return isLowPrecedence(expression) ? JsqlParserAdapter.wrap(expression) : expression;
    }

    /**
     * 由子类为当前表生成过滤条件。
     *
     * @param table 待过滤的表
     * @param where 原 WHERE 或 ON 条件，可以为 {@code null}
     * @param context SQL 改写上下文，具体类型由子类约定
     * @return 要追加的过滤条件。返回 {@code null} 时跳过当前表
     */
    public abstract Expression buildTableExpression(final Table table, final Expression where, final Object context);
}
