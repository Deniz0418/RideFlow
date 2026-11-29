# Member 4 — Pricing, Payments, Transactions and Analytics

**Status: implemented and verified.** `java rideflow.finance.FinanceModule` runs 64
self-checks covering every rule below; all pass. The full application is still not
runnable because Member 2's booking/console classes are stubs (see
"Integration" at the end).

Nothing outside `src/rideflow/finance` was modified. The package compiles on its
own against the current `model`, `fleet` and `booking` classes.

## Files

| File | What it does | Why it exists |
|---|---|---|
| `PricingStrategy.java` | Interface: `quote(distanceKm, category, eligibleCount)` plus a default `quote(RideRequest, eligibleCount)`. | Strategy pattern from the UML; swaps the fare rule without touching Dispatch. |
| `StandardPricing.java` | Base fare + distance × category rate; holds the rate table. | The "normal" fare quoted for every ride. |
| `SurgePricing.java` | Wraps another strategy and multiplies its fare by a documented scarcity multiplier. | Demand-based pricing (proposal section 3.5). |
| `PricingService.java` | Owns one strategy, exposes `quote(...)`, swaps strategies, rounds to cents. | Single quotation entry point for Dispatch and the console. |
| `PaymentMethod.java` | Interface: `charge(amount): PaymentResult` + `label()`. | Polymorphism across cash/card/wallet. |
| `PaymentResult.java` | Record `(success, message)` with `ok()` / `failed()` factories. | Truthful outcome of one attempt. |
| `CashPayment.java` | Always succeeds once an amount is valid. | Simulated cash. |
| `CardPayment.java` | 16-digit Luhn-validated card with a credit limit; declines above the remaining limit. | Simulated credit card, including failure. |
| `WalletPayment.java` | Prepaid wallet balance; declines when funds are short; `topUp()` for recovery. | Simulated digital wallet, including failure. |
| `Transaction.java` | Immutable record of one attempt: ride, driver, amount, method, kind, success, minute, platform fee, driver earnings. | Payment history and audit trail. |
| `PaymentService.java` | Charges completed rides, deduplicates by ride ID, records transactions, splits revenue/earnings, handles cancellation fees. | The financial ledger; the only place money moves. |
| `AnalyticsService.java` | Builds the operational report and the dispatch-strategy comparison. | Proposal section 3.7 and scenario 5. |
| `FinanceModule.java` | Factories for wiring + the runnable self-test. | One shared pricing policy, ledger and analytics service. |
| `PaymentChecks.java` | Package-private amount validation. | Keeps the three payment methods consistent. |

## Pricing rules

```
standard fare = base fare + trip distance (km) x category rate
final fare    = standard fare x demand multiplier        (surge strategy only)
```

| Category | Capacity | Rate per km |
|---|---|---|
| Economy | 4 | 0.90 |
| Premium | 4 | 1.40 |
| XL | 6 | 1.70 |

Base fare 2.50, so a zero-distance trip still costs 2.50. Every quote is rounded
half-up to cents by `PricingService.roundCurrency`, which keeps repeated
arithmetic free of floating point drift.

Surge multiplier by the number of drivers Dispatch could offer:

| Eligible drivers | Multiplier | Meaning |
|---|---|---|
| unknown (`UNKNOWN_ELIGIBLE = -1`) | 1.00 | no dispatch signal, standard fare |
| 0 | 2.50 | nobody available |
| 1 | 1.60 | one driver |
| 2 | 1.25 | light competition |
| 3–4 | 1.10 | nearly balanced |
| 5 or more | 1.00 | plenty of drivers |

The ceiling is configurable (`SurgePricing(base, maxMultiplier)`). A confirmed
fare never changes: Dispatch quotes once and stores the value on the ride.

## Payment rules

- **Cash** always succeeds; a non-positive or non-finite amount is an
  `IllegalArgumentException` (caller error, not a failed transaction).
- **Card** validates 16 digits with the Luhn checksum (`4242424242424242` is the
  demo number), then declines a charge above the remaining credit. Only
  `Visa **** 4242` is ever shown.
- **Wallet** holds a balance, declines when the balance is short and supports
  `topUp(...)` so the demo can fail once and then succeed.
- A decline returns `PaymentResult.failed(...)`: the attempt is recorded with
  **zero** revenue and **zero** earnings.
- Successful fare split: 20 % platform commission (`getPlatformRevenue()`), 80 %
  credited to the driver through `Driver.addEarnings(...)` exactly once
  (`getDriverEarningsTotal()`). The commission rate is a constructor argument.
- Cancellation fee: 25 % of the quoted fare, clamped to [1.00, 2.00]. It is
  charged only for a ride cancelled **after assignment and before pickup**; the
  whole fee is platform revenue because no trip was served.

## PaymentService guarantees

