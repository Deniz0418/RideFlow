package rideflow.finance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import rideflow.booking.Ride;
import rideflow.booking.RideStatus;
import rideflow.fleet.FleetManager;
import rideflow.booking.RideService;
import rideflow.model.Driver;

/**
 * MEMBER 4 - operational analytics and performance reports.
 *
 * <p>Produces the report set required by the proposal: ride volumes, cancelled
 * and unfulfilled requests, passenger waiting time, journey duration, driver
 * utilisation, vehicle usage, platform revenue, driver earnings and the
 * distribution of assignments used to compare dispatch strategies.</p>
 *
 * <p>The service only <em>reads</em> state owned by the other members:
 * rides from Member 2, drivers from Member 1 and transactions from
 * {@link PaymentService}. It never changes a ride status or a driver's
 * availability, which keeps reporting side-effect free and repeatable.</p>
 */
public final class AnalyticsService {

    private final RideService rides;
    private final FleetManager fleet;
    private final PaymentService payments;

    /** Full-service constructor used by the application context. */
    public AnalyticsService(RideService rides, FleetManager fleet, PaymentService payments) {
        this.rides = Objects.requireNonNull(rides, "Ride service");
        this.fleet = Objects.requireNonNull(fleet, "Fleet");
        this.payments = Objects.requireNonNull(payments, "Payment service");
    }

    /**
     * Reporting-only constructor for code that already holds the ride and driver
     * collections (for example a replay of two dispatch strategies). The
     * {@link #summary(int)} shortcut then refuses to run because no live services
     * are attached.
     */
    public AnalyticsService(PaymentService payments) {
        this.rides = null;
        this.fleet = null;
        this.payments = Objects.requireNonNull(payments, "Payment service");
    }

    /** Report against the services wired into this instance. */
    public String summary(int now) {
        if (rides == null || fleet == null)
            throw new IllegalStateException("This analytics service was built without live ride/fleet services; "
                    + "call summary(rides, drivers, transactions) instead");
        return render(snapshot(rides.listRides(), fleet.listDrivers(), payments.getTransactions(), now));
    }

    /**
     * Report over explicit data, matching the UML signature
     * {@code summary(rides, drivers, transactions)}. The observation minute is
     * derived from the latest ride event or transaction, so the same inputs always
     * produce the same report.
     */
    public String summary(List<Ride> rides, List<Driver> drivers, List<Transaction> transactions) {
        Objects.requireNonNull(transactions, "Transactions");
        return render(snapshot(rides, drivers, transactions, observationMinute(rides, transactions)));
    }

    /**
     * Structured snapshot behind {@link #summary}. Kept public so the console and
     * the dispatch comparison can reuse the numbers without parsing text.
     */
    public Report snapshot(List<Ride> rides, List<Driver> drivers,
            List<Transaction> transactions, int now) {
        Objects.requireNonNull(rides, "Rides");
        Objects.requireNonNull(drivers, "Drivers");
        Objects.requireNonNull(transactions, "Transactions");
        if (now < 0)
            throw new IllegalArgumentException("Observation minute must not be negative");

        int completed = 0, cancelled = 0, active = 0, queued = 0;
        int pickedUp = 0, journeySamples = 0, assignedRides = 0;
        long waitMinutes = 0, journeyMinutes = 0;
        double quotedFares = 0;
        Map<String, Integer> categoryUsage = new TreeMap<>();
        Map<String, Integer> assignmentCounts = new TreeMap<>();

        for (Ride ride : rides) {
            RideStatus status = ride.getStatus();
            switch (status) {
                case COMPLETED -> completed++;
                case CANCELLED -> cancelled++;
                case QUEUED -> queued++;
                default -> active++;
            }
            if (ride.getAssignedAt() >= 0) {
                assignedRides++;
                quotedFares += ride.getQuotedFare();
                Driver driver = ride.getDriver();
                if (driver != null)
                    assignmentCounts.merge(driver.getId(), 1, Integer::sum);
            }
            if (ride.getRequest().getCategory() != null) {
                categoryUsage.merge(ride.getRequest().getCategory().name(), 1, Integer::sum);
            }
            if (ride.getPickupAt() >= 0 && ride.getRequestedAt() >= 0) {
                waitMinutes += Math.max(0, ride.getPickupAt() - ride.getRequestedAt());
                pickedUp++;
            }
            if (ride.getCompletedAt() >= 0 && ride.getPickupAt() >= 0) {
                journeyMinutes += Math.max(0, ride.getCompletedAt() - ride.getPickupAt());
                journeySamples++;
            }
        }

        double gross = 0, platform = 0, driverPay = 0, cancelFees = 0;
        int successes = 0, failures = 0;
        for (Transaction transaction : transactions) {
            if (transaction.kind() == Transaction.Kind.CANCELLATION_FEE && transaction.success())
                cancelFees += transaction.amount();
            if (!transaction.success()) {
                failures++;
                continue;
            }
            successes++;
            gross += transaction.amount();
            platform += transaction.netPlatformRevenue();
            driverPay += transaction.netDriverEarnings();
        }

        Map<String, Double> utilisation = new LinkedHashMap<>();
        for (Driver driver : drivers) {
            int window = Math.max(now, 1);
            utilisation.put(driver.getId(),
                    100.0 * driver.getBusyMinutes(now) / window);
        }

        return new Report(now, rides.size(), completed, cancelled, active, queued,
                pickedUp, average(waitMinutes, pickedUp), journeySamples,
                average(journeyMinutes, journeySamples), assignedRides,
                PricingService.roundCurrency(quotedFares), successes, failures,
                PricingService.roundCurrency(gross), PricingService.roundCurrency(platform),
                PricingService.roundCurrency(driverPay), PricingService.roundCurrency(cancelFees),
                Map.copyOf(categoryUsage), Map.copyOf(assignmentCounts), Map.copyOf(utilisation));
    }

