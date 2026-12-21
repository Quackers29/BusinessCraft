package com.quackers29.businesscraft.debug.production;

import com.quackers29.businesscraft.client.showcase.ProductionRailPlan;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.data.VisitBuffer;
import com.quackers29.businesscraft.town.data.VisitorProcessingHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Scheduled one-seat departures, with the same service budget per origin across networks.
 * Only the train is simulated. The towns produce every passenger and process every visit.
 * Integer indices survive the mid-run replacement of all Town objects by the save codec.
 */
final class SimTransit {
    private static final long DEFAULT_HEADWAY_MS = 120_000;
    private static final double DEFAULT_SPEED = 6.0;
    private record Trip(String riderId, long due, int from, int to, double distance, double straightLine,
            long boardedAt) {}

    /** Optional observer for calibration runs; {@code null} leaves existing lab runs unchanged. */
    interface Observer {
        default boolean includeLink(int from, int to) {
            return true;
        }

        default boolean canDepart(int from, int to, long nowMs) {
            return true;
        }

        default void onSlot(int from, int to, String outcome, long nowMs) {
        }

        default void onBoard(String riderId, int from, int to, long nowMs, double trackLength,
                long travelMs, long dwellMs) {
        }

        default void onArrive(String riderId, int from, int to, long nowMs, double rawDistance,
                double straightLine, double creditedDistance, long elapsedMs,
                int fare, long treasuryBefore, long treasuryAfter,
                double treasuryExactBefore, double treasuryExactAfter) {
        }
    }

    final ProductionRailPlan plan;
    private final Observer observer;
    private final long headwayMs;
    private final double speed;
    private final PriorityQueue<Trip> trips = new PriorityQueue<>(Comparator.comparingLong(Trip::due)
            .thenComparingInt(Trip::from).thenComparingInt(Trip::to));
    private final VisitorProcessingHelper visitors = new VisitorProcessingHelper();
    private final List<List<Integer>> routes = new ArrayList<>();
    private long nextDeparture;
    private long riderSeq;
    private long departed;
    private long arrived;
    private long credited;
    private double distance;

    SimTransit(ProductionRailPlan plan) {
        this(plan, null, DEFAULT_HEADWAY_MS, DEFAULT_SPEED);
    }

    SimTransit(ProductionRailPlan plan, Observer observer) {
        this(plan, observer, DEFAULT_HEADWAY_MS, DEFAULT_SPEED);
    }

    SimTransit(ProductionRailPlan plan, Observer observer, long headwayMs, double speed) {
        this.plan = plan;
        this.observer = observer;
        this.headwayMs = headwayMs;
        this.speed = speed;
        this.nextDeparture = headwayMs;
    }

    private void connect(List<Town> towns) {
        for (int i = 0; i < towns.size(); i++) {
            routes.add(new ArrayList<>());
        }
        for (var link : plan.links()) {
            if (observer == null || observer.includeLink(link.from(), link.to())) {
                routes.get(link.from()).add(link.to());
            }
        }
    }

