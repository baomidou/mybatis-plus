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

import com.baomidou.mybatisplus.extension.parser.JsqlParserCacheTypes;
import org.apache.fory.Fory;
import org.apache.fory.ThreadSafeFory;
import org.apache.fory.config.ForyBuilder;

import java.util.function.Consumer;

/**
 * Fory 工厂，默认关闭序列化器代码生成。
 *
 * @author laokou
 */
public final class ForyFactory {

    private static final ForyFactory FACTORY = new ForyFactory();

    private final ThreadSafeFory FORY;

    public ForyFactory() {
        this(builder -> {
        });
    }

    /**
     * 创建具有自定义 Fory 配置的工厂。
     *
     * @param customizer 在默认配置应用后、构建 Fory 实例前配置构建器
     */
    public ForyFactory(Consumer<ForyBuilder> customizer) {
        ForyBuilder builder = Fory.builder()
                // JSqlParser AST 大量字段可为 null，使用纯 Java 模式。
                .withXlang(false).withAsyncCompilation(true).withCodegen(false);
        customizer.accept(builder);
        FORY = builder.buildThreadSafeFory();
        JsqlParserCacheTypes.registerFuryAndFory(FORY::register);
    }

    public static ForyFactory getForyFactory() {
        return FACTORY;
    }

    public byte[] serialize(Object object) {
        if (object == null) {
            return new byte[0];
        }
        return FORY.serialize(object);
    }

    public Object deserialize(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        return FORY.deserialize(bytes);
    }

}
