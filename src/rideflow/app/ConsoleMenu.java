package rideflow.app;

import java.util.List;
import java.util.Objects;
import java.util.Scanner;
import rideflow.booking.Ride;
import rideflow.dispatch.BalancedMatchingStrategy;
import rideflow.dispatch.NearestDriverStrategy;
import rideflow.finance.CardPayment;
import rideflow.finance.CashPayment;
import rideflow.finance.PaymentMethod;
import rideflow.finance.StandardPricing;
import rideflow.finance.SurgePricing;
import rideflow.finance.WalletPayment;
import rideflow.model.Driver;
import rideflow.model.EconomyVehicle;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.PremiumVehicle;
import rideflow.model.Vehicle;
import rideflow.model.VehicleCategory;
import rideflow.model.XLVehicle;

/**
 * 成员 2 正式代码：控制台交互菜单
 * 统一通过 SimulationEngine 执行下单、取消、推进时间和上下线操作，确保全系统状态同步。
 */
public final class ConsoleMenu {
    private final AppContext app;
    private final Scanner in;

    // 保留共享的演示卡和演示钱包，方便连续演示余额消耗与失败重试场景
    private final CardPayment demoCard = CardPayment.demoCard();
    private final WalletPayment demoWallet = WalletPayment.demoWallet();

    public ConsoleMenu(AppContext app, Scanner in) {
        this.app = Objects.requireNonNull(app, "AppContext must not be null");
        this.in = Objects.requireNonNull(in, "Scanner must not be null");
    }

    public void start() {
        boolean running = true;
        System.out.println("=================================================");
        System.out.println("         RideFlow 网约车调度仿真系统 (CLI)        ");
        System.out.println("=================================================");

        while (running) {
            printMenu();
            int choice = readInt("请输入功能编号 (0-9): ");
            try {
                switch (choice) {
                    case 1 -> handleRequestRide();
                    case 2 -> handleListRides();
                    case 3 -> handleFindRide();
                    case 4 -> handleCancelRide();
                    case 5 -> handleAdvanceTime();
                    case 6 -> handleRegisterUserOrDriver();
                    case 7 -> handleToggleDriverOnline();
                    case 8 -> handleSwitchStrategies();
                    case 9 -> handleViewAnalyticsAndStatus();
                    case 0 -> {
                        running = false;
                        System.out.println("系统已安全退出！");
                    }
                    default -> System.out.println("无效选项，请输入 0 到 9 之间的数字。");
                }
            } catch (Exception e) {
                System.out.println("[操作失败] " + e.getMessage());
            }
            System.out.println();
        }
    }

    private void printMenu() {
        System.out.println("当前仿真时间: " + app.simulation.timeLabel()
                + " (第 " + app.simulation.now() + " 分钟)");
        System.out.println("-------------------------------------------------");
        System.out.println("1. 发起新叫车请求 (Request Ride)");
        System.out.println("2. 查看所有订单 (List All Rides)");
        System.out.println("3. 查询单个订单详情 (Find Ride)");
        System.out.println("4. 取消订单 (Cancel Ride)");
        System.out.println("5. 推进仿真时间 (Advance Time)");
        System.out.println("6. 注册新乘客 / 注册新司机 (Register User/Driver)");
        System.out.println("7. 切换司机上下线状态 (Set Driver Online/Offline)");
        System.out.println("8. 切换派单或计价策略 (Switch Matching/Pricing)");
        System.out.println("9. 查看运营统计报告与车队状态 (Analytics & Fleet)");
        System.out.println("0. 退出系统 (Exit)");
        System.out.println("-------------------------------------------------");
    }

