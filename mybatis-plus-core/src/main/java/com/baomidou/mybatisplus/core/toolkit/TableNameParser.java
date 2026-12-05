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
package com.baomidou.mybatisplus.core.toolkit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * SQL 表名解析
 * <p>
 * <a href="https://github.com/mnadeem/sql-table-name-parser">sql-table-name-parser</a>
 * <p>
 * Ultra light, Ultra fast parser to extract table name out SQLs, supports oracle dialect SQLs as well. <br>
 * USE: new TableNameParser(sql).tables()
 *
 * @author Nadeem Mohammad, hcl
 * @since 2019-04-22
 */
public final class TableNameParser {

    private static final String TOKEN_SET = "set";
    private static final String TOKEN_OF = "of";
    private static final String TOKEN_DUAL = "dual";
    private static final String TOKEN_AS = "as";
    private static final String IGNORE = "ignore";
    private static final String TOKEN_DELETE = "delete";
    private static final String TOKEN_UPDATE = "update";
    private static final String TOKEN_CREATE = "create";
    private static final String TOKEN_INDEX = "index";

    private static final String KEYWORD_JOIN = "join";
    private static final String KEYWORD_INTO = "into";
    private static final String KEYWORD_TABLE = "table";
    private static final String KEYWORD_FROM = "from";
    private static final String KEYWORD_USING = "using";
    private static final String KEYWORD_UPDATE = "update";
    private static final String KEYWORD_STRAIGHT_JOIN = "straight_join";
    private static final String KEYWORD_DUPLICATE = "duplicate";
    private static final String KEYWORD_WHERE = "where";

    private static final List<String> concerned = Arrays
            .asList(KEYWORD_TABLE, KEYWORD_INTO, KEYWORD_JOIN, KEYWORD_USING, KEYWORD_UPDATE, KEYWORD_STRAIGHT_JOIN);
    private static final List<String> ignored = Arrays.asList(StringPool.LEFT_BRACKET, TOKEN_SET, TOKEN_OF, TOKEN_DUAL);

    /**
     * 索引类型
     *
     * @since 3.5.11
     */
    private static final Set<String> INDEX_TYPES = new HashSet<>(
            Arrays.asList("UNIQUE", "FULLTEXT", "SPATIAL", "CLUSTERED", "NONCLUSTERED"));

    // SQL Server 省略 WITH 时可单独使用的表提示。
    private static final Set<String> LEGACY_TABLE_HINTS = new HashSet<>(Arrays.asList(
            "NOLOCK", "READUNCOMMITTED", "UPDLOCK", "REPEATABLEREAD", "SERIALIZABLE", "READCOMMITTED", "TABLOCK",
            "TABLOCKX", "PAGLOCK", "ROWLOCK", "NOWAIT", "READPAST", "XLOCK", "SNAPSHOT", "NOEXPAND"));

    /**
     * 从 SQL 语句中提取出 所有的 SQL Token
     * <p>
     * 分词时把引号内的内容当作一个整体：单引号字符串、双引号 / 反引号 / 方括号标识符 里的 {@code ,} {@code (} {@code )} 都不是分隔符，否则派生表里的字符串字面量 （如
     * {@code '('}）会干扰括号匹配，带引号别名里的逗号（如 {@code "a,b"}）会被 当成表分隔符。
     *
     * @param sql SQL
     * @return 语句
     */
    private List<SqlToken> fetchAllTokens(String sql) {
        List<SqlToken> tokens = new ArrayList<>();
        int length = sql.length();
        int index = 0;
        while (index < length) {
            char current = sql.charAt(index);
            if (isLineCommentStart(sql, index)) {
                int end = sql.indexOf('\n', index);
                index = end == -1 ? length : end;
                continue;
            }
            if (isBlockCommentStart(sql, index)) {
                int end = sql.indexOf("*/", index + 2);
                index = end == -1 ? length : end + 2;
                continue;
            }
            if (Character.isWhitespace(current) || current == ';') {
                index++;
                continue;
            }
            if (current == ',' || current == '(' || current == ')') {
                tokens.add(new SqlToken(index, index + 1, sql.substring(index, index + 1)));
                index++;
                continue;
            }
            int start = index;
            while (index < length) {
                char tokenChar = sql.charAt(index);
                if (Character.isWhitespace(tokenChar) || tokenChar == ';' || tokenChar == ',' || tokenChar == '('
                        || tokenChar == ')' || isLineCommentStart(sql, index) || isBlockCommentStart(sql, index)) {
                    break;
                }
                if (isQuoteStart(tokenChar)) {
                    index = skipQuoted(sql, index);
                    continue;
                }
                index++;
            }
            tokens.add(new SqlToken(start, index, sql.substring(start, index)));
        }
        return tokens;
    }

