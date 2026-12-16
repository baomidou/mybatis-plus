package com.baomidou.mybatisplus.test.h2.kotlin.spring

import com.baomidou.mybatisplus.spring.repository.CrudRepository
import org.springframework.stereotype.Service

@Service
open class KtH2UserRepository : CrudRepository<KtUserMapper, KtH2User>() {

}
