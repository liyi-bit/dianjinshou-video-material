package com.reels.module.ai.queue;

import org.springframework.stereotype.Component;

import java.util.concurrent.locks.LockSupport;

/**
 * Worker 唤醒信号桥接组件。
 *
 * <p>AiTaskWorker 注册自身线程；AiTaskEnqueueService 入队后调 {@link #signal()}
 * 立即 unpark Worker，避免空闲时等待整个 Stream 轮询周期。</p>
 */
@Component
public class AiWorkerWakeupSignal {

    private volatile Thread workerThread;

    void register(Thread t) {
        workerThread = t;
    }

    public void signal() {
        Thread t = workerThread;
        if (t != null) {
            LockSupport.unpark(t);
        }
    }
}