    private static boolean isLineCommentStart(String sql, int index) {
        return sql.charAt(index) == '-' && index + 1 < sql.length() && sql.charAt(index + 1) == '-';
    }

    private static boolean isBlockCommentStart(String sql, int index) {
        return sql.charAt(index) == '/' && index + 1 < sql.length() && sql.charAt(index + 1) == '*';
    }

    private static boolean isQuoteStart(char value) {
        return value == '\'' || value == '"' || value == '`' || value == '[';
    }

    /**
     * 跳过一个引号括起来的片段，返回它之后的位置。引号内连续出现两次闭合引号 （如 {@code ''}）是转义，不结束该片段。
     */
    private static int skipQuoted(String sql, int start) {
        char open = sql.charAt(start);
        char close = open == '[' ? ']' : open;
        int index = start + 1;
        while (index < sql.length()) {
            if (sql.charAt(index) == close) {
                if (index + 1 < sql.length() && sql.charAt(index + 1) == close) {
                    index += 2;
                    continue;
                }
                return index + 1;
            }
            index++;
        }
        return index;
    }

    private final List<SqlToken> tokens;

    /**
     * 从 SQL 中提取表名称
     *
     * @param sql 需要解析的 SQL 语句
     */
    public TableNameParser(String sql) {
        tokens = fetchAllTokens(sql);
    }

    /**
     * 接受一个新的访问者，并访问当前 SQL 的表名称
     * <p>
     * 现在我们改成了访问者模式，不在对以前的 SQL 做改动 <br>
     * 同时，你可以方便的获得表名位置的索引
     *
     * @param visitor 按表名在 SQL 中出现的顺序访问
     */
    public void accept(TableNameVisitor visitor) {
        if (tokens.isEmpty()) {
            return;
        }
        int index = 0;
        String first = tokens.get(index).getValue();
        if (isOracleSpecialDelete(first, tokens, index)) {
            visitNameToken(safeGetToken(index + 1), visitor);
        } else if (isCreateIndex(first, tokens, index)) {
            String value = tokens.get(index + 4).getValue();
            if ("ON".equalsIgnoreCase(value)) {
                visitNameToken(safeGetToken(index + 5), visitor);
            } else {
                visitNameToken(safeGetToken(index + 4), visitor);
            }
        } else if (isCreateTableIfNotExist(first, tokens, index)) {
            visitNameToken(safeGetToken(index + 5), visitor);
        } else {
            // 外层 FROM 可能先找到后续表项，统一按 SQL 偏移回调。
            List<SqlToken> names = new ArrayList<>();
            TableNameVisitor collect = names::add;
            while (hasMoreTokens(tokens, index)) {
                String current = tokens.get(index++).getValue();
                if (isFromToken(current)) {
                    processFromToken(tokens, index, collect);
                } else if (isOnDuplicateKeyUpdate(current, index)) {
                    index = skipDuplicateKeyUpdateIndex(index);
                } else if (concerned.contains(current.toLowerCase(Locale.ROOT))) {
                    if (hasMoreTokens(tokens, index)) {
                        SqlToken next = tokens.get(index++);
                        if (TOKEN_UPDATE.equalsIgnoreCase(current) && IGNORE.equalsIgnoreCase(next.getValue())) {
                            if (!hasMoreTokens(tokens, index)) {
                                break;
                            }
                            next = tokens.get(index++);
                        }
                        visitNameToken(next, collect);
                        // MERGE 语句里的 UPDATE 直接跟 SET（WHEN MATCHED THEN UPDATE SET ...），没有表列表；
                        // UPDATE (SELECT ...) t SET ... 的括号内容交给主循环里的 FROM / JOIN 处理。
                        // 逗号表列表只就地补收，不动主循环下标，否则后面的 JOIN 与子查询 FROM 会被整段跳过。
                        if (TOKEN_UPDATE.equalsIgnoreCase(current) && !TOKEN_SET.equalsIgnoreCase(next.getValue())
                                && !StringPool.LEFT_BRACKET.equals(next.getValue())) {
                            collectUpdateTableList(tokens, index, collect);
                        }
                    }
                }
            }
            // MySQL 多表删除：DELETE 与顶层 FROM 之间的删除目标也要回调，否则动态表名只改 FROM 一侧，
            // 生成 DELETE t_order FROM t_order_r 这种目标与表不一致的 SQL。目标是别名时（DELETE o FROM t_order o）
            // 与 FROM 上报表名对不上，自然被跳过。
            if (TOKEN_DELETE.equalsIgnoreCase(first)) {
                for (SqlToken target : deleteTargets(tokens)) {
                    if (containsTableName(names, target)) {
                        visitNameToken(target, collect);
                    }
                }
            }
            Collections.sort(names);
            names.forEach(visitor::visit);
        }
    }

