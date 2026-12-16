package com.baomidou.mybatisplus.test.issues.repositoryscan.spring;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.springframework.stereotype.Repository;

/**
 * @author nieqiurong
 */
@Repository
public interface DemoRepositoryMapper extends BaseMapper<Demo> {

}
