package rideflow.app;

import java.util.Scanner;

/**
 * 成员 2 正式代码：程序主入口
 * 在 IntelliJ IDEA 里点击左侧绿色三角形即可启动完整系统。
 */
public final class Main {
    public static void main(String[] args) {
        AppContext app = AppContext.withDemoData();
        ConsoleMenu menu = new ConsoleMenu(app, new Scanner(System.in));
        menu.start();
    }
}
