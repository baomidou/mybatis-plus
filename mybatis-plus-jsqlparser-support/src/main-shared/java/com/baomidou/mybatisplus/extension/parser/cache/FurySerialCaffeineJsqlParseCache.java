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
package com.baomidou.mybatisplus.extension.parser.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * jsqlparser 缓存 fury 序列化 Caffeine 缓存实现.
 *
 * @author laokou
 * @deprecated 3.5.19 Apache Fury 已更名为 Apache Fory，将在未来版本中移除，请迁移至 {@link ForySerialCaffeineJsqlParseCache}。 注意：Fory 与
 *             Fury 的序列化格式不兼容，Fory 无法读取 Fury 序列化的数据，若序列化结果存放在外部存储中，迁移前需清空旧数据。
 */
@Deprecated
public class FurySerialCaffeineJsqlParseCache extends AbstractCaffeineJsqlParseCache {

    private final FuryFactory furyFactory;

    public FurySerialCaffeineJsqlParseCache(Cache<String, byte[]> cache) {
        this(cache, FuryFactory.getFuryFactory());
    }

    public FurySerialCaffeineJsqlParseCache(Consumer<Caffeine<Object, Object>> consumer) {
        this(consumer, FuryFactory.getFuryFactory());
    }

    /**
     * 使用已有缓存和指定的 Fury 工厂。
     *
     * @param cache Caffeine 缓存
     * @param furyFactory 用于序列化和反序列化的 Fury 工厂
     */
    public FurySerialCaffeineJsqlParseCache(Cache<String, byte[]> cache, FuryFactory furyFactory) {
        super(cache);
        this.furyFactory = Objects.requireNonNull(furyFactory, "furyFactory");
    }

    /**
     * 使用自定义 Caffeine 配置创建缓存，并使用指定的 Fury 工厂。
     *
     * @param consumer Caffeine 构建器配置
     * @param furyFactory 用于序列化和反序列化的 Fury 工厂
     */
    public FurySerialCaffeineJsqlParseCache(Consumer<Caffeine<Object, Object>> consumer, FuryFactory furyFactory) {
        super(consumer);
        this.furyFactory = Objects.requireNonNull(furyFactory, "furyFactory");
    }

    @Override
    public byte[] serialize(Object obj) {
        return furyFactory.serialize(obj);
    }

    @Override
    public Object deserialize(String sql, byte[] bytes) {
        return furyFactory.deserialize(bytes);
    }

}