| Guarantee | How it is enforced |
|---|---|
| Only completed rides are charged | `processPayment` throws `IllegalStateException` unless `ride.getStatus() == COMPLETED`, and the ride must have a driver. |
| One outcome per ride | Results are keyed by ride ID. A repeat call returns the recorded outcome and charges nothing. |
| No double earnings | `Driver.addEarnings` is called only inside a recorded successful transaction. |
| Failures never inflate revenue | Failed transactions are stored with `platformFee == 0` and `driverEarnings == 0`; the record constructor rejects anything else. |
| Exceptions stay retryable | If `charge` throws, nothing is recorded and the exception propagates, so the engine keeps the ride in `pendingPayments`. |
| Deliberate retry | `retryPayment` / `retrySettlement` re-attempt a **failed** ride after a top-up; a successful ride is never charged again. |
| Cancellation billed once | Cancellation outcomes use a separate `cancel:<rideId>` key and are idempotent. |

`FinanceModule`'s self-test verifies every row above, including the "failed
record cannot claim revenue" invariant.

## Analytics

`AnalyticsService.summary(...)` renders:

- total, completed, cancelled, active and queued/unfulfilled rides
- average passenger waiting time (`pickupAt - requestedAt`, picked-up rides only)
- average journey duration (`completedAt - pickupAt`, completed rides only)
- quoted fares and assigned rides
- successful/failed payments, gross charges, platform revenue, driver pay and
  cancellation fees
- vehicle category usage and the distribution of driver assignments
- driver utilisation = `Driver.getBusyMinutes(now) / observation window`

`snapshot(...)` returns the same numbers as an immutable `Report` record, and
`AnalyticsService.compare(Map<String, Report>)` prints the side-by-side table used
for the nearest-vs-balanced comparison (proposal scenario 5). Reporting only
reads state owned by Members 1–3; it never changes a ride status or a driver's
availability.

## Integration contract

Signatures other members can rely on:

```java
// wiring (Member 2's AppContext)
PaymentService payments = FinanceModule.newPaymentService();          // one ledger
PricingService pricing  = FinanceModule.newSurgePricingService();     // or newPricingService()
PaymentMethod  method   = FinanceModule.newDemoWallet();              // default payment method
AnalyticsService analytics = FinanceModule.newAnalyticsService(rides, fleet, payments);

// Dispatch (Member 3), when a driver is chosen
double fare = pricing.quote(request, eligible.size());   // pass the eligible count so surge works
ride assign -> rides.assignDriver(rideId, driver, fare, minute);

// SimulationEngine (Member 1) after completion - already called
payments.processPayment(ride, method, clock.now());

// Console (Member 2)
payments.getTransactions();            // payment history table
payments.getPlatformRevenue();         // revenue line
analytics.summary(simulation.now());   // full operational report
analytics.compare(Map.of("Nearest", reportA, "Balanced", reportB));
```

Rules to respect:

1. Call `processPayment` **once per completed ride**; duplicates are safe but
   pointless. Payment runs after Booking marks completion and Fleet releases the
   driver, exactly as `SimulationEngine` already does.
2. Never change a fare after assignment — quote once, store it, charge it.
3. Surge needs the eligible-driver count. `quote(request)` deliberately means
   "no scarcity signal" and charges the standard fare.
4. Finance never changes ride status or driver availability.
5. A failed payment is a completed attempt, not a retry request. Only a thrown
   exception should be retried by the engine.

## Running the checks

```bat
javac -encoding UTF-8 -d out ^
  src\rideflow\model\*.java src\rideflow\fleet\*.java ^
  src\rideflow\booking\*.java src\rideflow\finance\*.java
java -cp out rideflow.finance.FinanceModule
```

Last run: **64 checks, 0 failed** (standard fares, surge table, card/wallet
failures, duplicate charges, retry, cancellation fee, utilisation, report and
strategy comparison).

## Known integration issues in the current repository

These are outside Member 4's files but block the NetBeans build:

1. `dispatch/DispatchService.java` calls APIs that do not exist on the current
   skeletons: `fleet.reserveDriver(id)`, `fleet.releaseDriver(id)`,
   `ride.setStatus(...)`, `request.getRequestedMinute()`, `new RideService()`,
   `new FleetManager()`. Member 3 must align them with `FleetManager`
   (`reserveDriver(driverId, rideId, minute)`), `RideService` (constructed with
   `UserDirectory`) and Booking's `queueRide(...)` instead of `setStatus`.
2. `dispatch/DispatchService.java` still quotes with `pricing.quote(request)`;
   change it to `pricing.quote(request, eligible.size())` or surge pricing will
   never trigger in the integrated application.
3. `booking/*`, `app/*` remain Member 2 stubs, so `processPayment` cannot run
   end to end until `Ride` exposes `COMPLETED` rides with a driver and fare.

A temporary harness (`tmp/intg`, **not** committed) mimicked Member 2's contract
to prove the finance path end to end: four rides (card, wallet failure → top-up →
retry, cancellation fee, cash), ledger gross 36.40, platform 8.88, driver pay
27.52, and a report with real utilisation (D1 58.3 %, D2 35.4 %, D3 6.3 %).
