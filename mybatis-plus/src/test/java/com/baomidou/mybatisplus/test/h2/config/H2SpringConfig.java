package com.baomidou.mybatisplus.test.h2.config;

import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import com.baomidou.mybatisplus.test.h2.service.IH2UserService;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = IH2UserService.class)
@Import({SpringDbTestSupport.DatabaseConfig.class, MybatisPlusConfig.class})
public class H2SpringConfig {
}
