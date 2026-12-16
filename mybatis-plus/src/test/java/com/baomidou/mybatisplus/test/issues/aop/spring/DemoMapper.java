package com.baomidou.mybatisplus.test.issues.aop.spring;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author nieqiurong
 */
@Mapper
public interface DemoMapper extends BaseMapper<Demo> {

}
