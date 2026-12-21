package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.data.ContractSavedData;
import com.quackers29.businesscraft.data.codec.TownCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.testutil.StatefulWalk;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.data.RewardEntry;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

import static com.quackers29.businesscraft.testutil.StatefulWalk.expect;

/**
 * Several iron lots on their way to one buyer at the same time. Expected balances come from the action
 * history, one ledger per lot. Odd lots come from a near seller and even lots from a far one, so a fee
 * or a reward booked on the wrong contract changes the sums.
 *
 * <p>A trace names lots by number. The number also fixes the lot's contract ID, price and courier, so
 * removing one lot from a trace leaves the others as they were.
 */
class SharedInventoryWalk implements StatefulWalk.Machine {
    private static final String ITEM = "iron";
    private static final UUID NEAR = new UUID(0, 1), FAR = new UUID(0, 2), BUYER = new UUID(0, 3);
    private static final int CAPITAL = 1_000_000;
    /** The board keeps 500 finished contracts. Stay below that so no lot is dropped from history. */
    private static final int LOTS = 400;
    private static final int LIVE = 4;

    private enum Phase { OPEN, SOLD, COURIER, MAIL, PAID, DONE, CANCELLED }

    private static final class Lot {
        final int number, quantity;
        final UUID id, seller, courier;
        final int price, fee;
        Phase phase = Phase.OPEN;
        int delivered;
        boolean rewarded, posted, onBoard = true;

        Lot(int number, int quantity) {
            this.number = number;
            this.quantity = quantity;
            id = new UUID(1, number);
            courier = new UUID(2, number);
            price = 100 + number;
            boolean near = number % 2 == 1;
            seller = near ? NEAR : FAR;
            fee = near ? 10 : 25; // 100 and 250 blocks away, fixture fixes 10 blocks per emerald
        }

        boolean bought() {
            return phase != Phase.OPEN && phase != Phase.CANCELLED;
        }

        int incoming() {
            return bought() ? quantity - delivered : 0;
        }

        boolean live() {
            return phase != Phase.DONE && phase != Phase.CANCELLED;
        }
    }

    private final Consumer<String> coverage;
    private final Map<UUID, Town> towns = new HashMap<>();
    private final Map<Integer, Lot> lots = new TreeMap<>();
    private ContractBoard board = ContractBoard.headless(towns::get);

    SharedInventoryWalk(Consumer<String> coverage) {
        this.coverage = coverage;
        GlobalMarket.get().unload();
        addTown(NEAR, "Near", 100).addResource(ITEM, CAPITAL);
        addTown(FAR, "Far", -250).addResource(ITEM, CAPITAL);
        addTown(BUYER, "Buyer", 0).addResource(Currency.ledgerId(), CAPITAL);
    }

    private Town addTown(UUID key, String name, int x) {
        Town town = new Town(key, new BlockPos(x, 64, 0), name);
        town.getUpgrades().addFlatModifier("storage_cap_all", 10_000_000);
        towns.put(key, town);
        return town;
    }

    @Override
    public String choose(Random random) {
        List<Lot> live = lots.values().stream().filter(Lot::live).toList();
        int next = lots.size() + 1;
        if (next <= LOTS && live.size() < LIVE && random.nextInt(live.size() + 1) == 0) {
            return "list:" + next + ":" + (1 + random.nextInt(40));
        }
        int other = random.nextInt(24);
        if (other < 2 || live.isEmpty()) return "reload";
        if (other == 2) return "tick";
        if (other == 3) return "clear";
        if (other < 6) return "drop:" + (1 + random.nextInt(lots.size())) + ":" + random.nextInt(3);
        Lot lot = live.get(random.nextInt(live.size()));
        return switch (lot.phase) {
            case OPEN -> (random.nextInt(5) == 0 ? "cancel:" : random.nextInt(8) == 0 ? "expire:" : "sell:") + lot.number;
            case SOLD -> (random.nextInt(4) == 0 ? "expire:" : "assign:") + lot.number;
            case COURIER -> random.nextInt(4) == 0 ? "expire:" + lot.number
                    : "drop:" + lot.number + ":" + (1 + random.nextInt(lot.quantity + 2));
            default -> "expire:" + lot.number;
        };
    }

