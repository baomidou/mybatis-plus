package com.baomidou.mybatisplus.test.cache.spring;

import com.baomidou.mybatisplus.spring.repository.CrudRepository;
import com.baomidou.mybatisplus.test.cache.CacheMapper;
import com.baomidou.mybatisplus.test.cache.CacheModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;

@Service
public class CacheRepository extends CrudRepository<CacheMapper, CacheModel> {

    @Transactional
    public long batchTransactionalClear1() {
        CacheModel model = new CacheModel("靓仔");
        save(model);
        getById(model.getId());
        updateBatchById(Collections.singletonList(new CacheModel(model.getId(), "旺仔")), DEFAULT_BATCH_SIZE);
        return model.getId();
    }
    @Transactional
    public long batchTransactionalClear2() {
        CacheModel model = new CacheModel("靓仔");
        save(model);
        getById(model.getId());
        updateBatchById(Collections.singletonList(new CacheModel(model.getId(), "旺仔")), DEFAULT_BATCH_SIZE);
        model.setName("小红");
        updateById(model);
        return model.getId();
    }
    @Transactional
    public long batchTransactionalClear3() {
        CacheModel model = new CacheModel("靓仔");
        save(model);
        updateBatchById(Collections.singletonList(new CacheModel(model.getId(), "旺仔")), DEFAULT_BATCH_SIZE);
        model.setName("小红");
        updateById(model);
        getById(model.getId());
        return model.getId();
    }
    public long batchTransactionalClear4() {
        CacheModel model = new CacheModel("靓仔");
        save(model);
        updateBatchById(Collections.singletonList(new CacheModel(model.getId(), "旺仔")), DEFAULT_BATCH_SIZE);
        return model.getId();
    }
    public long batchTransactionalClear5() {
        CacheModel model = new CacheModel("靓仔");
        save(model);
        removeByIds(Collections.singletonList(model.getId()));
        removeById(model.getId());
        return model.getId();
    }
    @Transactional
    public long batchTransactionalClear6() {
        CacheModel model = new CacheModel("靓仔");
        save(model);
        removeByIds(Collections.singletonList(model.getId()));
        return model.getId();
    }
    @Transactional
    public long batchTransactionalClear7() {
        CacheModel model = new CacheModel("靓仔");
        save(model);
        updateBatchById(Collections.singletonList(new CacheModel(model.getId(), "旺仔")), DEFAULT_BATCH_SIZE);
        removeByIds(Collections.singletonList(model.getId()));
        return model.getId();
    }
}
