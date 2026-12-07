// 业务回调调度抽象：协议线程 → 业务线程的派发位
package com.kurobridge.pure.core.server;

/** 业务回调调度器（平台 API 非线程安全时，主线程投递在各平台适配层实现）。 */
public interface BusinessScheduler {

    void dispatch(Runnable task);
}