    @Override
    public void apply(String action) {
        String[] parts = action.split(":", -1);
        int arguments = switch (parts[0]) {
            case "list", "drop" -> 2;
            case "sell", "cancel", "assign", "expire" -> 1;
            case "tick", "reload", "clear" -> 0;
            default -> throw new IllegalArgumentException(action);
        };
        if (parts.length != arguments + 1) throw new IllegalArgumentException(action);
        int number = arguments > 0 ? Integer.parseInt(parts[1]) : 0;
        Lot lot = lots.get(number);
        String before = phase(lot);
        switch (parts[0]) {
            case "list" -> {
                int quantity = Integer.parseInt(parts[2]);
                if (number < 1 || number > LOTS || quantity < 1 || quantity > 1000) throw new IllegalArgumentException(action);
                if (lot == null) lots.put(number, lot = list(number, quantity));
            }
            case "sell" -> {
                if (lot == null || lot.phase != Phase.OPEN) break;
                board.addBid(lot.id, BUYER, lot.price, null);
                expire(lot);
                lot.phase = Phase.SOLD;
            }
            case "cancel" -> {
                if (lot == null || lot.phase != Phase.OPEN) break;
                board.removeContract(lot.id);
                lot.phase = Phase.CANCELLED;
                lot.onBoard = false;
            }
            case "assign" -> {
                if (lot == null || lot.phase != Phase.SOLD) break;
                // Stand in for the successful player interaction. No claim about reach or inventory here.
                SellContract sale = sale(lot);
                sale.setCourierId(lot.courier);
                sale.setCourierAcceptedTime(GameClock.millis());
                sale.extendExpiry(60_000);
                board.updateContract(sale);
                lot.phase = Phase.COURIER;
            }
            case "drop" -> {
                if (lot == null) break;
                int amount = Integer.parseInt(parts[2]);
                boolean valid = lot.phase == Phase.COURIER && amount > 0;
                expect("delivery.accepted", valid, deliver(board, lot.id, amount));
                if (valid) {
                    lot.delivered += Math.min(amount, lot.quantity - lot.delivered);
                    if (lot.incoming() == 0) {
                        lot.phase = Phase.PAID;
                        lot.rewarded = true;
                    }
                }
            }
            case "expire" -> {
                if (lot == null || !lot.onBoard) break;
                expire(lot);
                switch (lot.phase) {
                    case OPEN -> { // nobody bid
                        lot.phase = Phase.CANCELLED;
                        lot.onBoard = false;
                    }
                    case SOLD, COURIER -> lot.phase = Phase.MAIL;
                    case MAIL -> {
                        lot.delivered = lot.quantity;
                        lot.posted = true;
                        lot.phase = Phase.DONE;
                    }
                    default -> { }
                }
            }
            case "tick" -> tick();
            case "clear" -> {
                board.clearAndRefund();
                for (Lot each : lots.values()) {
                    if (each.phase == Phase.OPEN) each.phase = Phase.CANCELLED;
                    else if (each.bought()) {
                        each.delivered = each.quantity;
                        each.phase = Phase.DONE;
                    }
                    each.onBoard = false;
                }
            }
            case "reload" -> {
                towns.replaceAll((key, town) -> TownCodec.read(TownCodec.write(town)));
                var saved = ContractSavedData.create();
                saved.getContracts().addAll(board.getContracts());
                board = ContractBoard.headless(towns::get,
                        ContractSavedData.load(saved.save(new CompoundTag())).getContracts());
            }
            default -> throw new IllegalArgumentException(action);
        }
        coverage.accept(before + "." + parts[0] + "." + phase(lot));
    }

    /** A transition names the phase of its own lot, or how many sold lots are on the way for the rest. */
    private String phase(Lot lot) {
        if (lot != null) return lot.phase.name();
        return "INCOMING_" + Math.min(2, lots.values().stream().filter(each -> each.incoming() > 0).count());
    }

    /** Replaced by the disposable fault in {@link SharedInventoryWalkTest}. */
    boolean deliver(ContractBoard board, UUID contract, int amount) {
        return board.processCourierDelivery(contract, amount);
    }

    private Lot list(int number, int quantity) {
        Lot lot = new Lot(number, quantity);
        Town seller = towns.get(lot.seller);
        seller.addResource(ITEM, -quantity);
        seller.addEscrowResource(ITEM, quantity);
        board.addContract(new SellContract(lot.id, lot.seller, seller.getName(), ContractWalk.NOW,
                ContractWalk.NOW + 60_000, false, ITEM, quantity, 1));
        return lot;
    }

