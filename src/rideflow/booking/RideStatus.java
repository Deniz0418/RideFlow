package rideflow.booking;

/**
 * 成员 2 正式代码：订单状态枚举
 * 实现了成员 1 接口契约要求的 isActive() 方法。
 */
public enum RideStatus {
    REQUESTED,    // 刚发起叫车请求
    QUEUED,       // 暂无空闲司机，进入等待队列
    ASSIGNED,     // 已分配司机
    EN_ROUTE,     // 司机正在赶往接驾点
    IN_PROGRESS,  // 乘客已上车，行程进行中
    COMPLETED,    // 行程已完成（终态）
    CANCELLED;    // 订单已取消（终态）

    /**
     * 判断订单是否仍处于活跃状态（未完成且未取消）。
     * 用于阻止同一乘客同时发起多笔活跃订单。
     */
    public boolean isActive() {
        return this != COMPLETED && this != CANCELLED;
    }
}
