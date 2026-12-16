package com.baomidou.mybatisplus.test.h2.kotlin

import com.baomidou.mybatisplus.test.SpringDbTestSupport
import com.baomidou.mybatisplus.test.h2.KtTestConfig
import com.baomidou.mybatisplus.test.h2.kotlin.entity.KtH2User
import com.baomidou.mybatisplus.test.h2.enums.AgeEnum
import com.baomidou.mybatisplus.test.h2.kotlin.service.KtH2UserService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.context.junit.jupiter.SpringExtension

/**
 * Kotlin h2user test
 *
 * @author FlyInWind
 * @since 2020/10/18
 */
@ExtendWith(SpringExtension::class)
@ContextConfiguration(classes = [KtTestConfig::class])
@Tag("integration")
class KtH2UserTest : SpringDbTestSupport() {

    override fun tableSql(): List<String> = listOf(
        "DROP TABLE IF EXISTS zz_kotlin_user",
        """
            CREATE TABLE zz_kotlin_user (
                test_id BIGINT PRIMARY KEY,
                name VARCHAR(30), age INT, price DECIMAL(10,2), test_type INT,
                `desc` VARCHAR(30), test_date DATETIME, version INT,
                deleted INT DEFAULT 0, created_dt TIMESTAMP, last_updated_dt TIMESTAMP
            )
        """.trimIndent()
    )

    override fun tableDataSql(): String = """
        INSERT INTO zz_kotlin_user (test_id, name, age, price, test_type, version, deleted)
        VALUES (101, 'Tomcat', 3, 9.99, 1, 1, 0),
               (102, 'Jerry', 2, 19.99, 2, 2, 0),
               (103, 'Bob', 1, 99.99, 3, 3, 0)
    """.trimIndent()

    @Autowired
    private lateinit var userService: KtH2UserService


    @Test
    fun testSave() {
        val user = KtH2User()
        user.age = AgeEnum.ONE
        user.name = "Demo"
        userService.save(user)
        assertThat(user.createdDt).isNotNull()
    }

    @Test
    fun testUpdate() {
        val user = KtH2User()
        user.age = AgeEnum.ONE
        user.name = "Demo"
        userService.save(user)
        user.name = "Update"
        userService.updateById(user)
        assertThat(user.lastUpdatedDt).isNotNull()
    }

    @Test
    fun testDelete() {
        val user = KtH2User()
        user.age = AgeEnum.ONE
        user.name = "Delete"
        userService.save(user)
        userService.removeById(user)
        assertThat(userService.getById(user.testId)).isNull()
    }


    @Test
    fun testServiceImplInnerKtChain() {
        var tomcat = userService.ktQuery().eq(KtH2User::name, "Tomcat").one()
        assertThat(tomcat).isNotNull()
        assertThat(userService.ktQuery().like(KtH2User::name, "a").count()).isNotEqualTo(0)

        val users = userService.ktQuery()
            .like(KtH2User::age, AgeEnum.TWO)
            .ne(KtH2User::version, 1)
            .isNull(KtH2User::price)
            .list()
        assertThat(users).isEmpty()


        userService.ktUpdate()
            .set(KtH2User::name, "Tomcat2")
            .eq(KtH2User::name, "Tomcat")
            .update()
        tomcat = userService.ktQuery().eq(KtH2User::name, "Tomcat").one()
        assertThat(tomcat).isNull()
    }

}
