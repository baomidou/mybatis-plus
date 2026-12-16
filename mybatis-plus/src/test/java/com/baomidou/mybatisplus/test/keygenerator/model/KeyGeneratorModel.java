package com.baomidou.mybatisplus.test.keygenerator.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName(value = "zz_key_generator_default")
@KeySequence(value = "zz_key_generator_seq")
public class KeyGeneratorModel {

    @TableId(type = IdType.INPUT, value = "id")
    private Long uid;

    private String name;

}
