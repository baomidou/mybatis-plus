package com.baomidou.mybatisplus.test.fill;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.handlers.AnnotationHandler;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import org.apache.ibatis.reflection.MetaObject;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class CustomFillTest extends DbTestSupport<CustomFillTest.FillMapper> {

    private static final String FILLED_VALUE = "1234567890";

    @Test
    void shouldInsertWithCustomAndDirectFill() {
        FillEntity entity = new FillEntity();
        doTestAutoCommit(mapper -> {
            assertThat(mapper.insert(entity)).isEqualTo(1);
            assertThat(entity.getCustomValue()).isEqualTo(FILLED_VALUE);
            assertThat(entity.getDirectValue()).isEqualTo(FILLED_VALUE);
        });
        doTest(mapper -> {
            FillEntity saved = mapper.selectById(entity.getId());
            assertThat(saved.getCustomValue()).isEqualTo(FILLED_VALUE);
            assertThat(saved.getDirectValue()).isEqualTo(FILLED_VALUE);
        });
    }

    @Override
    protected GlobalConfig globalConfig() {
        GlobalConfig config = super.globalConfig();
        AnnotationHandler annotations = new AnnotationHandler() {

            @Override
            public <T extends Annotation> T getAnnotation(Field field, Class<T> annotationClass) {
                T annotation = field.getAnnotation(annotationClass);
                if (annotation == null && annotationClass == TableField.class
                        && field.isAnnotationPresent(InsertUpdateFill.class)) {
                    return annotationClass.cast(InsertUpdateFill.class.getAnnotation(TableField.class));
                }
                return annotation;
            }

            @Override
            public <T extends Annotation> boolean isAnnotationPresent(Field field, Class<T> annotationClass) {
                return getAnnotation(field, annotationClass) != null;
            }
        };
        config.setAnnotationHandler(annotations);
        config.setMetaObjectHandler(new MetaObjectHandler() {

            @Override
            public void insertFill(MetaObject metaObject) {
                for (Field field : metaObject.getOriginalObject().getClass().getDeclaredFields()) {
                    if (metaObject.hasSetter(field.getName())
                            && annotations.isAnnotationPresent(field, TableField.class)) {
                        setFieldValByName(field.getName(), FILLED_VALUE, metaObject);
                    }
                }
            }

            @Override
            public void updateFill(MetaObject metaObject) {
            }
        });
        return config;
    }

    @Override
    protected List<String> tableSql() {
        return List.of("DROP TABLE IF EXISTS zz_custom_fill", """
                CREATE TABLE zz_custom_fill (
                    id BIGINT PRIMARY KEY,
                    custom_value VARCHAR(30),
                    direct_value VARCHAR(30)
                )
                """);
    }

    interface FillMapper extends BaseMapper<FillEntity> {
    }

    @Data
    @TableName("zz_custom_fill")
    static class FillEntity {

        private Long id;

        @InsertUpdateFill
        private String customValue;

        @TableField(fill = FieldFill.INSERT_UPDATE)
        private String directValue;
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @TableField(fill = FieldFill.INSERT_UPDATE)
    @interface InsertUpdateFill {
    }
}
