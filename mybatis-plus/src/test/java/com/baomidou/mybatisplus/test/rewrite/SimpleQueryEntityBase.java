package com.baomidou.mybatisplus.test.rewrite;

import lombok.Data;

import java.io.Serializable;

@Data
public abstract class SimpleQueryEntityBase implements Serializable {

    private Long id;
}
