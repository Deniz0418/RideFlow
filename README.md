# RideFlow – Ride-Sharing Simulation

## 1. Project Overview

RideFlow is a Java-based, command-line ride-sharing simulation. It
models the main operations of a ride-hailing service: passenger booking,
driver and vehicle management, driver matching, journey progression,
fare calculation, payment processing, and operational analytics.

The application uses a simulated city represented by two-dimensional
coordinates. Distances are measured in kilometres, and journey times are
calculated using a configurable average speed. The simulation is
event-based: the clock advances to scheduled pickup and
journey-completion events. Drivers do not move continuously between
simulation minutes; their recorded locations are updated when they reach
a pickup point or destination.

The project is organised into separate packages so that booking, fleet
management, dispatch, simulation, and finance have distinct
responsibilities while communicating through defined classes and
interfaces.

## 2. Workload Allocation

Complete the student IDs and names before submission. The workload
descriptions below reflect the current package and class structure. The
team should adjust them to match the work each person actually
completed. Any member who did not participate in the group discussion
and development must be marked **MISSING**, as required by the
assignment.

| Student ID           | Name                    | Workload Description                                                                                                                                                                                                                                                                                                                                         |
|:---------------------|:------------------------|:-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| \[Enter Student ID\] | \[Enter Member 1 name\] | Designed the core domain model and fleet-management components. Implemented the common user model, passenger and driver entities, vehicle hierarchy and categories, driver availability and assignment state, location representation, user directory, and fleet registration and eligibility checks. Contributed to the event-based simulation integration. |
| \[Enter Student ID\] | \[Enter Member 2 name\] | Implemented ride booking and the application interface. Developed ride requests, ride lifecycle and status handling, ride storage and validation, the application composition root, the interactive command-line menu, and scripted demonstration support.                                                                                                   |
| \[Enter Student ID\] | \[Enter Member 3 name\] | Implemented driver dispatch and matching. Developed the matching-strategy interface, nearest-driver and workload-balanced strategies, driver reservation coordination, FIFO waiting queue, and automatic retries when drivers become available.                                                                                                              |
| \[Enter Student ID\] | \[Enter Member 4 name\] | Implemented fare calculation, payment processing, financial records, and analytics. Developed standard and surge pricing, cash/card/wallet payment methods, payment retry and cancellation-fee handling, platform commission and driver earnings, transaction records, and operational reports.                                                              |

**Shared integration:** The simulation engine connects the booking,
fleet, dispatch, and finance components. Confirm the exact individual
contributions to integration, testing, documentation, and debugging with
the team before submitting the workload table.

## 3. System Overview and Main Features

### 3.1 Passenger and Driver Management

- Registers passenger and driver accounts in a shared user directory.
- Uses unique account IDs across passenger and driver records.
- Stores driver vehicle, location, availability, assignment,
  completed-ride count, and earnings information.
- Prevents a driver who is already assigned to a ride from being
  assigned to another ride.
- Supports setting drivers online or offline.

The default demonstration context registers three passengers (P001–P003)
and four drivers: D001 Alex (Economy), D002 Ben (Economy), D003 Clara
(Premium), and D004 David (XL). The demo context brings all four drivers
online.

### 3.2 Vehicle Categories

RideFlow supports three vehicle categories:

| Category |     Capacity | Description                    |
|:---------|-------------:|:-------------------------------|
| Economy  | 4 passengers | Standard vehicle               |
| Premium  | 4 passengers | Higher-priced vehicle category |
| XL       | 6 passengers | Larger-capacity vehicle        |

A ride request supports between one and six passengers. Requests for
five or six passengers must use an XL vehicle. The application does not
automatically upgrade a request to another category.

### 3.3 Ride Booking and Lifecycle

Passengers submit a ride request containing a pickup location,
destination, party size, and vehicle category. The system validates the
request, assigns a sequential ride ID, and records the simulated request
time.

The ride lifecycle is represented by these states:

`REQUESTED → QUEUED / ASSIGNED → EN_ROUTE → IN_PROGRESS → COMPLETED`

A ride may be cancelled before passenger pickup. Completed and cancelled
rides are terminal states. The system records request, assignment,
pickup, completion, and cancellation timestamps. A timestamp is set to
`-1` while its event has not occurred.

The booking service also prevents a passenger from holding more than one
active ride at a time.

### 3.4 Driver Matching and Waiting Queue

The dispatch module filters drivers by availability, vehicle category,
and passenger capacity. It supports two interchangeable matching
strategies:

