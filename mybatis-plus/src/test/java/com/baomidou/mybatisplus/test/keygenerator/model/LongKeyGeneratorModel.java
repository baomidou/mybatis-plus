package com.baomidou.mybatisplus.test.keygenerator.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName(value = "zz_key_generator_dialect")
@KeySequence(value = "zz_key_generator_seq", dbType = DbType.POSTGRE_SQL)
public class LongKeyGeneratorModel {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String name;

}
