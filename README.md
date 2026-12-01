# RideFlow – Running Instructions

## Requirements

- Java JDK 21 or later.
- Apache Ant support in NetBeans.

## Run RideFlow in NetBeans

1.  Open the RideFlow project in NetBeans.
2.  Wait for NetBeans to finish loading the project.
3.  Right-click the **RideFlow** project.
4.  Select **Run** to start the interactive application.
5.  Use the numbered menu in the Output window to interact with
    RideFlow.
6.  Select `0` in the application menu to exit.

The application’s entry point is `rideflow.app.Main`.

## Build the Executable JAR

1.  In the NetBeans Projects panel, locate `build.xml`.
2.  Right-click `build.xml`.
3.  Select **Run Target**.
4.  Choose the `jar` target.
5.  After the build succeeds, find the generated executable at:

`dist/RideFlow.jar`

If you need to rebuild after changing the source code, run the `clean`
target first and then run the `jar` target.

## Run the Pre-scripted Demonstration

RideFlow includes `DemoScriptRunner`, a separate program that
automatically runs predefined scenarios. It demonstrates the application
without requiring you to enter each action manually.

To run it in NetBeans:

1.  Open `src/rideflow/app/DemoScriptRunner.java`.
2.  Right-click inside the file.
3.  Select **Run File** (or press `Shift + F6`).
4.  Read the demonstration output in the NetBeans Output window.

The demonstration runs three scenarios:

### Scenario 1 – Application setup and demo data

- Creates the demonstration application context.
- Checks that demonstration passengers and drivers are registered.
- Checks that the demonstration drivers are online.

### Scenario 2 – Input validation and error recovery

- Tries invalid menu input and out-of-range menu selections.
- Tries blank and unknown ride IDs.
- Exercises error handling and a wallet top-up.
- Checks that the application reports invalid actions and continues
  running.

### Scenario 3 – End-to-end demonstration

- Displays initial analytics and fleet status.
- Switches the matching strategy to balanced matching.
- Switches the pricing strategy to surge pricing.
- Registers an additional passenger.
- Books an Economy ride and displays its timestamps.
- Advances simulation time to complete the first ride.
- Books an XL ride for five passengers using the demo wallet.
- Displays the rides, final analytics, and driver earnings.

The scenarios use separate in-memory demonstration contexts. They do not
change or save data in the normal application. The second ride is booked
and included in the final listing; the script advances time to complete
the first ride, not the second.

## Run the Executable JAR

The generated file is `dist/RideFlow.jar`. If your operating system has
Java associated with `.jar` files, you can open the JAR with Java by
double-clicking it.

RideFlow is a console application. Depending on your operating system’s
Java file association, double-clicking may not open a visible
interactive console. For reliable interactive use, run the project from
NetBeans as described above.

## Troubleshooting

**NetBeans cannot find Java**

Configure NetBeans to use JDK 21 or later.

**The JAR is not generated**

Check that the `jar` target in `build.xml` completed successfully and
that `dist/RideFlow.jar` exists.

**The demonstration does not run**

Make sure the project has been built successfully, then open
`DemoScriptRunner.java` and use **Run File**. Run it from the NetBeans
project so that the Output window remains available.

**The application output is not visible after opening the JAR**

RideFlow is a console application. Use **Run** on the project in
NetBeans to interact with it through the Output window.
