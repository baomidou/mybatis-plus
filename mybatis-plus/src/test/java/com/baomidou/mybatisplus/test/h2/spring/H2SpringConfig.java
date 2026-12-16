package com.baomidou.mybatisplus.test.h2.spring;

import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration(proxyBeanMethods = false)
@Import({SpringDbTestSupport.DatabaseConfig.class, MybatisPlusConfig.class, H2UserRepository.class})
public class H2SpringConfig {
}
