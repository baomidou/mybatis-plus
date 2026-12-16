package com.baomidou.mybatisplus.test.keygenerator.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName(value = "zz_key_generator_inherited")
@EqualsAndHashCode(callSuper = true)
public class InheritedKeySequenceModel extends BaseKeySequenceModel {

    @TableId(type = IdType.INPUT, value = "id")
    private Long uid;

    private String name;
}
