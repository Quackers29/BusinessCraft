package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.TouristConfig;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

import static com.quackers29.businesscraft.testutil.StatefulWalk.expect;

/**
 * Tourists from two origins arriving at one town, from the visit buffer to the payment board and the
 * treasury. Expected money comes from whole-number arithmetic on the action history. The fare (payment
 * board) and the optional destination bonus (treasury) are separate ledgers.
 *
 * <p>An arrival starts where the mod has accepted a standing tourist: boarding, dwell time and the
 * entity itself need a live world.
 */
class TourismWalk implements StatefulWalk.Machine {
    static final int BLOCKS_PER_EMERALD = 100;
    static final int MIN_PAID_BLOCKS = 100;
    /** A quarter is exact in binary, so any difference in the treasury is a wrong credit and not drift. */
    static final int BONUS_PERCENT = 25;
    static final int TREASURY_CAP = 1_000_000;
    private static final long START = 1_800_000_000_000L;
    private static final int QUIET_MILLIS = 1000;

    private enum Origin {
        NEAR(new UUID(0, 1), 400), FAR(new UUID(0, 2), 1500);

        final UUID id;
        final BlockPos pos;
        /** Twice the straight line is the most a trip can be paid for. */
        final int paidLimit;

        Origin(UUID id, int blocks) {
            this.id = id;
            this.pos = new BlockPos(blocks, 64, 0);
            this.paidLimit = 2 * blocks;
        }
    }

    private static final class Batch {
        int tourists;
        int blocks;
    }

    private final Consumer<String> coverage;
    private Town town = new Town(new UUID(0, 9), new BlockPos(0, 64, 0), "Destination");
    private VisitBuffer buffer = new VisitBuffer();
    private VisitorProcessingHelper helper = new VisitorProcessingHelper();
    private long now = START;

    private final Map<Origin, Batch> waiting = new HashMap<>();
    private long sinceArrival;
    private long paidFares;
    private long paidBatches;
    private long paidTourists;
    private long bonusQuarters;
    private long claimedFares;
    private long claimedBatches;

    TourismWalk(Consumer<String> coverage) {
        this.coverage = coverage;
        town.getUpgrades().addFlatModifier("storage_cap_all", TREASURY_CAP);
        TouristConfig.get().arrivalReward = ArrivalRewardMode.TREASURY;
        GameClock.set(() -> now);
    }

    @Override
    public String choose(Random random) {
        return switch (random.nextInt(16)) {
            case 0, 1, 2 -> "near:" + 50 * (1 + random.nextInt(20));
            case 3, 4, 5, 6 -> "far:" + 50 * (1 + random.nextInt(70));
            case 7, 8 -> "poll";
            case 9, 10 -> "wait";
            case 11 -> "flush";
            case 12 -> "stop";
            case 13 -> "crash";
            case 14 -> "claim";
            default -> "bonus:" + ArrivalRewardMode.values()[random.nextInt(3)].name().toLowerCase(java.util.Locale.ROOT);
        };
    }

    @Override
    public void apply(String action) {
        String[] parts = action.split(":", -1);
        boolean valued = switch (parts[0]) {
            case "near", "far", "bonus" -> true;
            default -> false;
        };
        if (parts.length != (valued ? 2 : 1)) throw new IllegalArgumentException(action);
        String before = phase();
        switch (parts[0]) {
            case "near" -> arrive(Origin.NEAR, Integer.parseInt(parts[1]));
            case "far" -> arrive(Origin.FAR, Integer.parseInt(parts[1]));
            // The platform service looks every two seconds. "poll" lands inside the batch window.
            case "poll" -> {
                now += 400;
                look();
            }
            case "wait" -> {
                now += QUIET_MILLIS + 1;
                look();
            }
            case "flush" -> flush();
            // A normal stop pays what is waiting, then saves. A crash keeps the last save and nothing else.
            case "stop" -> {
                flush();
                reload();
            }
            case "crash" -> {
                waiting.clear();
                reload();
            }
            case "bonus" -> TouristConfig.get().arrivalReward =
                    ArrivalRewardMode.valueOf(parts[1].toUpperCase(java.util.Locale.ROOT));
            case "claim" -> claim();
            default -> throw new IllegalArgumentException(action);
        }
        coverage.accept(before + "." + parts[0] + "." + phase());
    }

    private String phase() {
        return (waiting.isEmpty() ? "IDLE" : "WAITING")
                + (TouristConfig.get().arrivalReward == ArrivalRewardMode.TREASURY ? "" : "_NOBONUS");
    }

    private void arrive(Origin origin, int blocks) {
        if (blocks < 1 || blocks > 10_000) throw new IllegalArgumentException("blocks " + blocks);
        double straight = Math.sqrt(origin.pos.distSqr(town.getPosition()));
        buffer.addVisitor(origin.id, origin.pos);
        buffer.updateVisitorDistance(origin.id, VisitorProcessingHelper.clampTraveledDistance(blocks, straight));
        Batch batch = waiting.computeIfAbsent(origin, key -> new Batch());
        batch.tourists++;
        batch.blocks += Math.min(blocks, origin.paidLimit);
        sinceArrival = now;
    }

    /** No platforms, so this only pays a batch that is due. */
    private void look() {
        helper.processVisitors(null, town, List.of(), buffer, null);
        if (now - sinceArrival > QUIET_MILLIS) settle();
    }

    private void flush() {
        pay(buffer, town);
        settle();
    }

    /** Replaced by the disposable fault in {@link TourismWalkTest}. */
    void pay(VisitBuffer visits, Town destination) {
        helper.flushVisitBuffer(visits, destination, null, destination.getPosition());
    }

    private void settle() {
        waiting.forEach((origin, batch) -> {
            paidTourists += batch.tourists;
            if (batch.blocks < MIN_PAID_BLOCKS * batch.tourists) return;
            int fare = batch.blocks / BLOCKS_PER_EMERALD;
            paidFares += fare;
            paidBatches++;
            if (TouristConfig.get().arrivalReward == ArrivalRewardMode.TREASURY) bonusQuarters += fare;
        });
        waiting.clear();
    }

    /** The buffer and the dwell tracker belong to the running server. Only the town is saved. */
    private void reload() {
        town = TownCodec.read(TownCodec.write(town));
        buffer = new VisitBuffer();
        helper = new VisitorProcessingHelper();
    }

    private void claim() {
        for (RewardEntry reward : town.getPaymentBoard().getUnclaimedRewards()) {
            expect("claim.accepted", true,
                    town.getPaymentBoard().claimReward(reward.getId(), "player", false).isSuccess());
            expect("claim.repeated", false,
                    town.getPaymentBoard().claimReward(reward.getId(), "player", false).isSuccess());
            claimedFares += fare(reward);
            claimedBatches++;
        }
    }

    private static long fare(RewardEntry reward) {
        return reward.getRewards().stream().filter(Currency::is).mapToLong(ItemStack::getCount).sum();
    }

    @Override
    public void check() {
        List<RewardEntry> open = town.getPaymentBoard().getUnclaimedRewards();
        expect("fare.total", paidFares, claimedFares + open.stream().mapToLong(TourismWalk::fare).sum());
        expect("fare.batches", paidBatches, claimedBatches + open.size());
        expect("fare.source", true, open.stream().allMatch(r -> r.getSource() == RewardSource.TOURIST_ARRIVAL));
        expect("bonus.treasury", bonusQuarters * BONUS_PERCENT / 100, town.getResourceCount("money"));
        expect("arrivals.total", paidTourists, town.getTotalTouristsArrived());
        expect("buffer.origins", waiting.size(), buffer.getVisitorCount());
    }
}
