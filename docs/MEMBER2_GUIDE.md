# Member 2 Guide: Ride Bookings and Console (`rideflow.booking`, `rideflow.app`)

Member 2 owns the ride booking lifecycle, request validation, application wiring, and the interactive command-line interface.

## File Overview

### `src/rideflow/booking`

| File | Responsibility |
| --- | --- |
| `RideStatus.java` | Declares all seven booking statuses (`REQUESTED`, `QUEUED`, `ASSIGNED`, `EN_ROUTE`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`) and implements `isActive()`. |
| `RideRequest.java` | Immutable request model storing passenger, pickup, destination, party size, and vehicle category. Enforces party size bounds (`1–6`), XL requirement for `5–6` passengers, and computes `getTripDistanceKm()`. |
| `Ride.java` | Ride entity enforcing valid state transitions and monotonic simulated timestamps (`requestedAt`, `assignedAt`, `pickupAt`, `completedAt`, `cancelledAt`, defaulting to `-1` when unset). |
| `RideService.java` | Central `LinkedHashMap` ride store with sequential IDs (`R001`, `R002`, ...), registered-passenger checks, single-active-ride conflict enforcement, and unmodifiable `listRides()` snapshots. |
| `BookingModule.java` | Standalone verification suite (`main`) covering lifecycle transitions, timestamps, capacity validation, active-ride conflicts, and cancellation boundaries. |

### `src/rideflow/app`

| File | Responsibility |
| --- | --- |
| `AppContext.java` | Composition root creating one shared instance of every Member 1–4 service (`UserDirectory`, `FleetManager`, `SimulationClock`, `JourneySimulator`, `RideService`, `PricingService`, `PaymentService`, `DispatchService`, `SimulationEngine`, `AnalyticsService`) plus `withDemoData()`. |
| `ConsoleMenu.java` | Crash-safe CLI menu routing bookings, cancellations, clock advancement, driver availability, strategy switching, and analytics through `SimulationEngine` and shared services. |
| `Main.java` | Program entry point launching `ConsoleMenu` with `AppContext.withDemoData()`. |

## Lifecycle & Validation Rules Enforced by Member 2

1. **Party Size & Category**: Requests must have `1–6` passengers. Groups of `5` or `6` are rejected unless `VehicleCategory.XL` is selected.
2. **One Active Ride per Passenger**: `RideService.requestRide` rejects a new request if that passenger already has a ride where `status.isActive()` is `true`.
3. **Allowed State Flow**:
   - `REQUESTED -> QUEUED -> ASSIGNED -> EN_ROUTE -> IN_PROGRESS -> COMPLETED`
   - `REQUESTED -> ASSIGNED -> EN_ROUTE -> IN_PROGRESS -> COMPLETED`
   - Cancellation is allowed only before pickup (`REQUESTED`, `QUEUED`, `ASSIGNED`, `EN_ROUTE`) and rejected once `IN_PROGRESS`, `COMPLETED`, or `CANCELLED`.
4. **Monotonic Timestamps**: All transition methods reject negative or backwards event minutes, ensuring `AnalyticsService` computes accurate wait (`pickupAt - requestedAt`) and journey (`completedAt - pickupAt`) metrics.
5. **Single Responsibility Boundary**: `RideService` updates booking state only; driver release, waiting-queue retries, and payment settlement are triggered exclusively by `SimulationEngine`.

## Running the Demo & Verification

- **Interactive CLI**: Run `src/rideflow/app/Main.java`. Demo accounts `P001`–`P003` and online drivers `D001`–`D004` (`ECONOMY`, `PREMIUM`, `XL`) are preloaded automatically.
  1. Press `9` to inspect initial fleet status and analytics.
  2. Press `1` to book a ride for `P001` (e.g., `(0,0)` to `(3,4)`, 2 passengers, `ECONOMY`).
  3. Press `5` to advance simulated minutes and watch status progress through `EN_ROUTE` -> `IN_PROGRESS` -> `COMPLETED` with automatic payment settlement.
  4. Press `9` again to view updated revenue, driver earnings, and wait/journey averages.
- **Booking Unit Verification**: Run `src/rideflow/booking/BookingModule.java` to execute all automated Member 2 assertions.
