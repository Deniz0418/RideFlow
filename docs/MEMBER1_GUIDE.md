# Member 1: Model, Fleet and Simulation Guide

**Current state:** The source tree contains implementations from all four members. This guide explains Member 1's packages and the event-based simulation used by the integrated application.

## `src/rideflow/model`

| File | What it does | Why it exists |
|---|---|---|
| `User.java` | Abstract parent with a permanent ID and editable name/phone. Rejects blank IDs and names; phone is optional. | Avoids duplicating common account details in Passenger and Driver. |
| `Passenger.java` | A concrete User representing someone booking a ride. | Booking owns active-ride rules and ride history. |
| `Driver.java` | A concrete User with one vehicle, current position, status, reserved ride ID, completed-ride count, busy minutes and earnings total. Guards assignment, release, relocation and online/offline changes. | Provides one shared driver state for dispatch, simulation and analytics. |
| `Vehicle.java` | Abstract vehicle parent. Stores a normalized plate and declares `getCapacity()` and `getCategory()`. `canCarry()` checks party size. | Demonstrates abstraction and polymorphism. |
| `EconomyVehicle.java` | Economy category with four passenger seats. | Concrete vehicle type. |
| `PremiumVehicle.java` | Premium category with four passenger seats. | Concrete vehicle type; fare rules belong to Member 4. |
| `XLVehicle.java` | XL category with six passenger seats. | Supports groups of five or six. |
| `Location.java` | Immutable `(x, y)` kilometre coordinates with finite-value validation and straight-line distance calculation. | Gives every module the same coordinate and distance representation. |
| `VehicleCategory.java` | `ECONOMY`, `PREMIUM` and `XL`. | Avoids error-prone category strings. |
| `DriverStatus.java` | `AVAILABLE`, `ASSIGNED` and `OFFLINE`. | Restricts driver availability to the agreed states. |

## `src/rideflow/fleet`

| File | What it does |
|---|---|
| `UserDirectory.java` | Registers passenger and driver accounts in one directory, prevents duplicate IDs across both types, performs typed lookups and returns unmodifiable list snapshots. |
| `FleetManager.java` | Registers drivers and prevents duplicate vehicle plates. Finds available drivers with matching category and capacity, reserves/releases drivers, controls online/offline state and updates location at journey events. It rechecks availability when reserving so stale eligibility lists cannot double-book a driver. |

The important safety rule is **release a driver only if the ride ID matches the current reservation**. A stale cancellation for R001 must not free a driver who is now assigned to R002. Drivers begin OFFLINE and must be brought online through SimulationEngine.

## `src/rideflow/simulation`

Continuous driver movement is intentionally absent. The simulation calculates travel durations and processes pickup/completion events only.

| File | What it does |
|---|---|
| `SimulationClock.java` | Stores elapsed integer minutes. It can advance by one minute or jump directly to a scheduled event/target minute. Minute zero is 10:00; labels include a day number after midnight. |
| `JourneySimulator.java` | Uses a configurable fixed speed, default 30 km/h, to calculate whole-minute travel durations. It does not calculate intermediate positions. |
| `SimulationEngine.java` | Coordinates Booking, Fleet, Dispatch and Finance. It schedules pickup and completion events, updates driver location only when an event occurs, releases drivers, retries the waiting queue, handles cancellation fees and manages payment retries. |

## How one ride progresses

Example: driver at `(-1, 0)`, pickup `(0, 0)`, destination `(1, 0)`, speed 30 km/h.

| Elapsed minute | Driver location | Ride status | What happened |
|---|---|---|---|
| 0 | `(-1, 0)` | EN_ROUTE | Dispatch reserved the driver; the pickup event is scheduled for minute 2. |
| 1 | `(-1, 0)` | EN_ROUTE | The driver is travelling; no intermediate location is calculated. |
| 2 | `(0, 0)` | IN_PROGRESS | Pickup event: driver reaches pickup and Booking records pickup time. |
| 3 | `(0, 0)` | IN_PROGRESS | Waiting for the completion event; location remains at the pickup point. |
| 4 | `(1, 0)` | COMPLETED | Completion event: driver reaches destination, Booking completes the ride, Fleet releases the driver and Finance attempts payment. |

Each ride has its own scheduled events. Simultaneous journeys can progress during the same simulated interval; event checks are processed sequentially by the Java application but do not make journeys run one after another.

## Rules used by the implementation

- Coordinates are kilometres; distance is Euclidean; default travel speed is 30 km/h.
- Vehicle category must match exactly. Economy/Premium capacity is four; XL capacity is six.
- Drivers begin OFFLINE. Register through FleetManager and bring online through SimulationEngine.
- A passenger can have one active ride at a time.
- Cancellation is allowed in `REQUESTED`, `QUEUED`, `ASSIGNED` and `EN_ROUTE`; it is refused at or after pickup.
- Pickup begins the passenger trip immediately; there is no boarding delay.
- Each travel leg is rounded up to whole minutes. A zero-distance leg takes zero minutes.
- Driver location changes only at pickup and completion. Cancelling before pickup leaves the driver at the last recorded location; no partial travel is represented.
- Busy minutes include pickup and passenger travel, including a later-cancelled assignment. Completed-ride counts exclude cancellations.
- Finance owns payment records and successful earnings credit. A normal declined payment remains pending for an explicit retry; a successful payment is never charged twice.
- Nothing sleeps or uses background threads. The simulation is deterministic for identical scenario inputs and strategies.

## Integration responsibilities

- Use one shared `UserDirectory`, `FleetManager`, `RideService`, `DispatchService`, `PricingService`, `PaymentService` and `SimulationEngine`, wired by `AppContext`.
- Dispatch must reserve with `(driverId, rideId, minute)` and roll back using the same ride ID if Booking assignment fails.
- SimulationEngine owns event scheduling, driver location updates at events, driver release, queue retry and payment orchestration.
- Booking owns ride status transitions and timestamps; Dispatch owns matching and the FIFO waiting queue; Finance owns fare/payment records and driver earnings credit.
- Register a driver through FleetManager, then call `simulation.setDriverOnline(driverId, true)`. After a manual relocation, call `simulation.refreshDispatch()`.
