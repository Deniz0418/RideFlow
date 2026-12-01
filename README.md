# RideFlow – Running Instructions

## 1. Requirements

- Java Development Kit (JDK) 21 or later.
- The supplied `RideFlow.jar` executable.

To check that Java is installed, open a terminal or command prompt and
run:

``` bash
java -version
```

The output should show Java version 21 or later.

## 2. Run the Executable

1.  Download `RideFlow.jar`.
2.  Place it in a folder of your choice.
3.  Open a terminal or command prompt in that folder.
4.  Run:

``` bash
java -jar RideFlow.jar
```

The RideFlow command-line menu will appear. Follow the on-screen
instructions and enter the number corresponding to the operation you
want to perform.

## 3. Run on Windows

1.  Open the folder containing `RideFlow.jar` in File Explorer.
2.  Click the folder’s address bar, type `cmd`, and press Enter.
3.  Run:

``` bat
java -jar RideFlow.jar
```

## 4. Run on macOS or Linux

1.  Open Terminal.
2.  Navigate to the folder containing the JAR. For example:

``` bash
cd ~/Downloads
```

3.  Run:

``` bash
java -jar RideFlow.jar
```

## 5. Using the Application

RideFlow runs in the terminal and is controlled through its numbered
menu.

- Enter a menu number to select an operation.
- Follow the prompts to enter passenger IDs, locations, vehicle
  categories, and other requested information.
- Use the simulation-time option to advance the virtual clock and
  trigger scheduled pickup and journey-completion events.
- Select the exit option when you have finished.

The application uses demonstration data and simulated payments. No real
ride, payment, map, or GPS service is contacted. Data is stored in
memory and resets when the application is restarted.

## 6. Troubleshooting

**‘java’ is not recognized or command not found**

Java is not installed or is not available on your system PATH. Install
JDK 21 or later, then reopen the terminal and check with
`java -version`.

**Unable to access jarfile RideFlow.jar**

Make sure the terminal is in the same folder as `RideFlow.jar`, or run
the command using the full path to the file.

**The window closes immediately**

Run the JAR from Command Prompt or Terminal using the command above.
This keeps the console open so you can interact with the application and
read its output.

## 7. Optional: Build from Source

If you have the complete source project and Apache Ant installed, open a
terminal in the project root directory and run:

``` bash
ant clean jar
```

The executable will be generated at:

``` text
dist/RideFlow.jar
```

Run the generated executable with:

``` bash
java -jar dist/RideFlow.jar
```
