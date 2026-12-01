package rideflow.booking;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import rideflow.fleet.UserDirectory;
import rideflow.model.Driver;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.VehicleCategory;

/**
 * 成员 2 正式代码：订单管理服务
 * 负责订单存储、ID 生成、乘客活跃订单冲突校验以及状态流转入口。
 * 注意：释放司机、重试排队、扣款均由成员 1 的 SimulationEngine 统一触发，这里绝不重复操作。
 */
public final class RideService {
    private final UserDirectory users;
    private final Map<String, Ride> rides = new LinkedHashMap<>();
    private int nextRideSequence = 1;

    public RideService(UserDirectory users) {
        this.users = Objects.requireNonNull(users, "UserDirectory must not be null");
    }

    /**
     * 兼容成员 3 独立测试类 DispatchModule 的无参构造调用
     */
    public RideService() {
        this.users = null;
    }

    /**
     * 创建并保存新订单：校验乘客已注册、人数车型合法、且该乘客当前没有其他活跃订单
     */
    public Ride requestRide(Passenger passenger, Location pickup, Location destination,
                            int partySize, VehicleCategory category, int minute) {
        Objects.requireNonNull(passenger, "Passenger must not be null");
        if (minute < 0) {
            throw new IllegalArgumentException("下单时间不能为负数: " + minute);
        }

        // 1. 若绑定了 UserDirectory，确认该乘客已正式注册
        if (users != null) {
            Passenger registered = users.getPassenger(passenger.getId());
            if (registered != passenger) {
                throw new IllegalArgumentException("请使用已在 UserDirectory 注册的乘客对象: " + passenger.getId());
            }
        }

        // 2. 同一乘客同时最多只能有 1 笔活跃订单
        boolean hasActive = rides.values().stream()
                .anyMatch(r -> r.getRequest().getPassenger().getId().equals(passenger.getId())
                        && r.getStatus().isActive());
        if (hasActive) {
            throw new IllegalStateException("乘客 " + passenger.getId() + " 当前已有进行中的订单，不能重复叫车");
        }

        // 3. 构造请求（内部校验起点、终点、人数 1-6 与 XL 车型规则）
        RideRequest request = new RideRequest(passenger, pickup, destination, partySize, category, minute);

        // 4. 生成唯一订单号并保存
        String rideId = String.format("R%03d", nextRideSequence++);
        Ride ride = new Ride(rideId, request, minute);
        rides.put(rideId, ride);
        return ride;
    }

    /**
     * 按 ID 查找订单，找不到时抛出 IllegalArgumentException（符合接口契约）
     */
    public Ride getRide(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("订单编号不能为空");
        }
        Ride ride = rides.get(id.strip());
        if (ride == null) {
            throw new IllegalArgumentException("找不到该订单编号: " + id);
        }
        return ride;
    }

    /**
     * 返回所有订单的不可修改快照列表（按创建顺序排列）
     */
    public List<Ride> listRides() {
        return List.copyOf(rides.values());
    }

    public void queueRide(String id, int minute) {
        getRide(id).queue(minute);
    }

    public void assignDriver(String id, Driver driver, double fare, int minute) {
        getRide(id).assign(driver, fare, minute);
    }

    public void markEnRoute(String id, int minute) {
        getRide(id).markEnRoute(minute);
    }

    public void startRide(String id, int minute) {
        getRide(id).startTrip(minute);
    }

    public void completeRide(String id, int minute) {
        getRide(id).complete(minute);
    }

    public void cancelRide(String id, int minute) {
        getRide(id).cancel(minute);
    }
}
