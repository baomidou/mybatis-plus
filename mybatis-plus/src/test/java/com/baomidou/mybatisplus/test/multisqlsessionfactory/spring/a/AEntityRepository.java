package com.baomidou.mybatisplus.test.multisqlsessionfactory.spring.a;

import com.baomidou.mybatisplus.spring.repository.CrudRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * @author nieqiurong
 */
@Service
public class AEntityRepository extends CrudRepository<AEntityMapper, AEntity> {

    @Autowired
    protected TransactionTemplate transactionTemplateA;
    @Transactional(rollbackFor = RuntimeException.class, transactionManager = "transactionManagerA")
    public void shouldSaveBatch(List<AEntity> aEntityList) {
        transactionTemplateA.execute((c) -> {
            this.saveBatch(aEntityList, DEFAULT_BATCH_SIZE);
            return null;
        });
    }

}
