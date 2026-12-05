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
    private static final String TOKEN_SELECT = "select";
    private static final String TOKEN_FOR = "for";
    private static final String TOKEN_NO = "no";
    private static final String TOKEN_KEY = "key";

    private static final String KEYWORD_JOIN = "join";
    private static final String KEYWORD_INTO = "into";
    private static final String KEYWORD_TABLE = "table";
    private static final String KEYWORD_FROM = "from";
    private static final String KEYWORD_USING = "using";
    private static final String KEYWORD_UPDATE = "update";
    private static final String KEYWORD_STRAIGHT_JOIN = "straight_join";
    private static final String KEYWORD_DUPLICATE = "duplicate";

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

    private final String sql;

    private final List<SqlToken> tokens;

    /**
     * 从 SQL 中提取表名称
     *
     * @param sql 需要解析的 SQL 语句
     */
    public TableNameParser(String sql) {
        this.sql = sql;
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
                    if (isSelectForUpdate(current, tokens, index - 1)) {
                        continue;
                    }
                    if (hasMoreTokens(tokens, index)) {
                        SqlToken next = tokens.get(index++);
                        if (TOKEN_UPDATE.equalsIgnoreCase(current) && IGNORE.equalsIgnoreCase(next.getValue())) {
                            if (!hasMoreTokens(tokens, index)) {
                                break;
                            }
                            next = tokens.get(index++);
                        }
                        visitNameToken(next, collect);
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
            if (hasMoreTokens(tokens, index++)) {
                String next = tokens.get(index).getValue();
                return !KEYWORD_FROM.equalsIgnoreCase(next) && !StringPool.ASTERISK.equals(next);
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

    private boolean isSelectForUpdate(String currentToken, List<SqlToken> tokens, int currentIndex) {
        if (!TOKEN_UPDATE.equalsIgnoreCase(currentToken) || currentIndex == 0) {
            return false;
        }
        int forIndex;
        if (TOKEN_FOR.equalsIgnoreCase(tokens.get(currentIndex - 1).getValue())) {
            forIndex = currentIndex - 1;
        } else if (currentIndex >= 3 && TOKEN_KEY.equalsIgnoreCase(tokens.get(currentIndex - 1).getValue())
                && TOKEN_NO.equalsIgnoreCase(tokens.get(currentIndex - 2).getValue())
                && TOKEN_FOR.equalsIgnoreCase(tokens.get(currentIndex - 3).getValue())) {
            forIndex = currentIndex - 3;
        } else {
            return false;
        }
        for (int i = 0; i < forIndex; i++) {
            SqlToken token = tokens.get(i);
            if (TOKEN_SELECT.equalsIgnoreCase(token.getValue()) && !isQuotedToken(token)) {
                return true;
            }
        }
        return false;
    }

    private boolean isQuotedToken(SqlToken token) {
        int limit = token.getStart();
        for (int i = 0; i < limit;) {
            char current = sql.charAt(i);
            if (current == '-' && i + 1 < limit && sql.charAt(i + 1) == '-') {
                int end = sql.indexOf('\n', i + 2);
                i = end < 0 ? limit : end + 1;
                continue;
            }
            if (current == '/' && i + 1 < limit && sql.charAt(i + 1) == '*') {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? limit : end + 2;
                continue;
            }
            int literalEnd = findLiteralEnd(i);
            if (literalEnd >= limit) {
                return true;
            }
            if (literalEnd >= 0) {
                i = literalEnd + 1;
            } else {
                i++;
            }
        }
        return false;
    }

    private int findLiteralEnd(int start) {
        char current = sql.charAt(start);
        if ((current == 'q' || current == 'Q') && isAlternativeQuoteStart(start, 1)) {
            return findAlternativeQuoteEnd(start + 2);
        }
        if ((current == 'n' || current == 'N') && isAlternativeQuoteStart(start, 2)) {
            return findAlternativeQuoteEnd(start + 3);
        }
        if (current == '$') {
            int delimiterEnd = findDollarQuoteDelimiterEnd(start);
            if (delimiterEnd >= 0) {
                String delimiter = sql.substring(start, delimiterEnd + 1);
                int end = sql.indexOf(delimiter, delimiterEnd + 1);
                return end < 0 ? sql.length() : end + delimiter.length() - 1;
            }
        }
        if (current == '\'' || current == '"' || current == '`') {
            for (int i = start + 1; i < sql.length(); i++) {
                if (sql.charAt(i) == current) {
                    if (i + 1 < sql.length() && sql.charAt(i + 1) == current) {
                        i++;
                    } else {
                        return i;
                    }
                }
            }
            return sql.length();
        }
        return -1;
    }

    private boolean isAlternativeQuoteStart(int start, int quoteOffset) {
        if (start > 0 && isIdentifierPart(sql.charAt(start - 1))) {
            return false;
        }
        int quoteIndex = start + quoteOffset;
        return quoteIndex + 1 < sql.length() && sql.charAt(quoteIndex) == '\'';
    }

    private int findAlternativeQuoteEnd(int delimiterIndex) {
        char opening = sql.charAt(delimiterIndex);
        char closing;
        switch (opening) {
            case '[' :
                closing = ']';
                break;
            case '{' :
                closing = '}';
                break;
            case '(' :
                closing = ')';
                break;
            case '<' :
                closing = '>';
                break;
            default :
                closing = opening;
        }
        for (int i = delimiterIndex + 1; i + 1 < sql.length(); i++) {
            if (sql.charAt(i) == closing && sql.charAt(i + 1) == '\'') {
                return i + 1;
            }
        }
        return sql.length();
    }

    private int findDollarQuoteDelimiterEnd(int start) {
        int i = start + 1;
        if (i < sql.length() && sql.charAt(i) == '$') {
            return i;
        }
        if (i >= sql.length() || (!Character.isLetter(sql.charAt(i)) && sql.charAt(i) != '_')) {
            return -1;
        }
        i++;
        while (i < sql.length()) {
            char current = sql.charAt(i);
            if (current == '$') {
                return i;
            }
            if (!Character.isLetterOrDigit(current) && current != '_') {
                return -1;
            }
            i++;
        }
        return -1;
    }

    private static boolean isIdentifierPart(char current) {
        return Character.isLetterOrDigit(current) || current == '_' || current == '$';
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
