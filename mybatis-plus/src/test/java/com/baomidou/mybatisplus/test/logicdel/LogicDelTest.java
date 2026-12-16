package com.baomidou.mybatisplus.test.logicdel;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.reflection.MetaObject;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author miemie
 * @since 2020-06-23
 */
@Tag("integration")
public class LogicDelTest extends DbTestSupport<LogicDelTest.EntityMapper> {

    @Test
    void logicDel() {
        doTestAutoCommit(i -> {
            assertThat(i.countPhysicalRows()).isEqualTo(2L);
            assertThat(i.selectCount(null)).isEqualTo(2L);

            int delete = i.deleteById(1L);
            assertThat(delete).isEqualTo(1);

            delete = i.delete(Wrappers.<Entity>lambdaQuery().eq(Entity::getId, 2));
            assertThat(delete).isEqualTo(1);
        });

        doTest(i -> {
            assertThat(i.countPhysicalRows()).isEqualTo(2L);
            assertThat(i.selectCount(null)).isZero();

            Entity entity = i.byId(1L);
            assertThat(entity).isNotNull();
            assertThat(entity.getDeleted()).isTrue();

            entity = i.byId(2L);
            assertThat(entity).isNotNull();
            assertThat(entity.getDeleted()).isTrue();
        });

        doTest(mapper -> {
            Entity entity = new Entity();
            entity.setName("测试根据实体删除");
            mapper.insert(entity);
            assertThat(mapper.deleteById(entity)).isEqualTo(1);
        });

        doTest(mapper -> {
            Entity entity1 = new Entity();
            entity1.setName("测试根据实体主键批量删除");
            mapper.insert(entity1);
            Entity entity2 = new Entity();
            entity2.setName("测试根据实体主键批量删除");
            mapper.insert(entity2);
            assertThat(mapper.deleteByIds(Arrays.asList(entity1.getId(), entity2.getId()))).isEqualTo(2);
        });

        doTest(mapper -> {
            Entity entity1 = new Entity();
            entity1.setName("测试根据实体批量删除");
            mapper.insert(entity1);
            Entity entity2 = new Entity();
            entity2.setName("测试根据实体批量删除");
            mapper.insert(entity2);
            List<Entity> entityList = new ArrayList<>();
            entityList.add(entity1);
            entityList.add(entity2);
            assertThat(mapper.deleteByIds(entityList)).isEqualTo(2);
            entityList.forEach(entity -> {
                //TODO 3.5.7 修改为使用IN的方式删除而不是使用行记录删除.
                //                Assertions.assertEquals("聂秋秋", entity.getDeleteBy());
            });
        });

    }

    @Test
    void shouldUpdateOnlyVisibleRowsWithWrapper() {
        doTestAutoCommit(mapper -> {
            assertThat(mapper.deleteById(2L)).isEqualTo(1);
            var wrapper = Wrappers.<Entity>lambdaUpdate().set(Entity::getName, "updated")
                    .in(Entity::getId, List.of(1L, 2L));
            assertThat(mapper.update(wrapper)).isEqualTo(1);
            assertThat(mapper.selectById(1L).getName()).isEqualTo("updated");
            assertThat(mapper.byId(2L).getName()).isEqualTo("2");
        });
    }

    @Override
    protected String tableDataSql() {
        return """
                insert into entity(id,name) values
                    (1,'1'), (2,'2');
                """;
    }

    @Override
    protected List<String> tableSql() {
        return Arrays.asList("drop table if exists entity", """
                CREATE TABLE IF NOT EXISTS entity (
                    id BIGINT NOT NULL,
                    name VARCHAR(30) NULL DEFAULT NULL,
                    delete_by VARCHAR(30) NULL DEFAULT NULL,
                    deleted BOOLEAN NOT NULL DEFAULT false,
                    PRIMARY KEY (id)
                )
                """);
    }

    @Override
    protected GlobalConfig globalConfig() {
        GlobalConfig globalConfig = super.globalConfig();
        globalConfig.setMetaObjectHandler(new MetaObjectHandler() {

            @Override
            public void insertFill(MetaObject metaObject) {

            }

            @Override
            public void updateFill(MetaObject metaObject) {
                strictUpdateFill(metaObject, "deleteBy", String.class, "聂秋秋");
            }
        });
        return globalConfig;
    }

    public interface EntityMapper extends BaseMapper<Entity> {

        @Select("select count(*) from entity")
        Long countPhysicalRows();

        @Select("select * from entity where id = #{id}")
        Entity byId(Long id);

    }

    @Data
    public static class Entity {

        private Long id;

        private String name;

        @TableField(fill = FieldFill.UPDATE)
        private String deleteBy;

        @TableLogic(delval = "true", value = "false")
        private Boolean deleted;
    }
}
