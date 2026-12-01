package rideflow.app;

import java.util.Scanner;

/**
 * MEMBER 2 — application entry point.
 *
 * <p>Bootstraps {@link AppContext#withDemoData()} and starts the interactive
 * {@link ConsoleMenu}.</p>
 */
public final class Main {
    public static void main(String[] args) {
        AppContext app = AppContext.withDemoData();
        ConsoleMenu menu = new ConsoleMenu(app, new Scanner(System.in));
        menu.start();
    }
}