    private SellContract sale(Lot lot) {
        return (SellContract) board.getContract(lot.id);
    }

    private void expire(Lot lot) {
        sale(lot).expireNow();
        tick();
    }

    /** Any look at the board files every sale that a courier has finished, whichever lot it was for. */
    private void tick() {
        board.tick(null);
        lots.values().stream().filter(lot -> lot.phase == Phase.PAID).forEach(lot -> lot.phase = Phase.DONE);
    }

    @Override
    public void check() {
        Town buyer = towns.get(BUYER);
        int incoming = 0, received = 0, spent = 0, held = 0;
        Map<UUID, Integer> earned = new HashMap<>(), listed = new HashMap<>(), sold = new HashMap<>();
        Map<String, List<String>> rewards = new HashMap<>();
        for (Lot lot : lots.values()) {
            String name = "lot" + lot.number;
            if (lot.phase == Phase.OPEN) listed.merge(lot.seller, lot.quantity, Integer::sum);
            if (lot.bought()) {
                incoming += lot.incoming();
                received += lot.delivered;
                spent += lot.price + (lot.rewarded || lot.posted ? lot.fee : 0);
                if (lot.incoming() > 0) held += lot.fee;
                earned.merge(lot.seller, lot.price, Integer::sum);
                sold.merge(lot.seller, lot.quantity, Integer::sum);
            }
            if (lot.rewarded) rewards.put(lot.id.toString(), List.of(lot.courier + " " + lot.fee));
            SellContract sale = sale(lot);
            expect(name + ".present", lot.onBoard, sale != null);
            if (sale == null) continue;
            expect(name + ".quantity", (long) lot.quantity, sale.getQuantity());
            expect(name + ".fee", lot.incoming() > 0 ? lot.fee : 0, sale.getEscrowedCourierCost());
            expect(name + ".completed", lot.phase == Phase.PAID || lot.phase == Phase.DONE, sale.isCompleted());
            expect(name + ".delivered", lot.phase == Phase.DONE, sale.isDelivered());
            if (lot.phase == Phase.COURIER || lot.phase == Phase.PAID) {
                expect(name + ".progress", (long) lot.delivered, sale.getDeliveredAmount());
                expect(name + ".courier", lot.courier, sale.getCourierId());
            }
            if (lot.phase == Phase.MAIL) expect(name + ".mail", true, sale.isSnailMail());
        }
        expect("buyer.incoming", (long) incoming, board.getInTransitResourceCount(BUYER, ITEM));
        expect("buyer.stock", (long) received, buyer.getResourceCount(ITEM));
        expect("buyer.escrow", (long) held, buyer.getEscrowResourceCount(Currency.ledgerId()));
        expect("buyer.money", (long) CAPITAL - spent - held, buyer.getResourceCount(Currency.ledgerId()));
        Map<String, List<String>> paid = new HashMap<>();
        for (RewardEntry reward : buyer.getPaymentBoard().getRewardsBySource(RewardSource.COURIER_DELIVERY)) {
            paid.computeIfAbsent(reward.getMetadata().get("contractId"), key -> new ArrayList<>())
                    .add(reward.getEligibility() + " "
                            + reward.getRewards().stream().filter(Currency::is).mapToInt(s -> s.getCount()).sum());
        }
        expect("buyer.rewards", rewards, paid);
        for (UUID key : List.of(NEAR, FAR)) {
            Town seller = towns.get(key);
            String name = seller.getName();
            int open = listed.getOrDefault(key, 0);
            expect(name + ".money", (long) earned.getOrDefault(key, 0), seller.getResourceCount(Currency.ledgerId()));
            expect(name + ".reserved", (long) open, seller.getEscrowResourceCount(ITEM));
            expect(name + ".stock", (long) CAPITAL - open - sold.getOrDefault(key, 0), seller.getResourceCount(ITEM));
            expect(name + ".incoming", 0L, board.getInTransitResourceCount(key, ITEM));
        }
    }

    long incoming() {
        return board.getInTransitResourceCount(BUYER, ITEM);
    }

    long stock() {
        return towns.get(BUYER).getResourceCount(ITEM);
    }
}
