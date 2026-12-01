package rideflow.booking;

import java.util.Locale;
import java.util.Objects;
import rideflow.model.Driver;

/**
 * 成员 2 正式代码：订单实体类
 * 负责维护订单生命周期状态、严格拦截非法状态切换，并记录 5 个关键时间戳供成员 4 统计分析。
 */
public final class Ride {
    private final String id;
    private final RideRequest request;
    private RideStatus status;
    private Driver driver;
    private double quotedFare;

    // 5 个关键事件时间戳（单位：模拟分钟数；未发生一律为 -1）
    private final int requestedAt;
    private int assignedAt = -1;
    private int pickupAt = -1;
    private int completedAt = -1;
    private int cancelledAt = -1;

    public Ride(String id, RideRequest request, int minute) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("订单编号不能为空");
        }
        if (minute < 0) {
            throw new IllegalArgumentException("创建时间不能为负数: " + minute);
        }
        this.id = id.strip();
        this.request = Objects.requireNonNull(request, "RideRequest must not be null");
        this.status = RideStatus.REQUESTED;
        this.driver = null;
        this.quotedFare = 0.0;
        this.requestedAt = minute;
    }

    public String getId() { return id; }
    public RideRequest getRequest() { return request; }
    public RideStatus getStatus() { return status; }
    public Driver getDriver() { return driver; }
    public double getQuotedFare() { return quotedFare; }
    public int getRequestedAt() { return requestedAt; }
    public int getAssignedAt() { return assignedAt; }
    public int getPickupAt() { return pickupAt; }
    public int getCompletedAt() { return completedAt; }
    public int getCancelledAt() { return cancelledAt; }

    /**
     * REQUESTED / QUEUED -> QUEUED（无可用司机时进入排队）
     */
    void queue(int minute) {
        requireNonBackwards(minute, requestedAt, "queue");
        if (status != RideStatus.REQUESTED && status != RideStatus.QUEUED) {
            throw new IllegalStateException("当前状态无法进入等待队列: " + status);
        }
        this.status = RideStatus.QUEUED;
    }

    /**
     * 兼容成员 3 DispatchService 直接调用 ride.setStatus(...) 的写法
     */
    public void setStatus(RideStatus nextStatus) {
        Objects.requireNonNull(nextStatus, "Status must not be null");
        if (nextStatus == RideStatus.QUEUED && status == RideStatus.REQUESTED) {
            this.status = RideStatus.QUEUED;
        } else if (nextStatus == RideStatus.CANCELLED
                && (status == RideStatus.REQUESTED || status == RideStatus.QUEUED
                || status == RideStatus.ASSIGNED || status == RideStatus.EN_ROUTE)) {
            this.status = RideStatus.CANCELLED;
        } else if (nextStatus != this.status) {
            throw new IllegalStateException("不允许直接将订单从 " + status + " 修改为 " + nextStatus);
        }
    }

    /**
     * REQUESTED / QUEUED -> ASSIGNED（分配司机与报价车费）
     */
    public void assign(Driver driver, double fare, int minute) {
        Objects.requireNonNull(driver, "Driver must not be null");
        if (!Double.isFinite(fare) || fare < 0) {
            throw new IllegalArgumentException("报价车费必须为非负有效数字: " + fare);
        }
        requireNonBackwards(minute, requestedAt, "assign");
        if (status != RideStatus.REQUESTED && status != RideStatus.QUEUED) {
            throw new IllegalStateException("只有 REQUESTED 或 QUEUED 订单可以派单，当前: " + status);
        }
        this.driver = driver;
        this.quotedFare = fare;
        this.assignedAt = minute;
        this.status = RideStatus.ASSIGNED;
    }

    /**
     * ASSIGNED -> EN_ROUTE（司机开始前往接驾点）
     */
    void markEnRoute(int minute) {
        requireNonBackwards(minute, assignedAt, "markEnRoute");
        if (status != RideStatus.ASSIGNED) {
            throw new IllegalStateException("只有 ASSIGNED 订单可以切换为 EN_ROUTE，当前: " + status);
        }
        this.status = RideStatus.EN_ROUTE;
    }

    /**
     * EN_ROUTE -> IN_PROGRESS（接到乘客，正式开始行程）
     */
    public void startTrip(int minute) {
        requireNonBackwards(minute, assignedAt, "startTrip");
        if (status != RideStatus.EN_ROUTE) {
            throw new IllegalStateException("只有 EN_ROUTE 订单可以开始行程，当前: " + status);
        }
        this.pickupAt = minute;
        this.status = RideStatus.IN_PROGRESS;
    }

    /**
     * IN_PROGRESS -> COMPLETED（到达目的地，完成行程）
     */
    public void complete(int minute) {
        requireNonBackwards(minute, pickupAt, "complete");
        if (status != RideStatus.IN_PROGRESS) {
            throw new IllegalStateException("只有 IN_PROGRESS 订单可以完成，当前: " + status);
        }
        this.completedAt = minute;
        this.status = RideStatus.COMPLETED;
    }

    /**
     * 取消订单：严格按规则，仅允许在接驾前取消（IN_PROGRESS 及终态禁止取消）
     */
    public void cancel(int minute) {
        int baseline = Math.max(requestedAt, assignedAt);
        requireNonBackwards(minute, baseline, "cancel");
        if (status != RideStatus.REQUESTED
                && status != RideStatus.QUEUED
                && status != RideStatus.ASSIGNED
                && status != RideStatus.EN_ROUTE) {
            throw new IllegalStateException("行程已开始或已结束，无法取消，当前状态: " + status);
        }
        this.cancelledAt = minute;
        this.status = RideStatus.CANCELLED;
    }

    private void requireNonBackwards(int minute, int minAllowed, String action) {
        if (minute < 0 || minute < minAllowed) {
            throw new IllegalArgumentException(
                    action + " 时间不能早于上一事件时间（传入=" + minute + "，要求>=" + minAllowed + "）");
        }
    }

    @Override
    public String toString() {
        String driverInfo = (driver == null) ? "未分配" : driver.getId() + "(" + driver.getName() + ")";
        return String.format(Locale.ROOT,
                "订单[%s] | 状态: %-11s | 乘客: %s | 司机: %s | 车型: %s(%d人) | 距离: %.2fkm | 车费: $%.2f",
                id,
                status,
                request.getPassenger().getId(),
                driverInfo,
                request.getCategory(),
                request.getPartySize(),
                request.getTripDistanceKm(),
                quotedFare);
    }
}
