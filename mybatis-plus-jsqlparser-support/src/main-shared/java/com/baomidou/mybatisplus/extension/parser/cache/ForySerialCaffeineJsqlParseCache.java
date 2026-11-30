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
 * jsqlparser 缓存 fory 序列化 Caffeine 缓存实现.
 *
 * @author laokou
 */
public class ForySerialCaffeineJsqlParseCache extends AbstractCaffeineJsqlParseCache {

    private final ForyFactory foryFactory;

    public ForySerialCaffeineJsqlParseCache(Cache<String, byte[]> cache) {
        this(cache, ForyFactory.getForyFactory());
    }

    public ForySerialCaffeineJsqlParseCache(Consumer<Caffeine<Object, Object>> consumer) {
        this(consumer, ForyFactory.getForyFactory());
    }

    /**
     * 使用已有缓存和指定的 Fory 工厂。
     *
     * @param cache Caffeine 缓存
     * @param foryFactory 用于序列化和反序列化的 Fory 工厂
     */
    public ForySerialCaffeineJsqlParseCache(Cache<String, byte[]> cache, ForyFactory foryFactory) {
        super(cache);
        this.foryFactory = Objects.requireNonNull(foryFactory, "foryFactory");
    }

    /**
     * 使用自定义 Caffeine 配置创建缓存，并使用指定的 Fory 工厂。
     *
     * @param consumer Caffeine 构建器配置
     * @param foryFactory 用于序列化和反序列化的 Fory 工厂
     */
    public ForySerialCaffeineJsqlParseCache(Consumer<Caffeine<Object, Object>> consumer, ForyFactory foryFactory) {
        super(consumer);
        this.foryFactory = Objects.requireNonNull(foryFactory, "foryFactory");
    }

    @Override
    public byte[] serialize(Object obj) {
        return foryFactory.serialize(obj);
    }

    @Override
    public Object deserialize(String sql, byte[] bytes) {
        return foryFactory.deserialize(bytes);
    }

}
