# RideFlow integration contracts

**Current state:** The source tree contains implemented code for all four members. This document records the interfaces and runtime rules used by the integrated application; it is not a declaration-only skeleton.

## Package ownership

| Package | Owner | Responsibility |
|---|---|---|
| `rideflow.model` | Member 1 | Users, drivers, vehicles, locations and enums |
| `rideflow.fleet` | Member 1 | Shared user directory and driver fleet |
| `rideflow.simulation` | Member 1 | Simulated clock, travel-duration calculations and event coordination |
| `rideflow.booking` | Member 2 | Ride requests, validation, ride records and lifecycle |
| `rideflow.app` | Member 2 | Application wiring and console interface |
| `rideflow.dispatch` | Member 3 | Driver matching, dispatch strategies and waiting queue |
| `rideflow.finance` | Member 4 | Pricing, payments, transactions and analytics |

## Shared object and service rules

- Use the same registered `Passenger`, `Driver`, `Ride`, and service instances across modules. Do not create duplicate driver or ride state inside Dispatch or Simulation.
- `AppContext` is the composition root. It creates one `UserDirectory`, `FleetManager`, `RideService`, `DispatchService`, `PricingService`, `PaymentService`, `SimulationClock`, `JourneySimulator`, `SimulationEngine`, and `AnalyticsService` and wires them together.
- Drivers start `OFFLINE`. They must be brought online through `SimulationEngine.setDriverOnline(...)` before they can be dispatched.
- Fleet reservations are keyed by both driver ID and ride ID. A stale release must never free a driver who has since been assigned to another ride.
- The application runs on one simulation thread. No background threads, real GPS, sleeps, or real bank integrations are required.

## Member 1: model, fleet and simulation

```java
// FleetManager(UserDirectory users)
void registerDriver(Driver driver)
Driver getDriver(String driverId)
List<Driver> listDrivers()
List<Driver> getEligibleDrivers(RideRequest request)
List<Driver> getEligibleDrivers(int partySize, VehicleCategory category)
boolean reserveDriver(String driverId, String rideId, int minute)
boolean releaseDriver(String driverId, String rideId, int minute)
boolean completeAssignment(String driverId, String rideId, int minute)
void setDriverOnline(String driverId, boolean online, int minute)
void relocateDriver(String driverId, Location location)
void moveDriver(String driverId, String rideId, Location eventLocation)

// JourneySimulator
int travelMinutes(Location from, Location to)

// SimulationEngine
Ride submitRide(Passenger passenger, Location pickup, Location destination,
                int partySize, VehicleCategory category)
Ride submitRide(Passenger passenger, Location pickup, Location destination,
                int partySize, VehicleCategory category, PaymentMethod method)
Ride cancelRide(String rideId)
void advanceMinutes(int minutes)
void setDriverOnline(String driverId, boolean online)
void refreshDispatch()
void retryPendingPayments()
int now()
String timeLabel()
Map<String, String> getPaymentErrors()
```

`reserveDriver` returns false when the driver is not available. `releaseDriver` and `completeAssignment` return false if the ride ID does not own the reservation. `completeAssignment` increments completed workload; ordinary release does not. `moveDriver` is used only at a pickup or journey-completion event.

## Member 2: booking and application

```java
// RideRequest
Passenger getPassenger()
Location getPickup()
Location getDestination()
int getPartySize()
VehicleCategory getCategory()
double getTripDistanceKm()

// Ride
String getId()
RideRequest getRequest()
RideStatus getStatus()
Driver getDriver()
double getQuotedFare()
int getRequestedAt()
int getAssignedAt()
int getPickupAt()
int getCompletedAt()
int getCancelledAt()

// RideService
Ride requestRide(Passenger passenger, Location pickup, Location destination,
                 int partySize, VehicleCategory category, int minute)
Ride getRide(String rideId)
List<Ride> listRides()
void queueRide(String rideId, int minute)
void assignDriver(String rideId, Driver driver, double fare, int minute)
void markEnRoute(String rideId, int minute)
void startRide(String rideId, int minute)
void completeRide(String rideId, int minute)
void cancelRide(String rideId, int minute)
```

