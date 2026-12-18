package com.quackers29.businesscraft.debug.production;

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
    enum Network { NONE, LOCAL, HUB, DIRECT }

    private static final long HEADWAY_MS = 120_000;
    private static final double SPEED = 6.0;
    private record Trip(long due, int from, int to, double distance) {}

    private final Network network;
    private final boolean clustered;
    private final PriorityQueue<Trip> trips = new PriorityQueue<>(Comparator.comparingLong(Trip::due)
            .thenComparingInt(Trip::from).thenComparingInt(Trip::to));
    private final VisitorProcessingHelper visitors = new VisitorProcessingHelper();
    private final List<List<Integer>> routes = new ArrayList<>();
    private long nextDeparture = HEADWAY_MS;
    private long departed;
    private long arrived;
    private long credited;
    private double distance;

    SimTransit(Network network, boolean clustered) {
        this.network = network;
        this.clustered = clustered;
    }

    Network network() {
        return network;
    }

    boolean clustered() {
        return clustered;
    }

    private void connect(List<Town> towns) {
        int maxX = towns.stream().mapToInt(t -> t.getPosition().getX()).max().orElseThrow();
        for (int from = 0; from < towns.size(); from++) {
            List<Integer> stops = new ArrayList<>();
            boolean left = towns.get(from).getPosition().getX() <= maxX / 2;
            for (int to = 0; to < towns.size(); to++) {
                if (from != to && switch (network) {
                    case NONE -> false;
                    case LOCAL -> left == (towns.get(to).getPosition().getX() <= maxX / 2);
                    case HUB -> from == 0 || to == 0;
                    case DIRECT -> true;
                }) {
                    stops.add(to);
                }
            }
            routes.add(stops);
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
            visitors.flushVisitBuffer(buffer, destination, null, destination.getPosition());
            long delta = destination.getResourceCount("money") - before;
            ProductionEvents.touristArrival(destination, origin, trip.distance, delta);
            credited += delta;
            distance += trip.distance;
            arrived++;
        }
        if (now < nextDeparture) {
            return;
        }
        long slot = nextDeparture / HEADWAY_MS - 1;
        nextDeparture += HEADWAY_MS;
        for (int i = 0; i < towns.size(); i++) {
            Town origin = towns.get(i);
            var stops = routes.get(i);
            if (stops.isEmpty() || origin.getPendingTouristSpawns() <= 0 || !origin.canAddMoreTourists()) {
                continue;
            }
            int to = stops.get((int) ((slot + i) % stops.size()));
            var start = origin.getPosition();
            var end = towns.get(to).getPosition();
            double length = start.distManhattan(end);
            long travel = (long) Math.ceil(length * 1000 / SPEED);
            long dwell = VisitorProcessingHelper.ARRIVAL_DWELL_TICKS * 50L;
            origin.addPendingTouristSpawns(-1);
            origin.addTourist();
            trips.add(new Trip(now + travel + dwell, i, to,
                    VisitorProcessingHelper.clampTraveledDistance(length, Math.sqrt(start.distSqr(end)))));
            departed++;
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
