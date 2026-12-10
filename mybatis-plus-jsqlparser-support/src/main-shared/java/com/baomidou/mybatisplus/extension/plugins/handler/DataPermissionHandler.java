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
package com.baomidou.mybatisplus.extension.plugins.handler;

import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;

/**
 * 数据权限处理器
 *
 * <p>
 * 旧的两参数实现迁移时，只需返回当前表的权限条件，原有条件由拦截器合并。
 * </p>
 *
 * @author hubin
 * @since 3.4.1 +
 */
@FunctionalInterface
public interface DataPermissionHandler {

    /**
     * 获取数据权限 SQL 片段
     *
     * @param table 当前表，可获取表名和别名
     * @param where 当前原有的条件表达式，可以为 null
     * @param mappedStatementId Mybatis MappedStatement Id 根据该参数可以判断具体执行方法
     * @return 要与原有条件通过 AND 合并的权限条件，返回 null 表示不追加条件
     */
    Expression getSqlSegment(Table table, Expression where, String mappedStatementId);
}