- **Nearest Driver:** selects the eligible driver with the shortest
  distance to the pickup location.
- **Balanced Matching:** considers both pickup distance and the driver’s
  previous assignment count. A workload penalty discourages repeatedly
  assigning rides to the same driver.

If no eligible driver is available, the ride is placed in a first-in,
first-out (FIFO) waiting queue. The queue is retried when a driver
becomes available or another dispatch opportunity occurs. Driver
reservations are checked again at assignment time to prevent
double-booking.

### 3.5 Event-Based Journey Simulation

The simulation uses a virtual clock rather than real-time waiting or
continuous vehicle animation.

- The default simulated speed is 30 km/h.
- Travel duration is calculated from straight-line coordinate distance
  and rounded up to a whole simulated minute.
- Pickup arrival and journey completion are scheduled as events.
- The clock advances directly to the next scheduled event or the
  requested target time.
- Driver locations update at pickup arrival and journey completion, not
  at every intermediate minute.
- Completing or cancelling a ride releases the driver’s reservation and
  makes the driver available for another ride, where appropriate.

Minute zero corresponds to 10:00 in the simulated day.

### 3.6 Pricing

Standard pricing uses a base fare plus a per-kilometre rate:

`Standard fare = base fare + (trip distance × vehicle-category rate)`

The default rates are:

| Component |        Rate |
|:----------|------------:|
| Base fare |        2.50 |
| Economy   | 0.90 per km |
| Premium   | 1.40 per km |
| XL        | 1.70 per km |

Surge pricing applies a multiplier based on the number of eligible
drivers for the request:

| Eligible drivers | Multiplier |
|-----------------:|-----------:|
|          Unknown |       1.00 |
|                0 |       2.50 |
|                1 |       1.60 |
|                2 |       1.25 |
|              3–4 |       1.10 |
|        5 or more |       1.00 |

The final fare is rounded to two decimal places. A quoted fare is stored
when a driver is assigned so that it does not change later during the
ride.

### 3.7 Payments and Financial Records

The system supports three simulated payment methods:

- **Cash:** records a successful cash collection when given a valid
  positive charge.
- **Card:** validates a 16-digit card number using the Luhn checksum and
  declines a charge if it exceeds the remaining demo credit limit.
- **Wallet:** deducts charges from a prepaid balance and declines a
  charge when the balance is insufficient.

The demo card has a 50.00 spending limit. The demo wallet starts with a
100.00 balance. A failed payment is recorded as an attempt but is not
counted as revenue or driver earnings. Failed payments can be retried
after the payment method is replenished.

The default platform commission is 20% of a successful ride fare; the
remaining amount is credited to the driver. A cancellation fee may apply
when a ride is cancelled after driver assignment but before pickup. The
fee is 25% of the quoted fare, with a minimum of 1.00 and a maximum of
2.00. Cancellation fees are recorded as platform revenue and do not
generate driver earnings.

### 3.8 Operational Analytics

The analytics service produces a report containing:

- Total, completed, cancelled, active, and queued rides.
- Average passenger waiting time.
- Average journey duration.
- Quoted fares and successful/failed payment counts.
- Gross amount charged, platform revenue, and driver earnings.
- Cancellation-fee revenue.
- Vehicle-category usage and driver assignment distribution.
- Driver utilisation over the observed simulation period.

It can also compare reports produced by different dispatch strategies
using the same scenario.

## 4. UML Class Diagram

The editable UML class diagram is provided at:

`docs/RideFlow_UML.drawio`

