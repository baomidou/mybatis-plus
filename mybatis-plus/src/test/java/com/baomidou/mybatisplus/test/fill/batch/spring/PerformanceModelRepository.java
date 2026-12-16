package com.baomidou.mybatisplus.test.fill.batch.spring;

import com.baomidou.mybatisplus.spring.repository.CrudRepository;
import org.springframework.stereotype.Service;

@Service
public class PerformanceModelRepository extends CrudRepository<PerformanceModelMapper, PerformanceModel> {

}
