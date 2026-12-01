package rideflow.app;

import java.util.Objects;
import rideflow.booking.RideService;
import rideflow.dispatch.DispatchService;
import rideflow.dispatch.NearestDriverStrategy;
import rideflow.finance.AnalyticsService;
import rideflow.finance.CashPayment;
import rideflow.finance.PaymentMethod;
import rideflow.finance.PaymentService;
import rideflow.finance.PricingService;
import rideflow.finance.SurgePricing;
import rideflow.fleet.FleetManager;
import rideflow.fleet.UserDirectory;
import rideflow.model.Driver;
import rideflow.model.EconomyVehicle;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.PremiumVehicle;
import rideflow.model.XLVehicle;
import rideflow.simulation.JourneySimulator;
import rideflow.simulation.SimulationClock;
import rideflow.simulation.SimulationEngine;

/**
 * 成员 2 正式代码：全局应用上下文
 * 负责将全组 4 位成员的共享服务各自只实例化一次并完整串联，同时提供预装演示数据的方法。
 */
public final class AppContext {
    // 严格保留成员 1 契约规定的公开字段名
    public final UserDirectory users;
    public final FleetManager fleet;
    public final RideService rides;
    public final DispatchService dispatch;
    public final PaymentService payments;
    public final SimulationClock clock;
    public final SimulationEngine simulation;

    // 额外暴露计价、仿真速度、分析报表服务，供控制台菜单使用
    public final PricingService pricing;
    public final JourneySimulator journeys;
    public final AnalyticsService analytics;

    public AppContext() {
        this(new CashPayment());
    }

    public AppContext(PaymentMethod defaultPaymentMethod) {
        Objects.requireNonNull(defaultPaymentMethod, "Default payment method must not be null");

        // 1. 底层目录、车队、时钟、路程计算（成员 1）
        this.users = new UserDirectory();
        this.fleet = new FleetManager(users);
        this.clock = new SimulationClock();
        this.journeys = new JourneySimulator();

        // 2. 订单管理服务（成员 2）
        this.rides = new RideService(users);

        // 3. 计价与支付服务（成员 4）
        this.pricing = new PricingService(new SurgePricing());
        this.payments = new PaymentService();

        // 4. 派单调度服务（成员 3）
        this.dispatch = new DispatchService(fleet, rides, new NearestDriverStrategy(), pricing);

        // 5. 仿真引擎（成员 1）——串联全组服务
        this.simulation = new SimulationEngine(
                clock, journeys, fleet, rides, dispatch, payments, defaultPaymentMethod);

        // 6. 运营统计分析服务（成员 4）
        this.analytics = new AnalyticsService(rides, fleet, payments);
    }

    /**
     * 创建自带演示乘客和车队的上下文，方便直接启动演示。
     * 注意：按成员 1 规则，新注册的司机默认是 OFFLINE，必须调用 simulation.setDriverOnline 上线。
     */
    public static AppContext withDemoData() {
        AppContext ctx = new AppContext(new CashPayment());

        // 注册 3 位演示乘客
        ctx.users.registerPassenger(new Passenger("P001", "Alice", "9001-0001"));
        ctx.users.registerPassenger(new Passenger("P002", "Bob", "9001-0002"));
        ctx.users.registerPassenger(new Passenger("P003", "Charlie", "9001-0003"));

        // 注册 4 位涵盖全部车型的演示司机并上线
        ctx.fleet.registerDriver(new Driver("D001", "Alex", new EconomyVehicle("SGA-1001"), new Location(0, 0)));
        ctx.fleet.registerDriver(new Driver("D002", "Ben", new EconomyVehicle("SGA-1002"), new Location(3, 2)));
        ctx.fleet.registerDriver(new Driver("D003", "Clara", new PremiumVehicle("SGB-2001"), new Location(1, 4)));
        ctx.fleet.registerDriver(new Driver("D004", "David", new XLVehicle("SGC-3001"), new Location(2, 1)));

        ctx.simulation.setDriverOnline("D001", true);
        ctx.simulation.setDriverOnline("D002", true);
        ctx.simulation.setDriverOnline("D003", true);
        ctx.simulation.setDriverOnline("D004", true);

        return ctx;
    }
}
