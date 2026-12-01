package rideflow.booking;

import java.util.Objects;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.VehicleCategory;

/**
 * 成员 2 正式代码：乘车请求类
 * 负责校验并保存一次叫车的原始信息，以及计算起点到终点的距离。
 */
public final class RideRequest {
    private final Passenger passenger;
    private final Location pickup;
    private final Location destination;
    private final int partySize;
    private final VehicleCategory category;
    private final int requestedMinute; // 兼容成员 3 DispatchService 统计等待时长

    public RideRequest(Passenger passenger, Location pickup, Location destination,
                       int partySize, VehicleCategory category) {
        this(passenger, pickup, destination, partySize, category, 0);
    }

    public RideRequest(Passenger passenger, Location pickup, Location destination,
                       int partySize, VehicleCategory category, int requestedMinute) {
        this.passenger = Objects.requireNonNull(passenger, "Passenger must not be null");
        this.pickup = Objects.requireNonNull(pickup, "Pickup location must not be null");
        this.destination = Objects.requireNonNull(destination, "Destination location must not be null");
        this.category = Objects.requireNonNull(category, "Vehicle category must not be null");

        if (partySize < 1 || partySize > 6) {
            throw new IllegalArgumentException("乘车人数必须在 1 到 6 人之间: " + partySize);
        }
        // 按 MEMBER1_GUIDE 规则：Economy/Premium 最多 4 座，5-6 人必须选 XL
        if (partySize > 4 && category != VehicleCategory.XL) {
            throw new IllegalArgumentException("5 到 6 人乘车必须选择 XL 车型，当前选择: " + category);
        }
        if (requestedMinute < 0) {
            throw new IllegalArgumentException("请求时间不能为负数: " + requestedMinute);
        }

        this.partySize = partySize;
        this.requestedMinute = requestedMinute;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public Location getPickup() {
        return pickup;
    }

    public Location getDestination() {
        return destination;
    }

    public int getPartySize() {
        return partySize;
    }

    public VehicleCategory getCategory() {
        return category;
    }

    public int getRequestedMinute() {
        return requestedMinute;
    }

    /**
     * 计算起点到终点的直线距离（单位：公里）
     */
    public double getTripDistanceKm() {
        return pickup.distanceTo(destination);
    }
}