    /**
     * 安全访问获取SqlToken
     *
     * @param index 索引
     * @return 超出索引返回 null，否则返回SqlToken
     * @since 3.5.11
     */
    private SqlToken safeGetToken(int index) {
        return index < tokens.size() ? tokens.get(index) : null;
    }

    /**
     * 表名访问器
     */
    public interface TableNameVisitor {

        /**
         * @param name 表示表名称的 token
         */
        void visit(SqlToken name);
    }

    /**
     * 如果是 DELETE 后面紧跟的不是 FROM 或者 * ,则 返回 true
     *
     * @param current 当前的 token
     * @param tokens token 列表
     * @param index 索引
     * @return 判断是不是 Oracle 特殊的删除手法
     */
    private static boolean isOracleSpecialDelete(String current, List<SqlToken> tokens, int index) {
        if (TOKEN_DELETE.equalsIgnoreCase(current)) {
            if (hasMoreTokens(tokens, index + 1)) {
                String next = tokens.get(index + 1).getValue();
                // 顶层出现 FROM 的是 MySQL 的多表删除（DELETE t1, t2 FROM ... / DELETE t1 FROM ...），
                // 要按普通语句继续解析，否则只会报出 DELETE 后面的别名或第一张表。
                // 子查询里的 FROM 处于括号内，不影响这里的判断。
                return !KEYWORD_FROM.equalsIgnoreCase(next) && !StringPool.ASTERISK.equals(next)
                        && !hasTopLevelFrom(tokens, index + 1);
            }
        }
        return false;
    }

    /**
     * 补收 UPDATE 逗号表列表里的表名（{@code UPDATE t1, t2 SET ...}）。
     * <p>
     * 只在上报第一张表之后补收逗号后面的表项，不推进主循环下标：JOIN、子查询 FROM 仍由主循环解析。
     * 逗号后面是派生表时（{@code UPDATE t1, (SELECT ...) t SET ...}），括号内容交给主循环， 括号后面的隐式别名也不能当成表名上报。
     *
     * @param tokens token 列表
     * @param index 当前下标（紧跟第一张表或它的别名）
     * @param visitor 表名访问器
     */
    private static void collectUpdateTableList(List<SqlToken> tokens, int index, TableNameVisitor visitor) {
        int depth = 0;
        while (hasMoreTokens(tokens, index)) {
            String value = tokens.get(index).getValue();
            if (StringPool.LEFT_BRACKET.equals(value)) {
                depth++;
                index++;
                continue;
            }
            if (StringPool.RIGHT_BRACKET.equals(value)) {
                depth--;
                index++;
                continue;
            }
            if (TOKEN_SET.equalsIgnoreCase(value) || KEYWORD_WHERE.equalsIgnoreCase(value)) {
                return;
            }
            if (depth > 0 || !StringPool.COMMA.equals(value)) {
                index++;
                continue;
            }
            // 逗号后面是下一张表：可能是派生表，也可能带 AS 或隐式别名。
            index++;
            if (!hasMoreTokens(tokens, index)) {
                return;
            }
            String next = tokens.get(index).getValue();
            if (StringPool.LEFT_BRACKET.equals(next)) {
                index = skipTableAlias(tokens, skipParenthesized(tokens, index));
                continue;
            }
            if (TOKEN_SET.equalsIgnoreCase(next) || KEYWORD_WHERE.equalsIgnoreCase(next)
                    || KEYWORD_JOIN.equalsIgnoreCase(next) || KEYWORD_STRAIGHT_JOIN.equalsIgnoreCase(next)) {
                // 逗号后面没有表名，不是合法的表列表，交给主循环兜底
                continue;
            }
            visitNameToken(tokens.get(index), visitor);
            index = skipTableAlias(tokens, index + 1);
        }
    }

