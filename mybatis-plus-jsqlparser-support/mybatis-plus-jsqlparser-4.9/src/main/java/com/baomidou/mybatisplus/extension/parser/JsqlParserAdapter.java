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
        return new Parenthesis(expression);
    }

    public static boolean isParenthesized(Expression expression) {
        return expression instanceof Parenthesis;
    }

    public static Expression unwrap(Expression expression) {
        return ((Parenthesis) expression).getExpression();
    }

    public static FromItem getJoinFromItem(Join join) {
        return join.getFromItem();
    }

    public static void processWithItems(Select select, Consumer<Select> consumer) {
        processWithItemsList(select.getWithItemsList(), consumer);
    }

    /**
     * 遍历 WITH 列表中的 SELECT 定义。
     */
    public static void processWithItemsList(List<WithItem> withItems, Consumer<Select> consumer) {
        if (withItems != null) {
            withItems.forEach(consumer);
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
        select.accept(deParser.getSelectVisitor());
        return sql.toString();
    }

    /**
     * 生成用于展示的表达式文本。只对 JDBC 参数节点调用渲染函数， 字符串字面量或标识符中的问号仍由解析器原样输出。
     */
    public static String deparseExpression(Expression expression,
            java.util.function.Function<JdbcParameter, String> parameterRenderer) {
        StringBuilder sql = new StringBuilder();
        expression.accept(createParameterDeParser(sql, parameterRenderer));
        return sql.toString();
    }

    /**
     * 让表达式和 SELECT 共用同一个输出缓冲区和占位符处理逻辑。
     */
    private static ExpressionDeParser createParameterDeParser(StringBuilder sql,
            java.util.function.Function<JdbcParameter, String> parameterRenderer) {
        ExpressionDeParser expressionDeParser = new ExpressionDeParser(null, sql) {

            @Override
            public void visit(JdbcParameter parameter) {
                sql.append(parameterRenderer.apply(parameter));
            }
        };
        // 表达式里的子查询也使用同一个表达式访问器，避免漏掉子查询参数。
        expressionDeParser.setSelectVisitor(new SelectDeParser(expressionDeParser, sql));
        return expressionDeParser;
    }

    public static void visitExpression(Expression expression, Consumer<Select> selectConsumer,
            Consumer<Function> functionConsumer) {
        expression.accept(new ExpressionVisitorAdapter() {

            @Override
            public void visit(ParenthesedSelect select) {
                selectConsumer.accept(select);
            }

            @Override
            public void visit(Select select) {
                selectConsumer.accept(select);
            }

            @Override
            public void visit(AnyComparisonExpression anyComparisonExpression) {
                if (anyComparisonExpression.getSelect() != null) {
                    selectConsumer.accept(anyComparisonExpression.getSelect());
                }
            }

            @Override
            public void visit(AnalyticExpression analyticExpression) {
                visitIfPresent(analyticExpression.getExpression());
                visitIfPresent(analyticExpression.getDefaultValue());
                visitIfPresent(analyticExpression.getOffset());
                if (analyticExpression.getKeep() != null) {
                    visitOrderBy(analyticExpression.getKeep().getOrderByElements());
                }
                visitIfPresent(analyticExpression.getFilterExpression());
                visitOrderBy(analyticExpression.getFuncOrderBy());

                WindowDefinition window = analyticExpression.getWindowDefinition();
                if (window != null) {
                    visitIfPresent(window.getPartitionExpressionList());
                    visitOrderBy(window.getOrderByElements());
                    visitWindowElement(window.getWindowElement());
                }
            }

            @Override
            public void visit(Function function) {
                functionConsumer.accept(function);
            }

            @Override
            public void visit(TrimFunction trimFunction) {
                visitIfPresent(trimFunction.getExpression());
                visitIfPresent(trimFunction.getFromExpression());
            }

            @Override
            public void visit(TranscodingFunction transcodingFunction) {
                visitIfPresent(transcodingFunction.getExpression());
            }

            private void visitOrderBy(List<OrderByElement> elements) {
                if (elements != null) {
                    for (OrderByElement element : elements) {
                        if (element != null) {
                            visitIfPresent(element.getExpression());
                        }
                    }
                }
            }

            private void visitWindowElement(WindowElement element) {
                if (element != null) {
                    WindowRange range = element.getRange();
                    if (range != null) {
                        visitWindowOffset(range.getStart());
                        visitWindowOffset(range.getEnd());
                    }
                    visitWindowOffset(element.getOffset());
                }
            }

            private void visitWindowOffset(WindowOffset offset) {
                if (offset != null) {
                    visitIfPresent(offset.getExpression());
                }
            }

            private void visitIfPresent(Expression expression) {
                if (expression != null) {
                    expression.accept(this);
                }
            }
        });
    }
}
