package com.quackers29.businesscraft.client.showcase;

import com.quackers29.businesscraft.block.entity.TownInterfaceEntity;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.util.ContractItemHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Dev-only check that a sale survives its destination's chunk unloading halfway. Started by
 * {@code tools/verify-chunk-unload.sh} in a disposable world with no players.
 *
 * <p>Each case sells the same lot to two buyers at the same distance from the seller. The control's
 * chunk stays loaded, the other's is let go after the first items arrive. Both must end with the same
 * books. The script runs on its own thread and hops to the server thread, so chunks really get the
 * ticks they need to unload.
 *
 * <p>An unload only counts when the old block entity was removed and a different one came back.
 */
final class ChunkUnloadScenario {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/ChunkUnload");
    private static final String ITEM = "iron";
    private static final UUID COURIER = new UUID(42, 8);
    /** Far outside the area Minecraft keeps loaded around the world spawn. */
    private static final int DISTANCE = 2000;
    private static final int QUANTITY = 20, PRICE = 32, PARTIAL = 7, CASH = 1000;

    /** How the rest of the cargo reaches a destination that is not loaded. */
    private enum Case {
        /** The board is told directly. No player does this, it isolates the books from the block. */
        BOARD,
        /** The courier gives up and the mail arrives. */
        MAIL,
        /** The rest already lies in the Town Centre's input slot and waits there. */
        SLOT
    }

    /** The unload did not happen, so nothing was learned. Neither a pass nor a failure. */
    private static final class Inconclusive extends Exception {
        Inconclusive(String message) {
            super(message);
        }
    }

    private static final class Sale {
        private Case path;
        private boolean control;
        private Town buyer;
        private SellContract lot;
        private int fee;
        private TownInterfaceEntity centre;

        private String name() {
            return path + (control ? "/loaded" : "/unloaded");
        }
    }

    /** Everything the sale touched on the buyer's side. */
    private record Books(long stock, long cash, long escrow, long incoming, int fee, boolean completed,
            boolean delivered, boolean mail, List<String> rewards, int leftInSlot) {
    }

    private final ServerLevel level;
    /** Keep every chunk loaded on purpose, to show that this run then refuses to pass. */
    private final boolean hold;
    private final List<Sale> sales = new ArrayList<>();
    private Town seller;

    private ChunkUnloadScenario(ServerLevel level, boolean hold) {
        this.level = level;
        this.hold = hold;
    }

    static void start(ServerLevel level, String mode) {
        Thread thread = new Thread(() -> new ChunkUnloadScenario(level, "hold".equals(mode)).run(), "bc-chunk-unload");
        thread.setDaemon(true);
        thread.start();
    }

    private void run() {
        try {
            script();
            LOGGER.info("CHUNK_PASS cases={} quantity={}", Case.values().length, QUANTITY);
        } catch (Inconclusive unknown) {
            LOGGER.warn("CHUNK_INCONCLUSIVE {}", unknown.getMessage());
        } catch (Exception problem) {
            LOGGER.error("CHUNK_FAIL", problem);
        } finally {
            level.getServer().halt(false);
        }
    }

