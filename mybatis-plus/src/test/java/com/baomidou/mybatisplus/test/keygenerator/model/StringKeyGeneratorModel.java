package com.baomidou.mybatisplus.test.keygenerator.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName(value = "zz_key_generator_string")
@KeySequence(value = "zz_key_generator_seq")
public class StringKeyGeneratorModel {

    @TableId(type = IdType.INPUT)
    private String id;

    private String name;

}
