package com.quackers29.businesscraft.client.showcase;

import com.quackers29.businesscraft.contract.ContractBoard;
import com.quackers29.businesscraft.contract.SellContract;
import com.quackers29.businesscraft.mc.Currency;
import com.quackers29.businesscraft.town.Town;
import com.quackers29.businesscraft.town.TownManager;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Dev-only three-process persistence check. The adjacent file holds identity only, never gameplay state. */
final class ContractRestartScenario {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/Restart");
    private static final String ITEM = "iron";
    private static final UUID COURIER = new UUID(42, 7);
    private static final Path ID = Path.of("contract-id.txt");
    private static final int QUANTITY = 20, PRICE = 32, PARTIAL = 7;

    private ContractRestartScenario() {}

    static void run(ServerLevel level, String phase) {
        try {
            check("dedicated", level.getServer().isDedicatedServer());
            var board = ContractBoard.get(level);
            var manager = TownManager.get(level);
            if ("seed".equals(phase)) {
                check("empty world", manager.getAllTowns().isEmpty() && board.getContracts().isEmpty() && !Files.exists(ID));
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                var seller = manager.getTown(MultiplayerSmokeServer.placeTown(level, new BlockPos(0, y, 0), "Sender"));
                var buyer = manager.getTown(MultiplayerSmokeServer.placeTown(level, new BlockPos(0, y, 120), "Receiver"));
                for (Town town : new Town[]{seller, buyer}) {
                    town.addResource(ITEM, -town.getResourceCount(ITEM));
                    town.addResource(Currency.ledgerId(), -town.getResourceCount(Currency.ledgerId()));
                }
                buyer.addResource(Currency.ledgerId(), 100);
                seller.addEscrowResource(ITEM, QUANTITY);
                var lot = new SellContract(seller.getId(), seller.getName(), 60_000, ITEM, QUANTITY, 1);
                board.addContract(lot);
                board.addBid(lot.getId(), buyer.getId(), PRICE, level);
                lot.expireNow();
                board.tick(level);
                check("auction", buyer.getId().equals(lot.getWinningTownId()));
                // Simulate acceptance. The real board processes both legs and creates the payout.
                lot.setCourierId(COURIER);
                lot.setCourierAcceptedTime(GameClock.millis());
                lot.extendExpiry(3_600_000L);
                board.updateContract(lot);
                check("first delivery", board.processCourierDelivery(lot.getId(), PARTIAL));
                Files.writeString(ID, lot.getId().toString());
            } else {
                check("phase", "resume".equals(phase) || "audit".equals(phase));
            }
            check("one saved sale", manager.getAllTowns().size() == 2 && board.getContracts().size() == 1);
            var id = UUID.fromString(Files.readString(ID));
            var lot = (SellContract) board.getContract(id);
            check("saved lot", lot != null && lot.getQuantity() == QUANTITY && ITEM.equals(lot.getResourceId()));
            Town seller = manager.getTown(lot.getIssuerTownId());
            Town buyer = manager.getTown(lot.getWinningTownId());
            for (Town town : new Town[]{seller, buyer}) {
                check("saved town", town != null);
                level.getChunkAt(town.getPosition());
                check("centre linked to town", MultiplayerSmokeServer.townEntity(level, town.getPosition()).getTown() == town);
            }
            check("courier", COURIER.equals(lot.getCourierId()));
            verify(board, lot, seller, buyer, "audit".equals(phase));
            if ("resume".equals(phase)) {
                check("remainder", board.processCourierDelivery(id, QUANTITY - PARTIAL));
                board.tick(level);
            }
            if (!"seed".equals(phase)) {
                check("late duplicate rejected", !board.processCourierDelivery(id, QUANTITY));
                board.tick(level);
                verify(board, lot, seller, buyer, true);
            }
            LOGGER.info("RESTART_PASS phase={} id={} delivered={} escrow={}", phase, id, lot.getDeliveredAmount(),
                    buyer.getEscrowResourceCount(Currency.ledgerId()));
        } catch (IOException | RuntimeException failure) {
            LOGGER.error("RESTART_FAIL phase={}", phase, failure);
        } finally {
            level.getServer().halt(false);
        }
    }

    private static void verify(ContractBoard board, SellContract lot, Town seller, Town buyer, boolean settled) {
        long delivered = settled ? QUANTITY : PARTIAL;
        int fee = ContractBoard.calculateCourierCost(seller, buyer);
        check("positive fee", fee > 0);
        check("seller cargo", seller.getResourceCount(ITEM) == 0 && seller.getEscrowResourceCount(ITEM) == 0);
        check("seller proceeds", seller.getResourceCount(Currency.ledgerId()) == PRICE);
        check("buyer stock", buyer.getResourceCount(ITEM) == delivered);
        check("buyer cash", buyer.getResourceCount(Currency.ledgerId()) == 100 - PRICE - fee);
        check("buyer escrow", buyer.getEscrowResourceCount(Currency.ledgerId()) == (settled ? 0 : fee));
        check("contract escrow", lot.getEscrowedCourierCost() == (settled ? 0 : fee));
        check("delivered quantity", lot.getDeliveredAmount() == delivered);
        check("incoming", board.getInTransitResourceCount(buyer.getId(), ITEM) == QUANTITY - delivered);
        check("settlement", lot.isCompleted() == settled && lot.isDelivered() == settled);
        var rewards = buyer.getPaymentBoard().getRewardsBySource(RewardSource.COURIER_DELIVERY);
        check("reward count", rewards.size() == (settled ? 1 : 0));
        if (settled) {
            var reward = rewards.get(0);
            check("recipient", COURIER.toString().equals(reward.getEligibility()));
            check("reward reference", lot.getId().toString().equals(reward.getMetadata().get("contractId")));
            check("fee paid", reward.getRewards().stream().filter(Currency::is).mapToInt(s -> s.getCount()).sum() == fee);
        }
    }

    private static void check(String rule, boolean ok) {
        if (!ok) throw new IllegalStateException("contract restart failed at " + rule);
    }
}