    private void script() throws Exception {
        onServer(this::build);
        for (Sale sale : sales) {
            onServer(() -> insert(sale, PARTIAL));
        }
        // Only a ticking Town Centre empties its slot, so this also shows that all of them are live.
        waitFor("the first items to be delivered", 30, () -> sales.stream().allMatch(sale ->
                sale.lot.getDeliveredAmount() == PARTIAL));

        List<Sale> far = sales.stream().filter(sale -> !sale.control).toList();
        List<Sale> all = List.copyOf(sales);
        onServer(() -> {
            all.stream().filter(sale -> sale.path == Case.SLOT).forEach(sale -> insert(sale, QUANTITY - PARTIAL));
            if (!hold) {
                far.forEach(sale -> force(sale, false));
            }
            return null;
        });
        if (!reached(hold ? 15 : 90, () -> far.stream().allMatch(sale -> !loaded(sale) && sale.centre.isRemoved()))) {
            throw new Inconclusive("the destination chunks never unloaded");
        }
        for (Sale sale : far) {
            onServer(() -> {
                LOGGER.info("CHUNK_UNLOADED case={} chunk={},{} tick={} delivered={}", sale.path, chunkX(sale), chunkZ(sale),
                        level.getGameTime(), sale.lot.getDeliveredAmount());
                return null;
            });
        }
        Sale waiting = far.get(Case.SLOT.ordinal());
        long before = onServer(() -> waiting.lot.getDeliveredAmount());
        if (before >= QUANTITY) {
            throw new Inconclusive("the slot was empty before the chunk unloaded");
        }

        for (Sale sale : sales) {
            finish(sale);
        }
        long tick = onServer(level::getGameTime);
        waitFor("two seconds of server ticks", 30, () -> level.getGameTime() >= tick + 40);
        check("nothing is delivered from an unloaded slot", before, onServer(() -> waiting.lot.getDeliveredAmount()));
        for (Sale sale : far) {
            check(sale.name() + " stayed unloaded while the sale finished", true,
                    onServer(() -> !loaded(sale) && sale.centre.isRemoved()));
            if (sale.path != Case.SLOT) {
                check(sale.name() + " settled while unloaded", expected(sale), onServer(() -> books(sale, false)));
            }
        }

        for (Sale sale : far) {
            onServer(() -> force(sale, true));
        }
        waitFor("the destination chunks to load again", 60, () -> far.stream().allMatch(this::loaded));
        for (Sale sale : far) {
            onServer(() -> reconnect(sale));
        }
        waitFor("the waiting cargo to be delivered", 30, () -> sales.stream().allMatch(sale -> sale.lot.isDelivered()));

        for (Sale sale : sales) {
            check(sale.name() + " refuses a late delivery", false, onServer(() ->
                    ContractBoard.get(level).processCourierDelivery(sale.lot.getId(), QUANTITY)));
        }
        long settled = onServer(level::getGameTime);
        waitFor("one more second of server ticks", 30, () -> level.getGameTime() >= settled + 20);
        for (Sale sale : sales) {
            Books books = onServer(() -> books(sale, true));
            check(sale.name() + " books", expected(sale), books);
            LOGGER.info("CHUNK_BOOKS case={} {}", sale.name(), books);
            if (sale.control) {
                check(sale.name() + " never unloaded", true, onServer(() ->
                        !sale.centre.isRemoved() && MultiplayerSmokeServer.townEntity(level, sale.buyer.getPosition()) == sale.centre));
            }
        }
        check("seller proceeds", (long) PRICE * sales.size(), onServer(() -> seller.getResourceCount(Currency.ledgerId())));
        check("seller cargo", 0L, onServer(() -> seller.getResourceCount(ITEM) + seller.getEscrowResourceCount(ITEM)));
    }

    // ---- Steps, all on the server thread ---------------------------------------------------------

