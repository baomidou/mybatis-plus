package com.baomidou.mybatisplus.test.multisqlsessionfactory.spring.b;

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
public class BEntityRepository extends CrudRepository<BEntityMapper, BEntity> {

    @Autowired
    private TransactionTemplate transactionTemplateB;
    @Transactional(rollbackFor = RuntimeException.class, transactionManager = "transactionManagerB")
    public void shouldSaveBatch(List<BEntity> bEntityList) {
        transactionTemplateB.execute((c) -> {
            saveBatch(bEntityList, DEFAULT_BATCH_SIZE);
            return null;
        });
    }

}
