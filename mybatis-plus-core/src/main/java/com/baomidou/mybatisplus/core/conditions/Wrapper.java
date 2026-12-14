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
package com.baomidou.mybatisplus.core.conditions;

import com.baomidou.mybatisplus.core.conditions.segments.MergeSegments;
import com.baomidou.mybatisplus.core.conditions.segments.NormalSegmentList;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.toolkit.StringPool;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;

import java.util.Objects;

/**
 * 条件构造抽象类
 *
 * @author hubin
 * @since 2018-05-25
 */
@SuppressWarnings("all")
public abstract class Wrapper<T> implements ISqlSegment {

    /**
     * 实体对象（子类实现）
     *
     * @return 泛型 T
     */
    public abstract T getEntity();

    public String getSqlSelect() {
        return null;
    }

    public String getSqlSet() {
        return null;
    }

    public String getSqlComment() {
        return null;
    }

    public String getSqlFirst() {
        return null;
    }

    /**
     * 获取 last 方法拼接的 SQL 片段（不含前导空格时以原样返回）。
     * OGNL 属性 {@code lastSql} 按 JavaBean 规则解析到此方法。
     *
     * @return last SQL 片段，未设置时返回 {@code null}
     */
    public String getLastSql() {
        return null;
    }

    /**
     * 获取 MergeSegments
     */
    public abstract MergeSegments getExpression();

    /**
     * 获取自定义SQL 简化自定义XML复杂情况
     * <p>
     * 使用方法: `select xxx from table` + ${ew.customSqlSegment}
     * <p>
     * 注意事项: <br>
     * 1. 逻辑删除需要自己拼接条件 (之前自定义也同样) <br>
     * 2. 不支持wrapper中附带实体的情况 (wrapper自带实体会更麻烦) <br>
     * 3. 用法 ${ew.customSqlSegment} (不需要where标签包裹,切记!) <br>
     * 4.
     * ew是wrapper定义的默认别名,可通过{@link org.apache.ibatis.annotations.Param}注解修改，也可以通过{@link AbstractWrapper#setParamAlias(String)}方式设置别名
     */
    public String getCustomSqlSegment() {
        MergeSegments expression = getExpression();
        if (Objects.nonNull(expression)) {
            NormalSegmentList normal = expression.getNormal();
            String sqlSegment = getSqlSegment();
            if (StringUtils.isNotBlank(sqlSegment)) {
                if (normal.isEmpty()) {
                    return sqlSegment;
                } else {
                    return Constants.WHERE + StringPool.SPACE + sqlSegment;
                }
            }
        }
        return StringPool.EMPTY;
    }

    /**
     * 判断查询条件是否为空（包含实体条件）。 OGNL 属性 {@code emptyOfWhere} 按 JavaBean 规则解析到此方法。
     */
    public boolean isEmptyOfWhere() {
        return isEmptyOfNormal() && isEmptyOfEntity();
    }

    /**
     * 判断查询条件是否非空（包含实体条件）。 OGNL 属性 {@code nonEmptyOfWhere} 按 JavaBean 规则解析到此方法。
     */
    public boolean isNonEmptyOfWhere() {
        return !isEmptyOfWhere();
    }

    /**
     * 判断查询条件是否为空（不包含实体条件）。 OGNL 属性 {@code emptyOfNormal} 按 JavaBean 规则解析到此方法。
     */
    public boolean isEmptyOfNormal() {
        return CollectionUtils.isEmpty(getExpression().getNormal());
    }

    /**
     * 判断查询条件是否非空（不包含实体条件）。 OGNL 属性 {@code nonEmptyOfNormal} 按 JavaBean 规则解析到此方法。
     */
    public boolean isNonEmptyOfNormal() {
        return !isEmptyOfNormal();
    }

    /**
     * 判断实体是否提供查询条件。 OGNL 属性 {@code nonEmptyOfEntity} 按 JavaBean 规则解析到此方法。
     *
     * @return 存在符合查询策略的实体字段或非空主键时返回 {@code true}
     */
    public boolean isNonEmptyOfEntity() {
        T entity = getEntity();
        if (entity == null) {
            return false;
        }
        TableInfo tableInfo = TableInfoHelper.getTableInfo(entity.getClass());
        if (tableInfo == null) {
            return false;
        }
        if (tableInfo.getFieldList().stream().anyMatch(e -> fieldStrategyMatch(tableInfo, entity, e))) {
            return true;
        }
        return StringUtils.isNotBlank(tableInfo.getKeyProperty())
                ? Objects.nonNull(tableInfo.getPropertyValue(entity, tableInfo.getKeyProperty()))
                : false;
    }

    /**
     * 根据实体FieldStrategy属性来决定判断逻辑
     */
    private boolean fieldStrategyMatch(TableInfo tableInfo, T entity, TableFieldInfo e) {
        switch (e.getWhereStrategy()) {
            case NOT_NULL :
                return Objects.nonNull(tableInfo.getPropertyValue(entity, e.getProperty()));
            case ALWAYS :
                return true;
            case NOT_EMPTY :
                return StringUtils.checkValNotNull(tableInfo.getPropertyValue(entity, e.getProperty()));
            case NEVER :
                return false;
            default :
                return Objects.nonNull(tableInfo.getPropertyValue(entity, e.getProperty()));
        }
    }

    /**
     * 判断实体是否未提供查询条件。 OGNL 属性 {@code emptyOfEntity} 按 JavaBean 规则解析到此方法。
     *
     * @return 没有符合查询策略的实体字段且没有非空主键时返回 {@code true}
     */
    public boolean isEmptyOfEntity() {
        return !isNonEmptyOfEntity();
    }

    /**
     * 获取格式化后的执行sql
     *
     * @return sql
     * @since 3.3.1
     */
    public String getTargetSql() {
        return getSqlSegment().replaceAll("#\\{.+?}", "?");
    }

    /**
     * 条件清空
     *
     * @since 3.3.1
     */
    abstract public void clear();
}
