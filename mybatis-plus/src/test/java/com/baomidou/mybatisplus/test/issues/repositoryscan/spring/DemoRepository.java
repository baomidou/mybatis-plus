package com.baomidou.mybatisplus.test.issues.repositoryscan.spring;

import com.baomidou.mybatisplus.spring.repository.CrudRepository;
import org.springframework.stereotype.Service;

/**
 * @author nieqiurong
 */
@Service
public class DemoRepository extends CrudRepository<DemoRepositoryMapper, Demo> {

}