    private void handleRequestRide() {
        System.out.println("--- 发起新叫车请求 ---");
        String passengerId = readNonEmpty("请输入乘客 ID (演示已有 P001/P002/P003): ");
        Passenger passenger;
        if (app.users.findUser(passengerId).isPresent()) {
            passenger = app.users.getPassenger(passengerId);
            System.out.println("已找到已注册乘客: " + passenger.getId() + " (" + passenger.getName() + ")");
        } else {
            String name = readNonEmpty("该乘客尚未注册，请输入姓名自动注册: ");
            passenger = new Passenger(passengerId, name);
            app.users.registerPassenger(passenger);
            System.out.println("新乘客注册成功: " + passenger.getId());
        }

        double pickupX = readDouble("上车点 X 坐标 (km): ");
        double pickupY = readDouble("上车点 Y 坐标 (km): ");
        double destX = readDouble("目的地 X 坐标 (km): ");
        double destY = readDouble("目的地 Y 坐标 (km): ");
        int partySize = readInt("乘车人数 (1-6，5-6人需选XL): ");
        VehicleCategory category = readCategory();
        PaymentMethod method = readPaymentMethod();

        Ride ride = app.simulation.submitRide(
                passenger,
                new Location(pickupX, pickupY),
                new Location(destX, destY),
                partySize,
                category,
                method
        );
        System.out.println("叫车请求已提交！当前状态：");
        System.out.println(ride);
    }

    private void handleListRides() {
        System.out.println("--- 当前所有订单 ---");
        List<Ride> all = app.rides.listRides();
        if (all.isEmpty()) {
            System.out.println("暂无任何订单记录。");
            return;
        }
        for (Ride r : all) {
            System.out.println(r);
        }
    }

    private void handleFindRide() {
        String rideId = readNonEmpty("请输入订单编号 (如 R001): ");
        Ride ride = app.rides.getRide(rideId);
        System.out.println(ride);
        System.out.printf("时间戳 -> 下单:%d | 派单:%d | 接驾:%d | 完成:%d | 取消:%d%n",
                ride.getRequestedAt(), ride.getAssignedAt(),
                ride.getPickupAt(), ride.getCompletedAt(), ride.getCancelledAt());
    }

    private void handleCancelRide() {
        String rideId = readNonEmpty("请输入要取消的订单编号 (如 R001): ");
        Ride cancelled = app.simulation.cancelRide(rideId);
        System.out.println("订单已取消：" + cancelled);
    }

    private void handleAdvanceTime() {
        int minutes = readInt("请输入要推进的分钟数 (例如 1 或 5): ");
        app.simulation.advanceMinutes(minutes);
        System.out.println("仿真时间已推进至: " + app.simulation.timeLabel()
                + " (第 " + app.simulation.now() + " 分钟)");
        handleListRides();
    }

    private void handleRegisterUserOrDriver() {
        System.out.println("1. 注册新乘客   2. 注册新司机");
        int sub = readInt("请选择 (1-2): ");
        if (sub == 1) {
            String id = readNonEmpty("新乘客 ID (如 P004): ");
            String name = readNonEmpty("乘客姓名: ");
            app.users.registerPassenger(new Passenger(id, name));
            System.out.println("乘客注册成功: " + id);
        } else if (sub == 2) {
            String id = readNonEmpty("新司机 ID (如 D005): ");
            String name = readNonEmpty("司机姓名: ");
            String plate = readNonEmpty("车牌号 (如 SGD-4001): ");
            VehicleCategory category = readCategory();
            double x = readDouble("初始位置 X 坐标: ");
            double y = readDouble("初始位置 Y 坐标: ");

            Vehicle vehicle = switch (category) {
                case ECONOMY -> new EconomyVehicle(plate);
                case PREMIUM -> new PremiumVehicle(plate);
                case XL -> new XLVehicle(plate);
            };
            app.fleet.registerDriver(new Driver(id, name, vehicle, new Location(x, y)));
            app.simulation.setDriverOnline(id, true); // 注册后默认上线并触发等待队列重试
            System.out.println("司机注册并上线成功: " + id);
        } else {
            System.out.println("无效选项。");
        }
    }