    /**
     * 跳过表名后面的别名。
     *
     * @param tokens token 列表
     * @param index 别名可能出现的下标
     * @return 别名之后的下标
     */
    private static int skipTableAlias(List<SqlToken> tokens, int index) {
        if (!hasMoreTokens(tokens, index)) {
            return index;
        }
        String value = tokens.get(index).getValue();
        if (TOKEN_AS.equalsIgnoreCase(value)) {
            return Math.min(index + 2, tokens.size());
        }
        if (StringPool.LEFT_BRACKET.equals(value) || StringPool.RIGHT_BRACKET.equals(value)
                || StringPool.COMMA.equals(value) || isTableListKeyword(value)) {
            return index;
        }
        return index + 1;
    }

    /**
     * 表列表里会出现的连接 / 赋值关键字，遇到它们时说明别名已经结束。
     *
     * @param value token 值
     * @return 是关键字时返回 true
     */
    private static boolean isTableListKeyword(String value) {
        return TOKEN_SET.equalsIgnoreCase(value) || KEYWORD_WHERE.equalsIgnoreCase(value)
                || KEYWORD_JOIN.equalsIgnoreCase(value) || KEYWORD_STRAIGHT_JOIN.equalsIgnoreCase(value)
                || "left".equalsIgnoreCase(value) || "right".equalsIgnoreCase(value) || "inner".equalsIgnoreCase(value)
                || "outer".equalsIgnoreCase(value) || "cross".equalsIgnoreCase(value)
                || "natural".equalsIgnoreCase(value) || "full".equalsIgnoreCase(value) || "on".equalsIgnoreCase(value)
                || KEYWORD_USING.equalsIgnoreCase(value);
    }

    /**
     * 收集 MySQL 多表删除的删除目标（{@code DELETE t1, t2 FROM ...} 中 DELETE 与顶层 FROM 之间的表名）。
     *
     * @param tokens token 列表
     * @return 删除目标 token，按出现顺序
     */
    private static List<SqlToken> deleteTargets(List<SqlToken> tokens) {
        List<SqlToken> targets = new ArrayList<>();
        int index = 1;
        boolean expectTarget = true;
        while (hasMoreTokens(tokens, index)) {
            String value = tokens.get(index).getValue();
            if (KEYWORD_FROM.equalsIgnoreCase(value)) {
                return targets;
            }
            if (StringPool.COMMA.equals(value)) {
                expectTarget = true;
                index++;
                continue;
            }
            if (expectTarget) {
                if (isDeleteModifier(value)) {
                    index++;
                    continue;
                }
                targets.add(tokens.get(index));
                expectTarget = false;
            }
            index++;
        }
        return targets;
    }

    /**
     * MySQL DELETE 的表名修饰符，出现在删除目标之前。
     *
     * @param value token 值
     * @return 是修饰符时返回 true
     */
    private static boolean isDeleteModifier(String value) {
        return "low_priority".equalsIgnoreCase(value) || "quick".equalsIgnoreCase(value)
                || IGNORE.equalsIgnoreCase(value);
    }

