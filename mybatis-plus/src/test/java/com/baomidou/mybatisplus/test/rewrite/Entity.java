package com.baomidou.mybatisplus.test.rewrite;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * @author miemie
 * @since 2020-06-23
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Entity extends SimpleQueryEntityBase {

    private static final long serialVersionUID = 6962439201546719734L;

    private String name;
}
