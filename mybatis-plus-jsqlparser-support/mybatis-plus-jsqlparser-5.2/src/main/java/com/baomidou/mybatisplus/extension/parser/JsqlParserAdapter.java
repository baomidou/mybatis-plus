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
package com.baomidou.mybatisplus.extension.parser;

import net.sf.jsqlparser.expression.*;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.statement.select.*;
import net.sf.jsqlparser.util.deparser.ExpressionDeParser;
import net.sf.jsqlparser.util.deparser.SelectDeParser;

import java.util.List;
import java.util.function.Consumer;

/**
 * 编译期 AST 适配：保留本模块 JSqlParser 版本的节点和访问器语义。
 */
public final class JsqlParserAdapter {

    private JsqlParserAdapter() {
    }

    public static Expression wrap(Expression expression) {
        return new ParenthesedExpressionList<>(expression);
    }

    public static boolean isParenthesized(Expression expression) {
        return expression instanceof ParenthesedExpressionList;
    }

    public static Expression unwrap(Expression expression) {
        return ((ParenthesedExpressionList<?>) expression).get(0);
    }

    public static FromItem getJoinFromItem(Join join) {
        return join.getFromItem();
    }

    public static void processWithItems(Select select, Consumer<Select> consumer) {
        processWithItemsList(select.getWithItemsList(), consumer);
    }

    /**
     * 仅遍历 WITH 列表中的 SELECT 定义，不处理修改数据的语句体。
     */
    public static void processWithItemsList(List<WithItem<?>> withItems, Consumer<Select> consumer) {
        if (withItems != null) {
            withItems.forEach(withItem -> {
                if (withItem.getParenthesedStatement() instanceof ParenthesedSelect) {
                    consumer.accept(withItem.getSelect());
                }
            });
        }
    }

    /**
     * 生成用于 JDBC 执行的 SELECT。保留占位符，并按输出顺序把原节点交给调用方， 便于用节点在原 SQL 中的索引重建参数映射。
     */
    public static String deparseSelect(PlainSelect select, Consumer<JdbcParameter> parameterConsumer) {
        StringBuilder sql = new StringBuilder();
        ExpressionDeParser deParser = createParameterDeParser(sql, parameter -> {
            parameterConsumer.accept(parameter);
            return parameter.toString();
        });
        select.accept(deParser.getSelectVisitor(), null);
        return sql.toString();
    }

    /**
     * 生成用于展示的表达式文本。只对 JDBC 参数节点调用渲染函数， 字符串字面量或标识符中的问号仍由解析器原样输出。
     */
    public static String deparseExpression(Expression expression,
            java.util.function.Function<JdbcParameter, String> parameterRenderer) {
        StringBuilder sql = new StringBuilder();
        expression.accept(createParameterDeParser(sql, parameterRenderer), null);
        return sql.toString();
    }

    /**
     * 让表达式和 SELECT 共用同一个输出缓冲区和占位符处理逻辑。
     */
    private static ExpressionDeParser createParameterDeParser(StringBuilder sql,
            java.util.function.Function<JdbcParameter, String> parameterRenderer) {
        ExpressionDeParser expressionDeParser = new ExpressionDeParser(null, sql) {

            @Override
            public <S> StringBuilder visit(JdbcParameter parameter, S context) {
                return sql.append(parameterRenderer.apply(parameter));
            }
        };
        // 表达式里的子查询也使用同一个表达式访问器，避免漏掉子查询参数。
        expressionDeParser.setSelectVisitor(new SelectDeParser(expressionDeParser, sql));
        return expressionDeParser;
    }

    public static void visitExpression(Expression expression, Consumer<Select> selectConsumer,
            Consumer<Function> functionConsumer) {
        expression.accept(new ExpressionVisitorAdapter<Void>() {

            @Override
            public <S> Void visit(ParenthesedSelect select, S context) {
                selectConsumer.accept(select);
                return null;
            }

            @Override
            public <S> Void visit(Select select, S context) {
                selectConsumer.accept(select);
                return null;
            }

            @Override
            public <S> Void visit(AnyComparisonExpression anyComparisonExpression, S context) {
                if (anyComparisonExpression.getSelect() != null) {
                    selectConsumer.accept(anyComparisonExpression.getSelect());
                }
                return null;
            }

            @Override
            public <S> Void visit(AnalyticExpression analyticExpression, S context) {
                visitIfPresent(analyticExpression.getExpression(), context);
                visitIfPresent(analyticExpression.getDefaultValue(), context);
                visitIfPresent(analyticExpression.getOffset(), context);
                if (analyticExpression.getKeep() != null) {
                    visitOrderBy(analyticExpression.getKeep().getOrderByElements(), context);
                }
                visitIfPresent(analyticExpression.getFilterExpression(), context);
                visitOrderBy(analyticExpression.getFuncOrderBy(), context);
                if (analyticExpression.getHavingClause() != null) {
                    visitIfPresent(analyticExpression.getHavingClause().getExpression(), context);
                }
                Limit limit = analyticExpression.getLimit();
                if (limit != null) {
                    visitIfPresent(limit.getOffset(), context);
                    visitIfPresent(limit.getRowCount(), context);
                    visitIfPresent(limit.getByExpressions(), context);
                }

                WindowDefinition window = analyticExpression.getWindowDefinition();
                if (window != null) {
                    visitIfPresent(window.getPartitionExpressionList(), context);
                    visitOrderBy(window.getOrderByElements(), context);
                    visitWindowElement(window.getWindowElement(), context);
                }
                return null;
            }

            @Override
            public <S> Void visit(Function function, S context) {
                functionConsumer.accept(function);
                return null;
            }

            @Override
            public <S> Void visit(TrimFunction trimFunction, S context) {
                return visitExpressions(
                        trimFunction, context, trimFunction.getExpression(), trimFunction.getFromExpression());
            }

            @Override
            public <S> Void visit(TranscodingFunction transcodingFunction, S context) {
                return visitExpressions(transcodingFunction, context, transcodingFunction.getExpression());
            }

            private <S> void visitOrderBy(List<OrderByElement> elements, S context) {
                if (elements != null) {
                    for (OrderByElement element : elements) {
                        if (element != null) {
                            visitIfPresent(element.getExpression(), context);
                        }
                    }
                }
            }

            private <S> void visitWindowElement(WindowElement element, S context) {
                if (element != null) {
                    WindowRange range = element.getRange();
                    if (range != null) {
                        visitWindowOffset(range.getStart(), context);
                        visitWindowOffset(range.getEnd(), context);
                    }
                    visitWindowOffset(element.getOffset(), context);
                }
            }

            private <S> void visitWindowOffset(WindowOffset offset, S context) {
                if (offset != null) {
                    visitIfPresent(offset.getExpression(), context);
                }
            }

            private <S> void visitIfPresent(Expression expression, S context) {
                if (expression != null) {
                    expression.accept(this, context);
                }
            }
        }, null);
    }
}