    /**
     * 判断 token 的值是否已经作为表名上报过。
     *
     * @param names 已收集的表名
     * @param target 待判断的 token
     * @return 已上报过同名表名时返回 true
     */
    private static boolean containsTableName(List<SqlToken> names, SqlToken target) {
        String value = target.getValue();
        for (SqlToken name : names) {
            if (name.getValue().equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 从指定位置开始，判断括号深度为 0 的位置是否出现 FROM。
     *
     * @param tokens token 列表
     * @param fromIndex 起始下标
     * @return 顶层存在 FROM 时返回 true
     */
    private static boolean hasTopLevelFrom(List<SqlToken> tokens, int fromIndex) {
        int depth = 0;
        for (int i = fromIndex; i < tokens.size(); i++) {
            String value = tokens.get(i).getValue();
            if (StringPool.LEFT_BRACKET.equals(value)) {
                depth++;
            } else if (StringPool.RIGHT_BRACKET.equals(value)) {
                depth--;
            } else if (depth == 0 && KEYWORD_FROM.equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    // CREATE INDEX temp_name_idx ON table1(name) NOLOGGING PARALLEL (DEGREE 8);
    // CREATE FULLTEXT INDEX ft_users_content ON users(content);
    private boolean isCreateIndex(String current, List<SqlToken> tokens, int index) {
        if (TOKEN_CREATE.equalsIgnoreCase(current) && hasMoreTokens(tokens, index + 4)) {
            String next = tokens.get(index + 1).getValue();
            if (INDEX_TYPES.contains(next.toUpperCase(Locale.ROOT))) {
                next = tokens.get(index + 2).getValue();
            }
            return TOKEN_INDEX.equalsIgnoreCase(next);
        }
        return false;
    }

    //create table if not exists `user_info`
    private boolean isCreateTableIfNotExist(String current, List<SqlToken> tokens, int index) {
        if (TOKEN_CREATE.equalsIgnoreCase(current) && hasMoreTokens(tokens, index + 5)) {
            StringBuilder tableIfNotExist = new StringBuilder();
            for (int i = index; i <= index + 4; i++) {
                tableIfNotExist.append(tokens.get(i).getValue());
            }
            return "createtableifnotexists".equalsIgnoreCase(tableIfNotExist.toString());
        }
        return false;
    }

    /**
     * @param current 当前token
     * @param index 索引
     * @return 判断是否是mysql的特殊语法 on duplicate key update
     */
    private boolean isOnDuplicateKeyUpdate(String current, int index) {
        if (KEYWORD_DUPLICATE.equalsIgnoreCase(current)) {
            if (hasMoreTokens(tokens, index++)) {
                String next = tokens.get(index).getValue();
                return KEYWORD_UPDATE.equalsIgnoreCase(next);
            }
        }
        return false;
    }

    /**
     * @deprecated 3.5.11 建议使用 {@link #hasMoreTokens(List, int)} 判断
     */
    @Deprecated
    private static boolean hasIthToken(List<SqlToken> tokens, int currentIndex) {
        return hasMoreTokens(tokens, currentIndex) && tokens.size() > currentIndex + 3;
    }

    private static boolean isFromToken(String currentToken) {
        return KEYWORD_FROM.equalsIgnoreCase(currentToken);
    }

    private int skipDuplicateKeyUpdateIndex(int index) {
        // on duplicate key update为mysql的固定写法，直接跳过即可。
        return index + 2;
    }

    private static void processFromToken(List<SqlToken> tokens, int index, TableNameVisitor visitor) {
        while (hasMoreTokens(tokens, index)) {
            SqlToken sqlToken = tokens.get(index++);
            if (StringPool.LEFT_BRACKET.equals(sqlToken.getValue())) {
                // 跳过派生表括号，继续解析外层 FROM 的后续逗号表项
                index = skipParenthesized(tokens, index - 1);
            } else if (hasMoreTokens(tokens, index) && StringPool.LEFT_BRACKET.equals(tokens.get(index).getValue())) {
                if (isLegacyTableHint(tokens, index)) {
                    visitNameToken(sqlToken, visitor);
                }
                // 表值函数不作为表名上报；旧式 SQL Server 表提示则保留表名。
                index = skipParenthesized(tokens, index);
            } else {
                visitNameToken(sqlToken, visitor);
            }
            if (!hasMoreTokens(tokens, index)) {
                return;
            }
            String next = tokens.get(index).getValue();
            if (TOKEN_AS.equalsIgnoreCase(next)) {
                index += 2; // 引号包裹的别名同样是单个 token。
            } else if (!StringPool.COMMA.equals(next) && !StringPool.RIGHT_BRACKET.equals(next)
                    && tableHintOpening(tokens, index) < 0 && hasMoreTokens(tokens, index + 1)
                    && (StringPool.COMMA.equals(tokens.get(index + 1).getValue())
                            || tableHintOpening(tokens, index + 1) >= 0)) {
                index++; // 隐式别名
            }
            int hintOpening = tableHintOpening(tokens, index);
            if (hintOpening >= 0) {
                index = skipParenthesized(tokens, hintOpening);
            }
            if (hasMoreTokens(tokens, index) && StringPool.COMMA.equals(tokens.get(index).getValue())) {
                index++;
                continue;
            }
            return;
        }
    }

    private static boolean isLegacyTableHint(List<SqlToken> tokens, int openBracketIndex) {
        return hasMoreTokens(tokens, openBracketIndex + 2)
                && StringPool.RIGHT_BRACKET.equals(tokens.get(openBracketIndex + 2).getValue())
                && LEGACY_TABLE_HINTS.contains(tokens.get(openBracketIndex + 1).getValue().toUpperCase(Locale.ROOT));
    }

    private static int tableHintOpening(List<SqlToken> tokens, int index) {
        if (!hasMoreTokens(tokens, index + 1)) {
            return -1;
        }
        String value = tokens.get(index).getValue();
        if ("with".equalsIgnoreCase(value) && StringPool.LEFT_BRACKET.equals(tokens.get(index + 1).getValue())) {
            return index + 1;
        }
        return StringPool.LEFT_BRACKET.equals(value) && isLegacyTableHint(tokens, index) ? index : -1;
    }

    private static int skipParenthesized(List<SqlToken> tokens, int openBracketIndex) {
        // 分词已把引号内容合成一个 token，字符串字面量 / 引用标识符里的 ( ) 不会单独出现，
        // 所以这里只数真正的括号 token 即可。
        int depth = 0;
        int index = openBracketIndex;
        while (hasMoreTokens(tokens, index)) {
            String value = tokens.get(index++).getValue();
            if (StringPool.LEFT_BRACKET.equals(value)) {
                depth++;
            } else if (StringPool.RIGHT_BRACKET.equals(value)) {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
        }
        return index;
    }

    private static boolean hasMoreTokens(List<SqlToken> tokens, int index) {
        return index < tokens.size();
    }

    private static void visitNameToken(SqlToken token, TableNameVisitor visitor) {
        if (token != null) {
            String value = token.getValue().toLowerCase(Locale.ROOT);
            if (!ignored.contains(value)) {
                visitor.visit(token);
            }
        }
    }

    /**
     * parser tables
     *
     * @return table names extracted out of sql
     * @see #accept(TableNameVisitor)
     */
    public Collection<String> tables() {
        Map<String, String> tableMap = new HashMap<>();
        accept(token -> {
            String name = token.getValue();
            tableMap.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
        });
        return new HashSet<>(tableMap.values());
    }

    /**
     * SQL 词
     */
    public static class SqlToken implements Comparable<SqlToken> {

        private final int start;
        private final int end;
        private final String value;

        private SqlToken(int start, int end, String value) {
            this.start = start;
            this.end = end;
            this.value = value;
        }

        public int getStart() {
            return start;
        }

        public int getEnd() {
            return end;
        }

        public String getValue() {
            return value;
        }

        @Override
        public int compareTo(SqlToken o) {
            return Integer.compare(start, o.start);
        }

        @Override
        public String toString() {
            return value;
        }

    }

}
