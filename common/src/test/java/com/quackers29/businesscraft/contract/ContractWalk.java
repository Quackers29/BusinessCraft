package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.data.ContractSavedData;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

import static com.quackers29.businesscraft.testutil.StatefulWalk.expect;

/** One live lot, two competing towns. Expected balances come from action history, never from the board. */
final class ContractWalk implements StatefulWalk.Machine {
    private static final String ITEM = "iron";
    private static final UUID SELLER = new UUID(0, 1), A = new UUID(0, 2), B = new UUID(0, 3);
    private static final UUID COURIER = new UUID(0, 4);
    private static final int FEE = 10; // both bidders are 100 blocks away, fixture fixes 10 blocks per emerald
    private static final int CAPITAL = 100_000;
    static final long NOW = 1_800_000_000_000L;

    private enum Phase { EMPTY, OPEN, SOLD, COURIER, MAIL, PAID, DONE }

    private final Map<UUID, Town> towns = new HashMap<>();
    private ContractBoard board = ContractBoard.headless(towns::get);
    private UUID id = new UUID(1, 0);
    private final Consumer<String> coverage;
    private final Map<UUID, Integer> holds = new HashMap<>();
    private final Map<UUID, Integer> offers = new HashMap<>();
    private final Map<UUID, Integer> purchases = new HashMap<>();
    private final Map<UUID, Integer> received = new HashMap<>();
    private final Map<UUID, Integer> rewards = new HashMap<>();
    private Phase phase = Phase.EMPTY;
    private UUID winner;
    private int quantity, delivered, price, postage, sales;

    ContractWalk(Consumer<String> coverage) {
        this.coverage = coverage;
        GlobalMarket.get().unload();
        addTown(SELLER, "Seller", 0).addResource(ITEM, CAPITAL);
        addTown(A, "A", 100).addResource(Currency.ledgerId(), CAPITAL);
        addTown(B, "B", -100).addResource(Currency.ledgerId(), CAPITAL);
    }

    private Town addTown(UUID key, String name, int x) {
        Town town = new Town(key, new BlockPos(x, 64, 0), name);
        town.getUpgrades().addFlatModifier("storage_cap_all", 1_000_000);
        towns.put(key, town);
        return town;
    }

    @Override
    public String choose(Random random) {
        if (random.nextInt(10) == 0) return "reload";
        if (random.nextInt(16) == 0) return "clear";
        if (random.nextInt(12) == 0) return random.nextBoolean() ? "drop:0" : "a:-1";
        return switch (phase) {
            case EMPTY -> "list:" + (2 + random.nextInt(30));
            case OPEN -> switch (random.nextInt(12)) {
                case 0, 1 -> "expire";
                case 2 -> "cancel";
                case 3 -> "withdrawA";
                case 4 -> "withdrawB";
                case 5 -> "b:200000";
                default -> random.nextBoolean() ? "a:" + (1 + 2 * random.nextInt(25))
                        : "b:" + (2 + 2 * random.nextInt(25));
            };
            case SOLD -> random.nextInt(3) == 0 ? "expire" : "assign";
            case COURIER -> switch (random.nextInt(5)) {
                case 0 -> "expire";
                case 1 -> "drop:99";
                default -> "drop:" + (1 + random.nextInt(quantity));
            };
            case MAIL, PAID, DONE -> switch (random.nextInt(4)) {
                case 0 -> "drop:1";
                case 1 -> "b:10";
                default -> phase == Phase.DONE ? "clear" : phase == Phase.PAID ? "tick" : "expire";
            };
        };
    }

    private SellContract lot() {
        return (SellContract) board.getContract(id);
    }

    private UUID leader() {
        if (holds.isEmpty()) return null;
        return holds.getOrDefault(A, 0) >= holds.getOrDefault(B, 0) ? A : B;
    }

