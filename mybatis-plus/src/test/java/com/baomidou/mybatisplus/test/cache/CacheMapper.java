package com.baomidou.mybatisplus.test.cache;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.CacheNamespace;
import org.apache.ibatis.annotations.Mapper;

@Mapper
@CacheNamespace(implementation = CustomCache.class)
public interface CacheMapper extends BaseMapper<CacheModel> {

}
