package com.quackers29.businesscraft.client.showcase;

import com.google.gson.JsonObject;
import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.menu.ContractBoardMenu;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.ClaimStatus;
import com.quackers29.businesscraft.town.data.RewardEntry;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.util.ContractItemHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Courier stage of the multiplayer smoke. Two real clients press Accept on the same job. The script
 * runs on its own thread and hops to the server thread for every look at the game, so the steps read
 * in order and the server keeps ticking while a client works.
 *
 * <p>The server seeds and closes each auction, moves the players and reads state. It never assigns a
 * courier, hands out cargo or delivers: those only happen through packets and a hopper. The evidence
 * goes to {@code courier-server.json}, which {@code tools/mp_courier_evidence.py} checks against the
 * server log.
 */
final class CourierRaceServer {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/MpCourier");
    private static final String ALPHA = "BC_Alpha";
    private static final String BETA = "BC_Beta";
    private static final String ITEM = "iron";
    private static final int QUANTITY = 20;
    private static final int PRICE = 32;
    /** Longer than a client frame at the smoke's 10 FPS cap, shorter than the board's 3 s refresh. */
    private static final long SKEW_MILLIS = 400;
    private static final long CLIENT_TIMEOUT = 90_000;
    private static final long READY_TIMEOUT = 15 * 60_000;

    private final ServerLevel level;
    private final MinecraftServer server;
    private final BlockPos sellerPos;
    private final BlockPos buyerPos;
    private final Path directory;
    private final Map<String, Integer> cues = new LinkedHashMap<>();
    private final List<Map<String, Object>> rounds = new ArrayList<>();
    private Map<String, Object> round;
    private List<Map<String, Object>> checks;

    private CourierRaceServer(ServerLevel level, BlockPos sellerPos, BlockPos buyerPos, Path directory) {
        this.level = level;
        this.server = level.getServer();
        this.sellerPos = sellerPos;
        this.buyerPos = buyerPos;
        this.directory = directory;
    }

    /** Waits in the background for both clients to finish the scene checks, then runs the stage once. */
    static void start(ServerLevel level, BlockPos sellerPos, BlockPos buyerPos) {
        Path directory = CourierRaceLink.directory();
        if (directory == null) {
            return;
        }
        Thread thread = new Thread(new CourierRaceServer(level, sellerPos, buyerPos, directory)::run, "bc-courier-race");
        thread.setDaemon(true);
        thread.start();
    }