    @Override
    public void apply(String action) {
        String[] parts = action.split(":", -1);
        String op = parts[0];
        boolean numeric = switch (op) {
            case "list", "a", "b", "drop" -> true;
            default -> false;
        };
        if (parts.length != (numeric ? 2 : 1)) throw new IllegalArgumentException(action);
        int value = numeric ? Integer.parseInt(parts[1]) : 0;
        Phase before = phase;
        switch (op) {
            case "list" -> {
                if (value < 1 || value > 1000) throw new IllegalArgumentException(action);
                if (phase != Phase.EMPTY) break;
                quantity = value;
                id = new UUID(1, id.getLeastSignificantBits() + 1);
                Town seller = towns.get(SELLER);
                seller.addResource(ITEM, -quantity);
                seller.addEscrowResource(ITEM, quantity);
                board.addContract(new SellContract(id, SELLER, seller.getName(), NOW, NOW + 60_000,
                        false, ITEM, quantity, 1));
                phase = Phase.OPEN;
            }
            case "a", "b" -> bid(op.equals("a") ? A : B, value);
            case "withdrawA", "withdrawB" -> {
                if (phase != Phase.OPEN) break;
                UUID bidder = op.equals("withdrawA") ? A : B;
                board.cancelContractsForTown(bidder);
                holds.remove(bidder);
                offers.remove(bidder);
                // Only a still-funded offer can take the lead after a withdrawal.
                if (holds.isEmpty()) offers.clear();
            }
            case "cancel" -> {
                if (phase != Phase.OPEN && phase != Phase.EMPTY) break;
                board.removeContract(id);
                resetLot();
            }
            case "expire", "tick" -> {
                if (op.equals("expire") && lot() != null) lot().expireNow();
                board.tick(null);
                if (phase == Phase.PAID) phase = Phase.DONE;
                else if (op.equals("expire")) expire();
            }
            case "assign" -> {
                if (phase != Phase.SOLD) break;
                // Stand in for the successful player interaction. No claim about reach or inventory here.
                lot().setCourierId(COURIER);
                lot().setCourierAcceptedTime(GameClock.millis());
                lot().extendExpiry(60_000);
                board.updateContract(lot());
                phase = Phase.COURIER;
            }
            case "drop" -> {
                boolean valid = phase == Phase.COURIER && value > 0;
                expect("delivery.accepted", valid, board.processCourierDelivery(id, value));
                if (valid) {
                    receive(Math.min(quantity - delivered, value));
                    if (delivered == quantity) {
                        purchases.merge(winner, FEE, Integer::sum);
                        rewards.merge(winner, FEE, Integer::sum);
                        phase = Phase.PAID;
                    }
                }
            }
            case "clear" -> {
                board.clearAndRefund();
                if (winner != null) receive(quantity - delivered);
                resetLot();
            }
            case "reload" -> {
                towns.replaceAll((key, town) -> TownCodec.read(TownCodec.write(town)));
                var saved = ContractSavedData.create();
                saved.getContracts().addAll(board.getContracts());
                var loaded = ContractSavedData.load(saved.save(new CompoundTag()));
                board = ContractBoard.headless(towns::get, loaded.getContracts());
            }
            default -> throw new IllegalArgumentException(action);
        }
        coverage.accept(before + "." + op + "." + phase);
    }

    private void bid(UUID bidder, int value) {
        board.addBid(id, bidder, value, null);
        if (phase != Phase.OPEN || value <= offers.getOrDefault(bidder, 0)
                || (long) value + FEE > CAPITAL - purchases.getOrDefault(bidder, 0)) return;
        UUID old = leader();
        offers.put(bidder, value);
        holds.put(bidder, value);
        if (old != null && !old.equals(leader())) holds.remove(old);
    }

    private void expire() {
        switch (phase) {
            case OPEN -> {
                winner = leader();
                if (winner == null) {
                    resetLot();
                    return;
                }
                price = holds.get(winner);
                sales += price;
                purchases.merge(winner, price, Integer::sum);
                holds.clear();
                phase = Phase.SOLD;
            }
            case COURIER, SOLD -> phase = Phase.MAIL;
            case MAIL -> {
                receive(quantity - delivered);
                purchases.merge(winner, FEE, Integer::sum);
                postage += FEE;
                phase = Phase.DONE;
            }
            default -> { }
        }
    }

