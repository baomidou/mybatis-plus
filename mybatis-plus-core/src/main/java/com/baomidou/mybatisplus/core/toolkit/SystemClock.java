/*
 * Copyright (c) 2011-2025, baomidou (jobob@qq.com).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.baomidou.mybatisplus.core.toolkit;

import java.sql.Timestamp;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 高并发场景下System.currentTimeMillis()的性能问题的优化
 *
 * <p>
 * System.currentTimeMillis()的调用比new一个普通对象要耗时的多（具体耗时高出多少我还没测试过，有人说是100倍左右）
 * </p>
 * <p>
 * System.currentTimeMillis()之所以慢是因为去跟系统打了一次交道
 * </p>
 * <p>
 * 后台定时更新时钟，JVM退出时，线程自动回收
 * </p>
 * <p>
 * 10亿：43410,206,210.72815533980582%
 * </p>
 * <p>
 * 1亿：4699,29,162.0344827586207%
 * </p>
 * <p>
 * 1000万：480,12,40.0%
 * </p>
 * <p>
 * 100万：50,10,5.0%
 * </p>
 *
 * @author hubin
 * @since 2016-08-01
 */
public class SystemClock {

    private final long period;
    private final AtomicLong now;

    private SystemClock(long period) {
        this.period = period;
        this.now = new AtomicLong(System.currentTimeMillis());
        scheduleClockUpdating();
    }

    private static SystemClock instance() {
        return InstanceHolder.INSTANCE;
    }

    public static long now() {
        return instance().currentTimeMillis();
    }

    public static String nowDate() {
        return new Timestamp(instance().currentTimeMillis()).toString();
    }

    private void scheduleClockUpdating() {
        // Do not use a ScheduledThreadPoolExecutor here: with a 1ms period its
        // DelayedWorkQueue waits with sub-millisecond parkNanos calls, which do
        // not actually block on some JVMs (e.g. OpenJ9 21.0.9) and degrade into
        // a busy loop that saturates one CPU core. A plain daemon thread that
        // sleeps for the whole period between updates avoids that path while
        // keeping the same cached-time semantics.
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(period);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                now.set(System.currentTimeMillis());
            }
        }, "System Clock");
        thread.setDaemon(true);
        thread.start();
    }

    private long currentTimeMillis() {
        return now.get();
    }

    private static class InstanceHolder {

        public static final SystemClock INSTANCE = new SystemClock(1);
    }
}