    private void handleToggleDriverOnline() {
        String driverId = readNonEmpty("请输入司机 ID (如 D001): ");
        System.out.println("1. 上线 (AVAILABLE)   2. 下线 (OFFLINE)");
        int action = readInt("请选择 (1-2): ");
        if (action == 1) {
            app.simulation.setDriverOnline(driverId, true);
            System.out.println("司机 " + driverId + " 已上线。");
        } else if (action == 2) {
            app.simulation.setDriverOnline(driverId, false);
            System.out.println("司机 " + driverId + " 已下线。");
        } else {
            System.out.println("无效选项。");
        }
    }

    private void handleSwitchStrategies() {
        System.out.println("1. 派单策略 -> 最近司机 (NearestDriverStrategy)");
        System.out.println("2. 派单策略 -> 负载均衡 (BalancedMatchingStrategy)");
        System.out.println("3. 计价策略 -> 标准计价 (StandardPricing)");
        System.out.println("4. 计价策略 -> 供需动态加价 (SurgePricing)");
        int opt = readInt("请选择 (1-4): ");
        switch (opt) {
            case 1 -> {
                app.dispatch.setStrategy(new NearestDriverStrategy());
                System.out.println("已切换为：最近司机匹配策略。");
            }
            case 2 -> {
                app.dispatch.setStrategy(new BalancedMatchingStrategy());
                System.out.println("已切换为：负载均衡匹配策略。");
            }
            case 3 -> {
                app.pricing.setStrategy(new StandardPricing());
                System.out.println("已切换为：标准计价策略。");
            }
            case 4 -> {
                app.pricing.setStrategy(new SurgePricing());
                System.out.println("已切换为：供需动态加价策略。");
            }
            default -> System.out.println("无效选项。");
        }
    }

    private void handleViewAnalyticsAndStatus() {
        System.out.println(app.analytics.summary(app.simulation.now()));
        System.out.println("--- 当前车队司机状态 ---");
        for (Driver d : app.fleet.listDrivers()) {
            System.out.printf("司机[%s - %s] | 车型:%s | 状态:%s | 位置:%s | 完成单:%d | 收入:$%.2f%n",
                    d.getId(), d.getName(), d.getVehicle().getCategory(),
                    d.getStatus(), d.getLocation(), d.getCompletedRides(), d.getEarnings());
        }
        System.out.println("当前等待队列: " + app.dispatch.getWaitingRideIds());
    }

    // ================= 输入防错工具方法 =================

    private int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Integer.parseInt(in.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("输入格式不对，请输入有效整数！");
            }
        }
    }

    private double readDouble(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Double.parseDouble(in.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("输入格式不对，请输入有效数字（如 2.5）！");
            }
        }
    }

    private String readNonEmpty(String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = in.nextLine().trim();
            if (!s.isEmpty()) return s;
            System.out.println("输入不能为空，请重新输入！");
        }
    }

    private VehicleCategory readCategory() {
        while (true) {
            System.out.println("请选择车型: 1. ECONOMY(4座)  2. PREMIUM(4座)  3. XL(6座)");
            int c = readInt("请输入车型编号 (1-3): ");
            switch (c) {
                case 1 -> { return VehicleCategory.ECONOMY; }
                case 2 -> { return VehicleCategory.PREMIUM; }
                case 3 -> { return VehicleCategory.XL; }
                default -> System.out.println("只能输入 1、2 或 3！");
            }
        }
    }

    private PaymentMethod readPaymentMethod() {
        while (true) {
            System.out.printf("请选择支付方式: 1. 现金(Cash)  2. 演示银行卡(Card)  3. 演示钱包(Wallet 余额$%.2f)%n",
                    demoWallet.getBalance());
            int c = readInt("请输入编号 (1-3): ");
            switch (c) {
                case 1 -> { return new CashPayment(); }
                case 2 -> { return demoCard; }
                case 3 -> { return demoWallet; }
                default -> System.out.println("只能输入 1、2 或 3！");
            }
        }
    }
}