    private Object build() {
        TownManager manager = TownManager.get(level);
        if (!manager.getAllTowns().isEmpty() || !ContractBoard.get(level).getContracts().isEmpty()) {
            throw new IllegalStateException("not an empty world");
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        seller = town(new BlockPos(0, y, 0), "Sender", 0);
        for (Case path : Case.values()) {
            for (boolean control : new boolean[]{false, true}) {
                Sale sale = new Sale();
                sale.path = path;
                sale.control = control;
                BlockPos pos = new BlockPos(path.ordinal() * 200, y, control ? -DISTANCE : DISTANCE);
                sale.buyer = town(pos, path + (control ? " loaded" : " unloaded"), CASH);
                sale.centre = MultiplayerSmokeServer.townEntity(level, pos);
                force(sale, true);
                sell(sale);
                sales.add(sale);
            }
        }
        return null;
    }

    private Town town(BlockPos pos, String name, int cash) {
        Town town = TownManager.get(level).getTown(MultiplayerSmokeServer.placeTown(level, pos, name));
        town.addResource(ITEM, -town.getResourceCount(ITEM));
        town.addResource(Currency.ledgerId(), cash - town.getResourceCount(Currency.ledgerId()));
        return town;
    }

    private void sell(Sale sale) {
        ContractBoard board = ContractBoard.get(level);
        seller.addEscrowResource(ITEM, QUANTITY);
        SellContract lot = new SellContract(seller.getId(), seller.getName(), 60_000, ITEM, QUANTITY, 1);
        board.addContract(lot);
        board.addBid(lot.getId(), sale.buyer.getId(), PRICE, level);
        lot.expireNow();
        board.tick(level);
        sale.lot = lot;
        sale.fee = ContractBoard.calculateCourierCost(seller, sale.buyer);
        if (!sale.buyer.getId().equals(lot.getWinningTownId()) || sale.fee <= 0) {
            throw new IllegalStateException("the seeded auction did not sell");
        }
        // Simulate acceptance. The real board processes the cargo and creates the payout.
        lot.setCourierId(COURIER);
        lot.extendExpiry(3_600_000L);
        board.updateContract(lot);
    }

    private Object insert(Sale sale, int amount) {
        if (!sale.centre.getItem(0).isEmpty()) {
            throw new IllegalStateException(sale.name() + " still has cargo in its slot");
        }
        sale.centre.setItem(0, ContractItemHelper.createContractItem(ITEM, amount, sale.lot.getId(), sale.buyer.getId(),
                sale.buyer.getName(), seller.getName()));
        return null;
    }

    private void finish(Sale sale) throws Exception {
        switch (sale.path) {
            case BOARD -> check(sale.name() + " takes the rest", true, onServer(() ->
                    ContractBoard.get(level).processCourierDelivery(sale.lot.getId(), QUANTITY - PARTIAL)));
            case MAIL -> {
                onServer(() -> expire(sale));
                waitFor("the mail to take over", 10, () -> sale.lot.isSnailMail());
                onServer(() -> expire(sale));
            }
            case SLOT -> { }
        }
        if (sale.path != Case.SLOT) {
            waitFor(sale.name() + " to settle", 10, () -> sale.lot.isDelivered());
        }
    }

    private static Object expire(Sale sale) {
        sale.lot.expireNow();
        return null;
    }

    private Object reconnect(Sale sale) {
        TownInterfaceEntity back = MultiplayerSmokeServer.townEntity(level, sale.buyer.getPosition());
        if (back == sale.centre) {
            throw new IllegalStateException(sale.name() + " kept its old Town Centre, so it never unloaded");
        }
        if (back.getTown() != sale.buyer) {
            throw new IllegalStateException(sale.name() + " came back linked to " + back.getTownId());
        }
        LOGGER.info("CHUNK_RELOADED case={} town={} slot={}", sale.path, back.getTownId(), back.getItem(0).getCount());
        sale.centre = back;
        return null;
    }

    private Object force(Sale sale, boolean on) {
        level.setChunkForced(chunkX(sale), chunkZ(sale), on);
        return null;
    }

    private static int chunkX(Sale sale) {
        return sale.buyer.getPosition().getX() >> 4;
    }

    private static int chunkZ(Sale sale) {
        return sale.buyer.getPosition().getZ() >> 4;
    }

    /** Does not load the chunk, unlike asking for the block entity. */
    private boolean loaded(Sale sale) {
        return level.hasChunkAt(sale.buyer.getPosition());
    }

    private Books books(Sale sale, boolean readSlot) {
        Town buyer = sale.buyer;
        List<String> rewards = buyer.getPaymentBoard().getRewardsBySource(RewardSource.COURIER_DELIVERY).stream()
                .map(reward -> reward.getEligibility() + " "
                        + sale.lot.getId().toString().equals(reward.getMetadata().get("contractId")) + " "
                        + reward.getRewards().stream().filter(Currency::is).mapToInt(stack -> stack.getCount()).sum())
                .toList();
        return new Books(buyer.getResourceCount(ITEM), buyer.getResourceCount(Currency.ledgerId()),
                buyer.getEscrowResourceCount(Currency.ledgerId()),
                ContractBoard.get(level).getInTransitResourceCount(buyer.getId(), ITEM),
                sale.lot.getEscrowedCourierCost(), sale.lot.isCompleted(), sale.lot.isDelivered(), sale.lot.isSnailMail(),
                rewards, readSlot ? sale.centre.getItem(0).getCount() : 0);
    }

    /** The whole lot once, the price and fee once, and one reward unless the mail used up the fee. */
    private static Books expected(Sale sale) {
        boolean mail = sale.path == Case.MAIL;
        return new Books(QUANTITY, CASH - PRICE - sale.fee, 0, 0, 0, true, true, mail,
                mail ? List.of() : List.of(COURIER + " true " + sale.fee), 0);
    }

    // ---- Script thread ---------------------------------------------------------------------------

    private <T> T onServer(Supplier<T> look) throws Exception {
        return level.getServer().submit(look).get();
    }

    private boolean reached(int seconds, BooleanSupplier ready) throws Exception {
        long deadline = System.currentTimeMillis() + seconds * 1000L;
        while (!onServer(ready::getAsBoolean)) {
            if (System.currentTimeMillis() > deadline) {
                return false;
            }
            Thread.sleep(50);
        }
        return true;
    }

    private void waitFor(String what, int seconds, BooleanSupplier ready) throws Exception {
        if (!reached(seconds, ready)) {
            throw new IllegalStateException("timed out waiting for " + what);
        }
    }

    private static void check(String rule, Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException(rule + ": expected " + expected + ", got " + actual);
        }
    }
}
