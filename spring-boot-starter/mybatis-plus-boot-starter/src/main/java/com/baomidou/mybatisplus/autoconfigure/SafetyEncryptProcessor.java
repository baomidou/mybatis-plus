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
package com.baomidou.mybatisplus.autoconfigure;

import com.baomidou.mybatisplus.core.toolkit.AES;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.source.ConfigurationProperty;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.boot.env.OriginTrackedMapPropertySource;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 按配置源优先级解密生效的 mpw: 属性，支持通过占位符引用密文。
 *
 * @author hubin
 * @since 2020-05-23
 */
public class SafetyEncryptProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String mpwKey = environment.getProperty("mpw.key");
        if (StringUtils.isBlank(mpwKey)) {
            return;
        }

        Map<String, OriginTrackedMapPropertySource> declarations = new LinkedHashMap<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (source instanceof OriginTrackedMapPropertySource) {
                OriginTrackedMapPropertySource tracked = (OriginTrackedMapPropertySource) source;
                for (String name : tracked.getPropertyNames()) {
                    declarations.putIfAbsent(name, tracked);
                }
            }
        }

        Map<String, Object> decrypted = new HashMap<>();
        declarations.forEach((name, declaration) -> {
            Object value = getEffectiveValue(environment, name, declaration);
            if (value instanceof String) {
                String resolved = environment.resolvePlaceholders((String) value);
                if (resolved.startsWith("mpw:")) {
                    decrypted.put(name, AES.decrypt(resolved.substring(4), mpwKey));
                }
            }
        });
        if (!decrypted.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource("custom-encrypt", decrypted));
        }
    }

    private Object getEffectiveValue(ConfigurableEnvironment environment, String name,
            OriginTrackedMapPropertySource declaration) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            // Boot 的聚合源会跳过 null。遇到显式 null 时，只在其上层配置源中查找宽松匹配。
            if (ConfigurationPropertySources.isAttachedConfigurationPropertySource(source)
                    && declaration.getProperty(name) == null) {
                ConfigurationPropertyName key = ConfigurationPropertyName.ofIfValid(name);
                if (key != null) {
                    for (ConfigurationPropertySource candidate : ConfigurationPropertySources.get(environment)) {
                        if (candidate.getUnderlyingSource() == declaration) {
                            break;
                        }
                        ConfigurationProperty property = candidate.getConfigurationProperty(key);
                        if (property != null) {
                            return property.getValue();
                        }
                    }
                }
            } else {
                Object value = source.getProperty(name);
                if (value != null || source == declaration) {
                    return value;
                }
            }
        }
        return null;
    }
}
