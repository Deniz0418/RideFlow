package rideflow.app;

import java.util.Scanner;

/**
 * Application entry point.
 *
 * Bootstraps AppContext.withDemoData() and starts the interactive
 * ConsoleMenu.
 */
public final class Main {
    public static void main(String[] args) {
        AppContext app = AppContext.withDemoData();
        ConsoleMenu menu = new ConsoleMenu(app, new Scanner(System.in));
        menu.start();
    }
}
