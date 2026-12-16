package com.baomidou.mybatisplus.test.h2.kotlin.spring

import com.baomidou.mybatisplus.core.mapper.BaseMapper
import org.apache.ibatis.annotations.Mapper

@Mapper
interface KtUserMapper : BaseMapper<KtH2User> {
}
