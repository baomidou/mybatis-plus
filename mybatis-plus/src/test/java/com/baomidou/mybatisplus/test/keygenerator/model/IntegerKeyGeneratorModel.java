package com.baomidou.mybatisplus.test.keygenerator.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName(value = "zz_key_generator_integer")
@KeySequence(value = "zz_key_generator_seq")
public class IntegerKeyGeneratorModel {

    @TableId(type = IdType.INPUT, value = "id")
    private Integer uid;

    private String name;

}