Open the file with [diagrams.net (draw.io)](https://app.diagrams.net/)
to view, edit, or export it. The diagram is organised into three pages:

1.  **Domain Model and Booking:** user and vehicle inheritance, ride
    entities, fleet directory, and booking services.
2.  **Dispatch and Simulation:** matching strategies, waiting queue,
    fleet dispatch coordination, simulation clock, journey timing, and
    event orchestration.
3.  **Finance and Application:** pricing and payment strategies,
    transaction records, analytics, application wiring, command-line
    entry point, and verification runners.

The UML uses inheritance arrows for class extension, dashed realization
arrows for interface implementations, and associations or dependencies
for collaborating services.

## 5. Design Discussion: Object-Oriented Programming

### 5.1 Inheritance

RideFlow uses two abstract base classes to represent shared properties
and behaviour.

**User → Passenger and Driver**

`User` is abstract because the application works with specific account
types rather than creating generic user instances. It stores the common
account ID, name, and phone number. `Passenger` and `Driver` inherit
these fields and methods, while each subclass adds its own role-specific
responsibilities. A passenger submits ride requests; a driver has a
vehicle, location, availability state, assignment state, completed-ride
count, and earnings.

**Vehicle → EconomyVehicle, PremiumVehicle, and XLVehicle**

`Vehicle` is abstract because each actual vehicle belongs to a concrete
category. It stores the common vehicle plate and defines the abstract
methods `getCapacity()` and `getCategory()`. Each subclass supplies its
own capacity and category. This avoids repeating common vehicle identity
code and allows fleet eligibility checks to work through the shared
`Vehicle` type.

### 5.2 Polymorphism and Interfaces

RideFlow uses interfaces where different algorithms or behaviours must
be interchangeable.

**MatchingStrategy**

`NearestDriverStrategy` and `BalancedMatchingStrategy` implement
`MatchingStrategy`. `DispatchService` calls `chooseDriver()` through the
interface, so the matching algorithm can be changed without rewriting
the dispatch workflow.

**PricingStrategy**

`StandardPricing` and `SurgePricing` implement `PricingStrategy`.
`PricingService` holds a strategy and can replace it at runtime.
Dispatch therefore requests a fare without needing to know the internal
pricing formula.

**PaymentMethod**

`CashPayment`, `CardPayment`, and `WalletPayment` implement
`PaymentMethod`. `PaymentService` calls the common `charge()` operation.
Each payment type handles its own validation, balance or credit checks,
and result.

These interfaces reduce coupling and make it possible to add another
matching algorithm, pricing model, or payment method without redesigning
the services that use them.

### 5.3 Abstract Classes, Records, and Enumerations

- `User` and `Vehicle` are abstract classes because they provide shared
  state and common operations while requiring subclasses to provide
  role- or category-specific behaviour.
- `PaymentResult` is a record that represents the outcome of one payment
  attempt.
- `Transaction` is a record that stores the immutable details of a
  financial attempt, including its amount, method, result, timestamp,
  platform fee, and driver earnings.
- `RideStatus`, `DriverStatus`, `VehicleCategory`, and
  `Transaction.Kind` are enums. They restrict values to defined states
  and categories, reducing invalid or inconsistent values.

### 5.4 Generics and Collections

The project uses Java generics with standard collection types to store
strongly typed data. Examples include `Map<String, Ride>` for ride
storage, `List<Driver>` for driver collections, `Deque<String>` for the
waiting queue, and `Optional<Driver>` for a matching result that may be
empty. These types improve type safety and make the intended contents of
each collection explicit. The project does not define its own generic
class.

### 5.5 Exception Handling and Validation

The application validates user input and service calls before changing
system state. `IllegalArgumentException` is used for invalid values,
such as an invalid party size or a negative charge.
`IllegalStateException` is used when an operation is not permitted in
the current state, such as cancelling a completed ride or charging a
ride before it is completed. `Objects.requireNonNull()` is used to
reject missing required objects.

The command-line interface catches rejected actions and displays an
error message so that a user can continue using the application instead
of terminating the session.

### 5.6 Object-Oriented Design Principles

- **Encapsulation:** fields are generally private, and state changes are
  performed through methods that enforce validation and lifecycle rules.
- **Single Responsibility:** booking, dispatch, fleet, simulation,
  pricing, payment, and analytics logic are separated into dedicated
  classes and packages.
- **Composition:** `AppContext` creates and connects the shared service
  instances used by the application.
- **Strategy Pattern:** matching, pricing, and payment behaviour are
  represented by interfaces with interchangeable implementations.
- **Low coupling:** services depend on abstractions such as
  `MatchingStrategy`, `PricingStrategy`, and `PaymentMethod` where
  interchangeable behaviour is required.
- **Controlled state transitions:** `RideService` and `SimulationEngine`
  coordinate ride lifecycle events and related fleet or payment side
  effects.

## 6. Class Responsibilities

The following table describes the purpose of the implemented classes.

| Package      | Class                      | Purpose                                                                                                                                                     |
|:-------------|:---------------------------|:------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `app`        | `AppContext`               | Creates and wires the shared application services and demo data.                                                                                            |
| `app`        | `ConsoleMenu`              | Provides the interactive command-line interface and routes user actions to application services.                                                            |
| `app`        | `DemoScriptRunner`         | Runs a repeatable scripted demonstration through the console interface.                                                                                     |
| `app`        | `Main`                     | Application entry point; creates the demo context and starts the console menu.                                                                              |
| `booking`    | `BookingModule`            | Runs standalone booking verification checks.                                                                                                                |
| `booking`    | `Ride`                     | Stores one ride, its assigned driver, fare, lifecycle state, and event timestamps.                                                                          |
| `booking`    | `RideRequest`              | Immutable passenger request containing pickup, destination, party size, category, and request time.                                                         |
| `booking`    | `RideService`              | Creates and stores rides, enforces passenger booking rules, and coordinates valid lifecycle transitions.                                                    |
| `booking`    | `RideStatus`               | Defines the possible states of a ride.                                                                                                                      |
| `dispatch`   | `BalancedMatchingStrategy` | Selects drivers using distance and an assignment-count workload penalty.                                                                                    |
| `dispatch`   | `DispatchModule`           | Provides factory methods and standalone dispatch verification scenarios.                                                                                    |
| `dispatch`   | `DispatchService`          | Finds and reserves eligible drivers, calculates the assigned fare, and manages waiting-queue retries.                                                       |
| `dispatch`   | `MatchingStrategy`         | Interface for interchangeable driver-selection algorithms.                                                                                                  |
| `dispatch`   | `NearestDriverStrategy`    | Selects the eligible driver nearest to the pickup location.                                                                                                 |
| `dispatch`   | `WaitingQueue`             | Maintains ride IDs in FIFO order while no suitable driver is available.                                                                                     |
| `finance`    | `AnalyticsService`         | Calculates and renders operational and financial reports and strategy comparisons.                                                                          |
| `finance`    | `CardPayment`              | Simulates card charges, credit limits, card validation, and repayment.                                                                                      |
| `finance`    | `CashPayment`              | Simulates cash payment.                                                                                                                                     |
| `finance`    | `FinanceModule`            | Provides finance-service factory methods and standalone finance verification checks.                                                                        |
| `finance`    | `PaymentChecks`            | Package-private helper for validating charge amounts.                                                                                                       |
| `finance`    | `PaymentMethod`            | Interface shared by the simulated payment methods.                                                                                                          |
| `finance`    | `PaymentResult`            | Immutable result of a payment attempt.                                                                                                                      |
| `finance`    | `PaymentService`           | Records payment attempts, prevents duplicate successful charges, applies commission and cancellation fees, and credits driver earnings.                     |
| `finance`    | `PricingService`           | Holds and switches the active fare-calculation strategy.                                                                                                    |
| `finance`    | `PricingStrategy`          | Interface for interchangeable fare-calculation algorithms.                                                                                                  |
| `finance`    | `StandardPricing`          | Calculates base fare plus the vehicle-category distance rate.                                                                                               |
| `finance`    | `SurgePricing`             | Applies a demand multiplier to the standard fare based on eligible-driver availability.                                                                     |
| `finance`    | `Transaction`              | Immutable audit record for a ride fare or cancellation-fee attempt.                                                                                         |
| `finance`    | `WalletPayment`            | Simulates prepaid wallet balance, top-ups, charges, and insufficient-funds declines.                                                                        |
| `fleet`      | `FleetManager`             | Registers drivers and vehicles, filters eligible drivers, and manages reservations and availability.                                                        |
| `fleet`      | `FleetModule`              | Legacy placeholder from the original skeleton; fleet functionality is implemented by `FleetManager` and `UserDirectory`. It is not used by the application. |
| `fleet`      | `UserDirectory`            | Stores passenger and driver accounts and enforces unique user IDs.                                                                                          |
| `model`      | `Driver`                   | Represents a driver and tracks vehicle, location, status, assignment, workload, and earnings.                                                               |
| `model`      | `DriverStatus`             | Defines driver availability states.                                                                                                                         |
| `model`      | `EconomyVehicle`           | Economy vehicle implementation with a four-passenger capacity.                                                                                              |
| `model`      | `Location`                 | Immutable two-dimensional coordinates and straight-line distance calculation.                                                                               |
| `model`      | `Passenger`                | Represents a passenger account.                                                                                                                             |
| `model`      | `PremiumVehicle`           | Premium vehicle implementation with a four-passenger capacity.                                                                                              |
| `model`      | `User`                     | Abstract base class for shared passenger and driver account details.                                                                                        |
| `model`      | `Vehicle`                  | Abstract base class for common vehicle identity and category-specific capacity behaviour.                                                                   |
| `model`      | `VehicleCategory`          | Defines Economy, Premium, and XL categories.                                                                                                                |
| `model`      | `XLVehicle`                | XL vehicle implementation with a six-passenger capacity.                                                                                                    |
| `simulation` | `JourneySimulator`         | Calculates travel durations from distance and simulated speed.                                                                                              |
| `simulation` | `SimulationClock`          | Tracks and advances virtual simulation time.                                                                                                                |
| `simulation` | `SimulationEngine`         | Coordinates ride events, driver movement at event boundaries, dispatch retries, cancellation, and payment processing.                                       |

## 7. Project Structure

``` text
RideFlow/
├── README.md
├── build.xml
├── nbproject/
│   └── project.xml
├── docs/
│   ├── RideFlow_UML.drawio
│   ├── INTEGRATION_CONTRACTS.md
│   ├── MEMBER1_GUIDE.md
│   └── MEMBER2_GUIDE.md
└── src/
    └── rideflow/
        ├── app/
        ├── booking/
        ├── dispatch/
        ├── finance/
        │   └── MEMBER4.md
        ├── fleet/
        ├── model/
        └── simulation/
```

The root README is the consolidated project guide. The existing member
guides and integration notes are retained as supporting reference
documents. The project uses the standard Java source tree and an Ant
build file; it can be opened in NetBeans or compiled using Ant.

## 8. Build and Run Instructions

### Requirements

- JDK 21
- Apache Ant (or NetBeans with Ant support)

### Build the executable JAR

From the project root directory, run:

``` bash
ant clean jar
```

The executable file is created at:

``` text
dist/RideFlow.jar
```

### Run the application

``` bash
java -jar dist/RideFlow.jar
```

Alternatively, run the application directly through Ant:

``` bash
ant run
```

The interactive application starts from `rideflow.app.Main`.
`DemoScriptRunner` is an optional scripted demonstration; it is not
required to start the application.

## 9. Verification and Testing

After compiling the project with `ant clean jar`, the standalone
verification runners can be executed from the project root:

``` bash
java -cp build/classes rideflow.booking.BookingModule
java -cp build/classes rideflow.dispatch.DispatchModule
java -cp build/classes rideflow.finance.FinanceModule
java -cp build/classes rideflow.app.DemoScriptRunner
```

The current source version was checked using JDK 21. The project
compiled successfully, the booking verification runner reported 43
passed checks, the finance verification runner reported 64 checks with
no failures, the dispatch runner completed its nearest-driver,
queue-retry, and balanced-matching scenarios, and the scripted console
demonstration completed.

Recommended manual scenarios include:

1.  Submit a valid ride and advance the simulation until it is
    completed.
2.  Take all drivers offline, submit a ride, then bring one eligible
    driver online and verify that the waiting ride is assigned.
3.  Attempt to book five passengers in an Economy vehicle and confirm
    that the request is rejected.
4.  Attempt a second active ride for the same passenger and confirm that
    it is rejected.
5.  Cancel a ride after assignment but before pickup and inspect the
    cancellation-fee record.
6.  Use a wallet with insufficient funds, complete a ride, top up the
    wallet, and retry the failed payment.
7.  Switch between nearest-driver and balanced matching and compare the
    analytics output.

## 10. Scope and Limitations

RideFlow is an educational simulation, not a production ride-hailing
platform.

- It uses a command-line interface rather than a graphical or mobile
  interface.
- Locations are abstract two-dimensional coordinates; no map or GPS
  service is connected.
- Distances are straight-line distances rather than road-network
  distances.
- Payments are simulated; no real bank, card processor, or wallet
  provider is contacted.
- Application data is held in memory and is reset when the program
  restarts.
- The simulation runs locally and does not connect real passengers and
  drivers over a network.

These limitations keep the project focused on object-oriented design,
modular service integration, driver dispatch, event-based simulation,
payment logic, and analytics.

## 11. Final Submission Checklist

The assignment submission requires the following items:

- [ ] Executable JAR: `dist/RideFlow.jar`
- [ ] README text file: this file, containing instructions to build and
  run the application
- [ ] Complete source project folder, including `src/`, `build.xml`, and
  `nbproject/`
- [ ] Final UML class diagram: `docs/RideFlow_UML.drawio`
- [ ] Project report exported separately as a PDF, covering workload
  allocation, system overview, UML, and design discussion
- [ ] Completed workload table with accurate student IDs, names, and
  participation status