    void tick(long now, List<Town> towns) {
        if (routes.isEmpty()) {
            connect(towns);
        }
        while (!trips.isEmpty() && trips.peek().due <= now) {
            Trip trip = trips.remove();
            Town origin = towns.get(trip.from);
            Town destination = towns.get(trip.to);
            origin.removeTourist();
            VisitBuffer buffer = new VisitBuffer();
            buffer.addVisitor(origin.getId(), origin.getPosition());
            buffer.updateVisitorDistance(origin.getId(), trip.distance);
            long before = destination.getResourceCount("money");
            double exactBefore = before + destination.getEconomy().getResources().getFractions()
                    .getOrDefault("money", 0.0);
            int expectedFare = com.quackers29.businesscraft.economy.TouristPaymentCalculator.computeBatchPayment(
                    trip.distance, 1);
            if (trip.distance < com.quackers29.businesscraft.config.EconomyConfig.get().minPayoutDistance) {
                expectedFare = 0;
            }
            visitors.flushVisitBuffer(buffer, destination, null, destination.getPosition());
            long after = destination.getResourceCount("money");
            double exactAfter = after + destination.getEconomy().getResources().getFractions()
                    .getOrDefault("money", 0.0);
            long delta = after - before;
            credited += delta;
            distance += trip.distance;
            arrived++;
            if (observer != null) {
                observer.onArrive(trip.riderId, trip.from, trip.to, now, trip.distance, trip.straightLine,
                        trip.distance, now - trip.boardedAt, expectedFare, before, after, exactBefore, exactAfter);
            }
        }
        if (now < nextDeparture) {
            return;
        }
        long slot = nextDeparture / headwayMs - 1;
        nextDeparture += headwayMs;
        for (int i = 0; i < towns.size(); i++) {
            Town origin = towns.get(i);
            var stops = routes.get(i);
            if (stops.isEmpty()) {
                continue;
            }
            int to = stops.get((int) ((slot + i) % stops.size()));
            if (observer != null && !observer.canDepart(i, to, now)) {
                observer.onSlot(i, to, "blocked", now);
                continue;
            }
            if (origin.getPendingTouristSpawns() <= 0 || !origin.canAddMoreTourists()) {
                if (observer != null) {
                    observer.onSlot(i, to, "empty", now);
                }
                continue;
            }
            if (observer != null) {
                observer.onSlot(i, to, "occupied", now);
            }
            var start = origin.getPosition();
            var end = towns.get(to).getPosition();
            double straight = Math.sqrt(start.distSqr(end));
            double length = start.distManhattan(end);
            if (plan.network().physical()) {
                length -= 2 * ProductionRailPlan.STOP_OFFSET;
            }
            long travel = (long) Math.ceil(length * 1000 / speed);
            long dwell = VisitorProcessingHelper.ARRIVAL_DWELL_TICKS * 50L;
            String riderId = observer == null ? "" : ("sim-r-" + (++riderSeq));
            origin.addPendingTouristSpawns(-1);
            origin.addTourist();
            trips.add(new Trip(riderId, now + travel + dwell, i, to,
                    VisitorProcessingHelper.clampTraveledDistance(length, straight), straight, now));
            departed++;
            if (observer != null) {
                observer.onBoard(riderId, i, to, now, length, travel, dwell);
            }
        }
    }

    ProductionReport.Check check(List<Town> towns, Map<String, Double> metrics) {
        List<String> problems = new ArrayList<>();
        long recorded = 0;
        double recordedDistance = 0;
        for (int i = 0; i < towns.size(); i++) {
            int index = i;
            Town town = towns.get(i);
            long active = trips.stream().filter(trip -> trip.from == index).count();
            if (active != town.getTouristCount() || town.getPendingTouristSpawns() < 0) {
                problems.add(town.getName() + " active=" + town.getTouristCount() + " in transit=" + active);
            }
            recorded += town.getTotalTouristsArrived();
            recordedDistance += town.getTotalTouristDistance();
            metrics.put("town." + town.getName() + ".arrivals", (double) town.getTotalTouristsArrived());
        }
        if (departed != arrived + trips.size() || recorded != arrived || Math.abs(recordedDistance - distance) > 1e-5) {
            problems.add("departed=" + departed + " arrived=" + arrived + " recorded=" + recorded
                    + " travelling=" + trips.size() + " distance=" + distance + " recorded=" + recordedDistance);
        }
        metrics.put("transit.departures", (double) departed);
        metrics.put("transit.arrivals", (double) arrived);
        metrics.put("transit.in_flight", (double) trips.size());
        metrics.put("transit.treasury", (double) credited);
        metrics.put("transit.distance", distance);
        metrics.put("transit.links", routes.stream().mapToDouble(List::size).sum());
        return ProductionReport.Check.of("tourist_conservation", problems,
                "departures match arrived and travelling passengers, visit counts and credited distance");
    }
}
