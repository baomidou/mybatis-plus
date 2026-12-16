package com.baomidou.mybatisplus.test.fill.batch.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.test.fill.batch.mapper.PerformanceModelMapper;
import com.baomidou.mybatisplus.test.fill.batch.model.PerformanceModel;
import com.baomidou.mybatisplus.test.fill.batch.service.IPerformanceModelService;
import org.springframework.stereotype.Service;

@Service
public class PerformanceModelServiceImpl extends ServiceImpl<PerformanceModelMapper, PerformanceModel>
        implements IPerformanceModelService {

}