    private void receive(int amount) {
        received.merge(winner, amount, Integer::sum);
        delivered += amount;
    }

    private void resetLot() {
        phase = Phase.EMPTY;
        holds.clear();
        offers.clear();
        quantity = delivered = price = 0;
        winner = null;
    }

    @Override
    public void check() {
        SellContract lot = lot();
        expect("board.size", phase == Phase.EMPTY ? 0 : 1, board.getContracts().size());
        expect("board.present", phase != Phase.EMPTY, lot != null);
        long goods = 0, money = postage;
        for (var entry : towns.entrySet()) {
            UUID key = entry.getKey();
            Town town = entry.getValue();
            long stock = town.getResourceCount(ITEM);
            long reserved = town.getEscrowResourceCount(ITEM);
            long incoming = board.getInTransitResourceCount(key, ITEM);
            long cash = town.getResourceCount(Currency.ledgerId());
            long escrow = town.getEscrowResourceCount(Currency.ledgerId());
            long earned = town.getPaymentBoard().getRewardsBySource(RewardSource.COURIER_DELIVERY).stream()
                    .flatMap(r -> r.getRewards().stream()).filter(Currency::is).mapToLong(s -> s.getCount()).sum();
            goods += stock + reserved + incoming;
            money += cash + escrow + earned;
            boolean seller = key.equals(SELLER);
            String name = town.getName();
            long held = holds.containsKey(key) ? holds.get(key) + FEE : key.equals(winner) && delivered < quantity ? FEE : 0;
            expect(name + ".escrow", held, escrow);
            expect(name + ".money", seller ? (long) sales : CAPITAL - purchases.getOrDefault(key, 0) - held, cash);
            expect(name + ".reserved", seller && phase == Phase.OPEN ? (long) quantity : 0L, reserved);
            expect(name + ".incoming", key.equals(winner) ? (long) quantity - delivered : 0L, incoming);
            expect(name + ".reward", (long) rewards.getOrDefault(key, 0), earned);
            if (!seller) expect(name + ".stock", (long) received.getOrDefault(key, 0), stock);
            expect(name + ".nonnegative", true, Math.min(Math.min(stock, cash), Math.min(escrow, reserved)) >= 0);
        }
        expect("goods.total", (long) CAPITAL, goods);
        expect("money.total", 2L * CAPITAL, money);
        if (lot == null) return;
        expect("lot.quantity", (long) quantity, lot.getQuantity());
        expect("lot.item", ITEM, lot.getResourceId());
        expect("lot.seller", SELLER, lot.getIssuerTownId());
        expect("lot.winner", winner, lot.getWinningTownId());
        expect("lot.price", (float) price, lot.getAcceptedBid());
        expect("lot.completed", phase == Phase.PAID || phase == Phase.DONE, lot.isCompleted());
        expect("lot.delivered", phase == Phase.DONE, lot.isDelivered());
        expect("lot.fee", winner != null && delivered < quantity ? FEE : 0, lot.getEscrowedCourierCost());
        expect("lot.held", holds.keySet(), lot.getBidEscrows().keySet());
        if (phase == Phase.COURIER || phase == Phase.PAID) {
            expect("lot.courier", COURIER, lot.getCourierId());
            expect("lot.progress", (long) delivered, lot.getDeliveredAmount());
        }
        if (phase == Phase.MAIL) expect("lot.mail", true, lot.isSnailMail());
        holds.forEach((key, bid) -> expect("lot.security", new SellContract.BidEscrow(bid, FEE), lot.getBidEscrow(key)));
        if (phase == Phase.OPEN) {
            expect("open.fundedLeader", leader(), lot.getHighestBidder());
        }
    }
}