Booking owns passenger validation, ride creation, active-ride conflict checks and legal status transitions. It records `requestedAt`, `assignedAt`, `pickupAt`, `completedAt`, and `cancelledAt` in elapsed simulation minutes, using `-1` when an event has not occurred. Booking does not release drivers, retry dispatch, or process payments; SimulationEngine coordinates those side effects exactly once.

The console should route ride submission, cancellation, driver online/offline changes and time advancement through SimulationEngine. Register passengers through UserDirectory and drivers through FleetManager. After a manual driver relocation, call `simulation.refreshDispatch()`.

## Member 3: dispatch

```java
void dispatchRide(String rideId, int minute)
void retryWaitingQueue(int minute)
void removeWaitingRide(String rideId)
List<String> getWaitingRideIds()
```

Dispatch obtains eligible drivers from FleetManager, selects one through `MatchingStrategy`, reserves it with `fleet.reserveDriver(driverId, rideId, minute)`, obtains the fare using `pricing.quote(request, eligibleDriverCount)`, and assigns it through `rides.assignDriver(...)`. If booking assignment fails after reservation, Dispatch releases the same reservation as rollback. If no driver can be reserved, Dispatch marks the ride `QUEUED` through RideService and adds it once to the FIFO waiting queue.

Queue retry checks each queued ride once per call. It removes cancelled/terminal entries and does not spin while waiting for future availability. The simulation engine handles `EN_ROUTE`, pickup and journey completion after Dispatch returns an `ASSIGNED` ride.

## Member 4: pricing, payments and analytics

```java
// PricingService
double quote(RideRequest request)
double quote(RideRequest request, int eligibleDriverCount)
void setStrategy(PricingStrategy strategy)

// PaymentService
PaymentResult processPayment(Ride ride, PaymentMethod method, int minute)
PaymentResult retryPayment(Ride ride, PaymentMethod method, int minute)
PaymentResult chargeCancellationFee(Ride ride, PaymentMethod method, int minute)
PaymentResult retryCancellationFee(Ride ride, PaymentMethod method, int minute)
List<Transaction> getTransactions()
Map<String, PaymentResult> getResults()
```

Pricing is called by Dispatch with the number of eligible drivers. PaymentService records every attempt and deduplicates successful charges. Only successful ride-fare payments credit driver earnings; cancellation fees are platform revenue and do not credit the driver.

A declined payment is a recorded failed attempt and remains pending in SimulationEngine for an explicit retry. A thrown payment exception is also retained. After a wallet top-up or recovery, the console's **Retry Pending Payments** action calls `simulation.retryPendingPayments()`. A retry may append another attempt after a failure, but a previously successful payment is never charged again.

## Event-based simulation behaviour

There is no continuous driver movement. JourneySimulator calculates travel durations only. After assignment, SimulationEngine schedules a pickup-arrival event. At that event the driver location changes directly to the pickup and the ride becomes `IN_PROGRESS`. The engine then schedules a completion event. At completion, the driver location changes directly to the destination, Booking marks the ride `COMPLETED`, Fleet releases the driver, and Finance attempts payment.

The driver's recorded location remains at its last event location between events. Cancelling before pickup leaves the driver at the last recorded location and releases the reservation. A cancellation after assignment but before pickup incurs the configured cancellation fee; the fee can be retried if payment initially fails.

Each leg is calculated independently using straight-line Euclidean distance and a default speed of 30 km/h. Travel minutes are rounded up to whole minutes; a zero-distance leg takes zero minutes. A zero-distance pickup or trip is processed immediately at the current simulation minute.

## Error and state rules

- Blank IDs, invalid values and unknown IDs are rejected with `IllegalArgumentException`.
- Forbidden lifecycle or driver-state changes are rejected with `IllegalStateException`.
- Null object references are rejected.
- Returned lists and maps are unmodifiable snapshots; their contained domain objects remain shared live instances.
- Cancellation validation occurs before queue or fleet mutation.
- Driver release happens before a newly available driver is offered to the waiting queue.
- Payment failure does not occupy a driver or prevent queued rides from being dispatched.