    /** Renders a snapshot as the human-readable report used by the console. */
    public static String render(Report report) {
        Objects.requireNonNull(report, "Report");
        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "RideFlow operational report - t = %d min%n", report.minute()));
        out.append(String.format(Locale.ROOT,
                "  Rides       : %d total | %d completed | %d cancelled | %d active | %d queued/unfulfilled%n",
                report.totalRides(), report.completed(), report.cancelled(), report.active(), report.queued()));
        out.append(String.format(Locale.ROOT,
                "  Waiting     : %.2f min average over %d picked-up rides%n",
                report.averageWaitMinutes(), report.pickedUpRides()));
        out.append(String.format(Locale.ROOT,
                "  Journeys    : %.2f min average over %d completed rides%n",
                report.averageJourneyMinutes(), report.journeySamples()));
        out.append(String.format(Locale.ROOT,
                "  Fares       : %.2f quoted over %d assigned rides%n",
                report.quotedFares(), report.assignedRides()));
        out.append(String.format(Locale.ROOT,
                "  Payments    : %d successful | %d failed | gross %.2f | platform %.2f | driver pay %.2f%n",
                report.successfulPayments(), report.failedPayments(), report.grossCharged(),
                report.platformRevenue(), report.driverEarnings()));
        out.append(String.format(Locale.ROOT,
                "  Cancellation fees: %.2f%n", report.cancellationFees()));
        out.append("  Vehicle usage: ").append(joinCounts(report.categoryUsage())).append(String.format("%n"));
        out.append("  Assignments  : ").append(joinCounts(report.assignmentCounts())).append(String.format("%n"));
        if (!report.utilisation().isEmpty()) {
            out.append("  Driver utilisation:").append(String.format("%n"));
            report.utilisation().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> out.append(String.format(Locale.ROOT,
                            "    %-6s busy %5.1f%% of the %d min window%n",
                            entry.getKey(), entry.getValue(), Math.max(report.minute(), 1))));
        }
        return out.toString();
    }

    /**
     * Side-by-side comparison of reports produced by two dispatch strategies on
     * the same scenario (proposal scenario 5). The map key is the strategy label.
     */
    public static String compare(Map<String, Report> reportsByStrategy) {
        Objects.requireNonNull(reportsByStrategy, "Reports");
        if (reportsByStrategy.isEmpty()) return "No reports to compare.";

        List<String> labels = new ArrayList<>(reportsByStrategy.keySet());
        labels.sort(Comparator.naturalOrder());

        StringBuilder out = new StringBuilder("Dispatch strategy comparison\n");
        out.append(String.format(Locale.ROOT, "%-26s", "Metric"));
        for (String label : labels) out.append(String.format(Locale.ROOT, "%-14s", label));
        out.append(String.format("%n"));

        Map<String, java.util.function.Function<Report, String>> metrics = new LinkedHashMap<>();
        metrics.put("Completed rides", r -> Integer.toString(r.completed()));
        metrics.put("Cancelled rides", r -> Integer.toString(r.cancelled()));
        metrics.put("Unfulfilled (queued)", r -> Integer.toString(r.queued()));
        metrics.put("Avg passenger wait", r -> String.format(Locale.ROOT, "%.2f min", r.averageWaitMinutes()));
        metrics.put("Avg journey", r -> String.format(Locale.ROOT, "%.2f min", r.averageJourneyMinutes()));
        metrics.put("Gross charged", r -> String.format(Locale.ROOT, "%.2f", r.grossCharged()));
        metrics.put("Platform revenue", r -> String.format(Locale.ROOT, "%.2f", r.platformRevenue()));
        metrics.put("Driver earnings", r -> String.format(Locale.ROOT, "%.2f", r.driverEarnings()));

        metrics.forEach((name, extractor) -> {
            out.append(String.format(Locale.ROOT, "%-26s", name));
            for (String label : labels) out.append(String.format(Locale.ROOT, "%-14s", extractor.apply(reportsByStrategy.get(label))));
            out.append(String.format("%n"));
        });
        return out.toString();
    }

    private static String joinCounts(Map<String, Integer> counts) {
        if (counts.isEmpty()) return "-";
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (out.length() > 0) out.append(" | ");
            out.append(entry.getKey()).append(' ').append(entry.getValue());
        }
        return out.toString();
    }

    private static double average(long total, int samples) {
        return samples == 0 ? 0.0 : PricingService.roundCurrency((double) total / samples);
    }

    private static int observationMinute(List<Ride> rides, List<Transaction> transactions) {
        int latest = 0;
        for (Ride ride : rides) {
            latest = Math.max(latest, ride.getRequestedAt());
            latest = Math.max(latest, ride.getAssignedAt());
            latest = Math.max(latest, ride.getPickupAt());
            latest = Math.max(latest, ride.getCompletedAt());
            latest = Math.max(latest, ride.getCancelledAt());
        }
        for (Transaction transaction : transactions) latest = Math.max(latest, transaction.minute());
        return latest;
    }

    /**
     * Immutable metric snapshot. Money fields are already rounded to cents and the
     * maps are unmodifiable.
     */
    public record Report(
            int minute,
            int totalRides,
            int completed,
            int cancelled,
            int active,
            int queued,
            int pickedUpRides,
            double averageWaitMinutes,
            int journeySamples,
            double averageJourneyMinutes,
            int assignedRides,
            double quotedFares,
            int successfulPayments,
            int failedPayments,
            double grossCharged,
            double platformRevenue,
            double driverEarnings,
            double cancellationFees,
            Map<String, Integer> categoryUsage,
            Map<String, Integer> assignmentCounts,
            Map<String, Double> utilisation) {
    }
}