    private void run() {
        String failure = "";
        try {
            cue(ALPHA, "hello", Map.of());
            cue(BETA, "hello", Map.of());
            answer(ALPHA, READY_TIMEOUT);
            answer(BETA, READY_TIMEOUT);
            onServer(this::prepareWorld);
            deliveryRound("alpha-first", ALPHA, BETA, true);
            deliveryRound("beta-first", BETA, ALPHA, false);
            disconnectRound();
            bufferRound();
        } catch (Exception problem) {
            failure = String.valueOf(problem.getMessage());
            LOGGER.error("MP_COURIER_FAILED", problem);
        }
        for (Map<String, Object> done : rounds) {
            for (Object check : (List<?>) done.get("checks")) {
                if (failure.isEmpty() && !Boolean.TRUE.equals(((Map<?, ?>) check).get("ok"))) {
                    failure = done.get("id") + ": " + check;
                }
            }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", failure.isEmpty());
        body.put("failure", failure);
        body.put("players", Map.of(ALPHA, offlineId(ALPHA), BETA, offlineId(BETA)));
        body.put("rounds", rounds);
        try {
            CourierRaceLink.write(directory.resolve("courier-server.json"), body);
            for (String player : List.of(ALPHA, BETA)) {
                cue(player, "finish", Map.of("ok", failure.isEmpty()));
            }
        } catch (IOException problem) {
            LOGGER.error("MP_COURIER_FAILED could not write evidence", problem);
        }
        LOGGER.info("MP_COURIER_DONE ok={} rounds={}", failure.isEmpty(), rounds.size());
    }

    // ---- Rounds ------------------------------------------------------------------------------

    /** One race, one pickup, one delivery, one reward. */
    private void deliveryRound(String id, String first, String second, boolean throughBuffer) throws Exception {
        long stockBefore = onServer(() -> buyer().getResourceCount(ITEM));
        Sale sale = race(id, first, second, SKEW_MILLIS);
        String winner = sale.winner;
        String loser = sale.loser;
        check("the first request wins", first, winner);

        ask(loser, "claim", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, false));
        check("loser cannot collect the cargo", "UNCLAIMED 0", onServer(() ->
                status(seller(), sale, RewardSource.COURIER_PICKUP) + " " + cargo(loser, sale)));
        ask(winner, "claim", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, throughBuffer));
        if (throughBuffer) {
            ask(winner, "withdraw", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, true));
        }
        check("winner holds all the cargo", "CLAIMED " + QUANTITY, onServer(() ->
                status(seller(), sale, RewardSource.COURIER_PICKUP) + " " + cargo(winner, sale)));
        ask(winner, "claim", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, throughBuffer));
        check("a second pickup adds nothing", QUANTITY, onServer(() -> cargo(winner, sale)));

        onServer(() -> place(winner, buyerPos, 2));
        ask(winner, "hopper", at(buyerPos.above(), sale.id, RewardSource.COURIER_PICKUP, false));
        waitFor("the hopper to deliver everything", 60_000, () -> sale.lot.getDeliveredAmount() >= QUANTITY);
        pause(1000);
        check("cargo left with the winner", 0, onServer(() -> cargo(winner, sale)));
        check("buyer stock", stockBefore + QUANTITY, onServer(() -> buyer().getResourceCount(ITEM)));
        settled(sale, 1);

        onServer(() -> place(loser, buyerPos, -2));
        ask(loser, "claim", at(buyerPos, sale.id, RewardSource.COURIER_DELIVERY, false));
        check("loser cannot take the reward", "UNCLAIMED 0", onServer(() ->
                status(buyer(), sale, RewardSource.COURIER_DELIVERY) + " " + coins(loser)));
        for (int attempt = 0; attempt < 2; attempt++) {
            ask(winner, "claim", at(buyerPos, sale.id, RewardSource.COURIER_DELIVERY, false));
        }
        check("winner is paid the fee once", "CLAIMED " + sale.fee, onServer(() ->
                status(buyer(), sale, RewardSource.COURIER_DELIVERY) + " " + coins(winner)));
        views("after", sale);
    }

    /** Both press at the same moment. Whoever wins drops out before collecting. */
    private void disconnectRound() throws Exception {
        long stockBefore = onServer(() -> buyer().getResourceCount(ITEM));
        Sale sale = race("winner-disconnects", ALPHA, BETA, 0);
        String winner = sale.winner;
        String loser = sale.loser;
        ask(winner, "drop", Map.of());
        waitFor("the winner to leave", 30_000, () -> player(winner) == null);
        ask(loser, "retry", Map.of("contract", sale.id));
        ask(loser, "claim", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, false));
        check("the job stays with the absent winner", offlineId(winner), onServer(() -> String.valueOf(sale.lot.getCourierId())));
        check("loser cannot collect it", "UNCLAIMED 0", onServer(() ->
                status(seller(), sale, RewardSource.COURIER_PICKUP) + " " + cargo(loser, sale)));

        onServer(() -> {
            sale.lot.expireNow();
            ContractBoard.get(level).tick(level);
            return null;
        });
        check("the mail takes over", "true EXPIRED", onServer(() -> sale.lot.isSnailMail() + " "
                + status(seller(), sale, RewardSource.COURIER_PICKUP)));
        ask(winner, "rejoin", Map.of());
        waitFor("the winner to come back", 60_000, () -> player(winner) != null);
        onServer(() -> place(winner, sellerPos, -2));
        ask(winner, "claim", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, false));
        check("the late winner gets no cargo", 0, onServer(() -> cargo(winner, sale)));
        onServer(() -> {
            sale.lot.expireNow();
            ContractBoard.get(level).tick(level);
            return null;
        });
        check("buyer stock", stockBefore + QUANTITY, onServer(() -> buyer().getResourceCount(ITEM)));
        settled(sale, 0);
        views("after", sale);
    }

    /**
     * The Payment Board screen always claims into the town's buffer, which any player at the board can
     * empty. This records how much of the winner's cargo the other player gets that way. It is an
     * observation about the current design, so it is reported and not judged here.
     */
    private void bufferRound() throws Exception {
        Sale sale = race("shared-buffer", ALPHA, BETA, SKEW_MILLIS);
        ask(sale.winner, "claim", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, true));
        ask(sale.loser, "withdraw", at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, true));
        round.put("cargoTakenByLoser", onServer(() -> cargo(sale.loser, sale)));
    }

    // ---- Race --------------------------------------------------------------------------------

    private static final class Sale {
        private SellContract lot;
        private String id;
        private int fee;
        private String winner;
        private String loser;
    }

    private Sale race(String id, String first, String second, long skew) throws Exception {
        round = new LinkedHashMap<>();
        checks = new ArrayList<>();
        rounds.add(round);
        round.put("id", id);
        Sale sale = onServer(this::sell);
        round.put("contract", sale.id);
        round.put("first", first);
        round.put("second", second);
        round.put("skewMillis", skew);
        round.put("fee", sale.fee);
        round.put("checks", checks);

        for (String player : List.of(first, second)) {
            onServer(() -> {
                player(player).getInventory().clearContent();
                return place(player, sellerPos, player.equals(first) ? 2 : -2);
            });
        }
        Map<String, Object> board = at(sellerPos, sale.id, RewardSource.COURIER_PICKUP, false);
        cue(first, "board", board);
        cue(second, "board", board);
        for (String player : List.of(first, second)) {
            check(player + " is offered the job", true, answer(player, CLIENT_TIMEOUT).get("canAccept").getAsBoolean());
            check(player + " has a valid board open", true, onServer(() ->
                    player(player).containerMenu instanceof ContractBoardMenu menu && menu.stillValid(player(player))));
        }
        check("nobody has the job yet", "null", onServer(() -> String.valueOf(sale.lot.getCourierId())));

        long when = System.currentTimeMillis() + 1500;
        cue(first, "accept", Map.of("at", when));
        cue(second, "accept", Map.of("at", when + skew));
        Map<String, Object> pressed = new LinkedHashMap<>();
        pressed.put(first, answer(first, CLIENT_TIMEOUT).get("pressedAt").getAsLong());
        pressed.put(second, answer(second, CLIENT_TIMEOUT).get("pressedAt").getAsLong());
        round.put("pressedAt", pressed);
        waitFor("a courier", 10_000, () -> sale.lot.getCourierId() != null);
        pause(500);

        String courier = onServer(() -> String.valueOf(sale.lot.getCourierId()));
        sale.winner = courier.equals(offlineId(first)) ? first : second;
        sale.loser = sale.winner.equals(first) ? second : first;
        check("the courier is one of the two players", offlineId(sale.winner), courier);
        round.put("winner", sale.winner);
        ask(sale.loser, "retry", Map.of("contract", sale.id));
        check("a retry changes nothing", courier, onServer(() -> String.valueOf(sale.lot.getCourierId())));
        check("one pickup, for the winner", List.of(courier), onServer(() ->
                rewards(seller(), sale, RewardSource.COURIER_PICKUP).stream().map(RewardEntry::getEligibility).toList()));
        views("assigned", sale);
        return sale;
    }

    private Sale sell() {
        Town seller = seller();
        Town buyer = buyer();
        ContractBoard board = ContractBoard.get(level);
        seller.addEscrowResource(ITEM, QUANTITY);
        buyer.addResource(Currency.ledgerId(), PRICE + ContractBoard.calculateCourierCost(seller, buyer));
        SellContract lot = new SellContract(seller.getId(), seller.getName(), 60_000, ITEM, QUANTITY, 1);
        board.addContract(lot);
        board.addBid(lot.getId(), buyer.getId(), PRICE, level);
        lot.expireNow();
        board.tick(level);
        if (!buyer.getId().equals(lot.getWinningTownId())) {
            throw new IllegalStateException("the seeded auction did not sell");
        }
        Sale sale = new Sale();
        sale.lot = lot;
        sale.id = lot.getId().toString();
        sale.fee = lot.getEscrowedCourierCost();
        if (sale.fee <= 0) {
            throw new IllegalStateException("the seeded job pays no courier fee");
        }
        return sale;
    }

    // ---- State -------------------------------------------------------------------------------

    private Object prepareWorld() {
        BlockPos above = buyerPos.above();
        level.setBlock(above, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN), 3);
        return null;
    }

    private void settled(Sale sale, int rewards) throws Exception {
        check("contract finished", "true true", onServer(() -> sale.lot.isCompleted() + " " + sale.lot.isDelivered()));
        check("nothing in transit", 0L, onServer(() ->
                ContractBoard.get(level).getInTransitResourceCount(buyer().getId(), ITEM)));
        check("courier fee left escrow", "0 0", onServer(() -> sale.lot.getEscrowedCourierCost() + " "
                + buyer().getEscrowResourceCount(Currency.ledgerId())));
        check("delivery rewards", rewards, onServer(() ->
                rewards(buyer(), sale, RewardSource.COURIER_DELIVERY).size()));
    }

    private Town seller() {
        return town(sellerPos);
    }

    private Town buyer() {
        return town(buyerPos);
    }

    private Town town(BlockPos pos) {
        return TownManager.get(level).getAllTowns().values().stream()
                .filter(town -> pos.equals(town.getPosition())).findFirst().orElseThrow();
    }

    private static List<RewardEntry> rewards(Town town, Sale sale, RewardSource source) {
        return town.getPaymentBoard().getRewardsBySource(source).stream()
                .filter(entry -> sale.id.equals(entry.getMetadata().get("contractId"))).toList();
    }

    private static String status(Town town, Sale sale, RewardSource source) {
        List<ClaimStatus> found = rewards(town, sale, source).stream().map(RewardEntry::getStatus).toList();
        return found.size() == 1 ? found.get(0).name() : found.toString();
    }

    private int cargo(String name, Sale sale) {
        return count(name, stack -> ContractItemHelper.matchesContract(stack, sale.lot.getId()));
    }

    private int coins(String name) {
        return count(name, Currency::is);
    }

    private int count(String name, java.util.function.Predicate<ItemStack> rule) {
        ServerPlayer player = player(name);
        int total = rule.test(player.containerMenu.getCarried()) ? player.containerMenu.getCarried().getCount() : 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            total += rule.test(stack) ? stack.getCount() : 0;
        }
        return total;
    }

    private ServerPlayer player(String name) {
        return server.getPlayerList().getPlayerByName(name);
    }

    private static String offlineId(String name) {
        return net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name).toString();
    }

    private Object place(String name, BlockPos town, int side) {
        ServerPlayer player = player(name);
        player.closeContainer();
        player.setGameMode(GameType.SURVIVAL);
        player.teleportTo(level, town.getX() + side + 0.5, town.getY(), town.getZ() + 0.5, side > 0 ? 90f : -90f, 0f);
        return null;
    }

    // ---- Clients -----------------------------------------------------------------------------

    private static Map<String, Object> at(BlockPos pos, String contract, RewardSource source, boolean toBuffer) {
        return Map.of("x", pos.getX(), "y", pos.getY(), "z", pos.getZ(), "contract", contract,
                "source", source.name(), "toBuffer", toBuffer);
    }

    private void cue(String player, String action, Map<String, Object> details) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>(details);
        body.put("action", action);
        int number = cues.merge(player, 1, Integer::sum);
        CourierRaceLink.write(CourierRaceLink.cue(directory, player, number), body);
    }

    private JsonObject answer(String player, long timeout) throws IOException, InterruptedException {
        JsonObject reply = CourierRaceLink.await(CourierRaceLink.reply(directory, player, cues.get(player)), timeout);
        if (!reply.get("ok").getAsBoolean()) {
            throw new IllegalStateException(player + " could not do its part: " + reply);
        }
        return reply;
    }

    private JsonObject ask(String player, String action, Map<String, Object> details)
            throws IOException, InterruptedException {
        cue(player, action, details);
        return answer(player, CLIENT_TIMEOUT);
    }

    /** What each client is told about the job by the server it is connected to. */
    private void views(String moment, Sale sale) throws Exception {
        Map<String, Object> seen = new LinkedHashMap<>();
        for (String player : List.of(ALPHA, BETA)) {
            seen.put(player, ask(player, "view", Map.of("contract", sale.id)).get("view"));
        }
        round.put(moment, seen);
    }

    // ---- Plumbing ----------------------------------------------------------------------------

    private void check(String rule, Object expected, Object actual) {
        boolean ok = String.valueOf(expected).equals(String.valueOf(actual));
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("rule", rule);
        row.put("expected", String.valueOf(expected));
        row.put("actual", String.valueOf(actual));
        row.put("ok", ok);
        checks.add(row);
        if (!ok) {
            LOGGER.error("MP_COURIER_CHECK {} expected {} got {}", rule, expected, actual);
        }
    }

    private <T> T onServer(Supplier<T> look) throws Exception {
        return server.submit(look).get();
    }

    private void waitFor(String what, long timeout, BooleanSupplier ready) throws Exception {
        long deadline = System.currentTimeMillis() + timeout;
        while (!onServer(ready::getAsBoolean)) {
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("timed out waiting for " + what);
            }
            pause(50);
        }
    }

    private static void pause(long millis) throws InterruptedException {
        Thread.sleep(millis);
    }
}
