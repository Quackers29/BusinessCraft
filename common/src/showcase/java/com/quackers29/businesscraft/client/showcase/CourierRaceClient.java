package com.quackers29.businesscraft.client.showcase;

import com.google.gson.JsonObject;
import com.quackers29.businesscraft.api.PlatformAccess;
import com.quackers29.businesscraft.contract.viewmodel.ContractDetailViewModel;
import com.quackers29.businesscraft.contract.viewmodel.ContractSummaryViewModel;
import com.quackers29.businesscraft.data.cache.TownDataCacheManager;
import com.quackers29.businesscraft.menu.PaymentBoardMenu;
import com.quackers29.businesscraft.network.packets.ui.AcceptCourierContractPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenContractBoardPacket;
import com.quackers29.businesscraft.network.packets.ui.OpenPaymentBoardPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestContractDetailPacket;
import com.quackers29.businesscraft.network.packets.ui.RequestContractListPacket;
import com.quackers29.businesscraft.town.data.RewardEntry;
import com.quackers29.businesscraft.ui.screens.town.ContractBoardScreen;
import com.quackers29.businesscraft.ui.screens.town.ContractDetailScreen;
import com.quackers29.businesscraft.ui.screens.town.PaymentBoardScreen;
import com.quackers29.businesscraft.util.ContractItemHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Client half of the courier stage. Follows {@link CourierRaceServer}'s cues one at a time on its own
 * thread, using the mod's screens and packets on the client thread the way a player's clicks would.
 */
final class CourierRaceClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("BusinessCraft/MpCourier");
    private static final long CUE_TIMEOUT = 16 * 60_000;
    private static final long WAIT_MILLIS = 20_000;
    /** Long enough for a refused click to have been answered before the server looks. */
    private static final long SETTLE_MILLIS = 600;
    private static final int ACTIVE_TAB = 1;
    private static final int HOPPER_SLOTS = 5;

    private static volatile boolean started;
    private static volatile boolean finished;
    private static volatile String failure;

    private final Minecraft minecraft;
    private final Path directory;
    private final int port;

    private CourierRaceClient(Minecraft minecraft, Path directory, int port) {
        this.minecraft = minecraft;
        this.directory = directory;
        this.port = port;
    }

    static boolean enabled() {
        return CourierRaceLink.directory() != null;
    }

    /** Call every client tick of the stage. @return true once the server has ended it */
    static boolean tick(Minecraft minecraft, int port) {
        if (!started) {
            started = true;
            Thread thread = new Thread(new CourierRaceClient(minecraft, CourierRaceLink.directory(), port)::run,
                    "bc-courier-race");
            thread.setDaemon(true);
            thread.start();
        }
        return finished;
    }

    /** @return why the stage broke on this client, or null */
    static String failure() {
        return failure;
    }

    private void run() {
        try {
            String name = minecraft.getUser().getName();
            for (int number = 1; !finished; number++) {
                JsonObject cue = CourierRaceLink.await(CourierRaceLink.cue(directory, name, number), CUE_TIMEOUT);
                String action = cue.get("action").getAsString();
                LOGGER.info("MP_COURIER_CUE {} {}", number, cue);
                Map<String, Object> reply = new LinkedHashMap<>();
                reply.put("viewer", name);
                reply.put("action", action);
                try {
                    perform(action, cue, reply);
                    reply.put("ok", true);
                } catch (Exception problem) {
                    LOGGER.error("MP_COURIER_CUE_FAILED {}", action, problem);
                    reply.put("ok", false);
                    reply.put("failure", String.valueOf(problem.getMessage()));
                }
                CourierRaceLink.write(CourierRaceLink.reply(directory, name, number), reply);
                if ("finish".equals(action)) {
                    if (!cue.get("ok").getAsBoolean()) {
                        failure = "the courier stage failed on the server";
                    }
                    finished = true;
                }
            }
        } catch (Exception problem) {
            LOGGER.error("MP_COURIER_CLIENT_FAILED", problem);
            failure = "courier stage: " + problem.getMessage();
            finished = true;
        }
    }

    private void perform(String action, JsonObject cue, Map<String, Object> reply) throws Exception {
        switch (action) {
            case "hello", "finish" -> {
            }
            case "board" -> openJob(cue, reply);
            case "accept" -> accept(cue, reply);
            case "retry" -> retry(cue);
            case "view" -> view(cue, reply);
            case "claim" -> claim(cue, reply);
            case "withdraw" -> withdraw(cue, reply);
            case "hopper" -> fillHopper(cue, reply);
            case "drop" -> drop();
            case "rejoin" -> rejoin();
            default -> throw new IllegalArgumentException("unknown cue " + action);
        }
    }

    /** Opens the Contract Board, then the job's detail screen with its Accept button. */
    private void openJob(JsonObject cue, Map<String, Object> reply) throws Exception {
        UUID contract = contract(cue);
        closeScreens();
        send(new OpenContractBoardPacket(pos(cue)));
        ContractBoardScreen board = await("the contract board", () ->
                minecraft.screen instanceof ContractBoardScreen screen ? screen : null);
        onClient(() -> {
            TownDataCacheManager.clearContractListCache();
            return null;
        });
        send(new RequestContractListPacket("active", 0, 50));
        ContractSummaryViewModel row = await("the job in the Active tab", () -> {
            TownDataCacheManager.ContractListCache list = TownDataCacheManager.getContractListCache("active");
            return list == null ? null : list.contracts.stream()
                    .filter(entry -> contract.equals(entry.getContractId())).findFirst().orElse(null);
        });
        onClient(() -> {
            minecraft.setScreen(new ContractDetailScreen(row, board, ACTIVE_TAB));
            return null;
        });
        await("the Accept button", this::acceptButton);
        // The detail answer rebuilds the buttons once. Let it, so the press lands on the final button.
        Thread.sleep(SETTLE_MILLIS);
        reply.put("canAccept", row.canAcceptCourier() && await("the Accept button", this::acceptButton) != null);
    }

    private Button acceptButton() {
        if (!(minecraft.screen instanceof ContractDetailScreen screen)) {
            return null;
        }
        return screen.children().stream()
                .filter(child -> child instanceof Button button && button.active
                        && "Accept Job".equals(button.getMessage().getString()))
                .map(Button.class::cast).findFirst().orElse(null);
    }

    private void accept(JsonObject cue, Map<String, Object> reply) throws Exception {
        long wait = cue.get("at").getAsLong() - System.currentTimeMillis();
        if (wait > 0) {
            Thread.sleep(wait);
        }
        reply.put("pressedAt", onClient(() -> {
            Button button = acceptButton();
            if (button == null) {
                throw new IllegalStateException("the Accept button was gone before it was pressed");
            }
            button.onPress();
            return System.currentTimeMillis();
        }));
    }

    /** A client that still believes the job is open, with the board still on screen. */
    private void retry(JsonObject cue) throws Exception {
        send(new AcceptCourierContractPacket(contract(cue)));
        Thread.sleep(SETTLE_MILLIS);
    }

    private void view(JsonObject cue, Map<String, Object> reply) throws Exception {
        UUID contract = contract(cue);
        onClient(() -> {
            TownDataCacheManager.clearContractDetailCache();
            return null;
        });
        send(new RequestContractDetailPacket(contract));
        ContractDetailViewModel detail = await("the job's details", () -> {
            ContractDetailViewModel cached = TownDataCacheManager.getCachedContractDetail();
            return cached != null && contract.equals(cached.getContractId()) ? cached : null;
        });
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("courier", detail.getCourierName());
        view.put("canAccept", detail.canAcceptCourier());
        view.put("delivered", detail.getDeliveredAmount());
        view.put("finished", detail.isDelivered());
        reply.put("view", view);
    }

    /** Presses Claim for the job's reward. A reward that is not on the board is reported, not an error. */
    private void claim(JsonObject cue, Map<String, Object> reply) throws Exception {
        PaymentBoardMenu menu = openPaymentBoard(cue);
        Thread.sleep(SETTLE_MILLIS);
        RewardEntry reward = onClient(() -> menu.getUnclaimedRewards().stream()
                .filter(entry -> cue.get("source").getAsString().equals(entry.getSource().name())
                        && cue.get("contract").getAsString().equals(entry.getMetadata().get("contractId")))
                .findFirst().orElse(null));
        reply.put("listed", reward != null);
        if (reward != null) {
            onClient(() -> {
                menu.claimReward(reward.getId(), cue.get("toBuffer").getAsBoolean());
                return null;
            });
            Thread.sleep(SETTLE_MILLIS);
        }
    }

    /** Shift-clicks every slot of the town buffer that holds this job's cargo. */
    private void withdraw(JsonObject cue, Map<String, Object> reply) throws Exception {
        PaymentBoardMenu menu = openPaymentBoard(cue);
        Thread.sleep(SETTLE_MILLIS);
        int bufferSlots = menu.slots.size() - 36;
        reply.put("moved", shiftClick(menu, 0, bufferSlots, contract(cue)));
        Thread.sleep(SETTLE_MILLIS);
    }

    private PaymentBoardMenu openPaymentBoard(JsonObject cue) throws Exception {
        closeScreens();
        send(new OpenPaymentBoardPacket(pos(cue)));
        return await("the payment board", () ->
                minecraft.screen instanceof PaymentBoardScreen screen ? screen.getMenu() : null);
    }

    private void fillHopper(JsonObject cue, Map<String, Object> reply) throws Exception {
        closeScreens();
        BlockPos hopper = pos(cue);
        await("the hopper's chunk", () -> minecraft.level.getBlockState(hopper)
                .is(net.minecraft.world.level.block.Blocks.HOPPER) ? hopper : null);
        onClient(() -> minecraft.gameMode.useItemOn(minecraft.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(hopper), Direction.UP, hopper, false)));
        HopperScreen screen = await("the hopper", () ->
                minecraft.screen instanceof HopperScreen open ? open : null);
        Thread.sleep(SETTLE_MILLIS);
        AbstractContainerMenu menu = screen.getMenu();
        reply.put("moved", shiftClick(menu, HOPPER_SLOTS, menu.slots.size(), contract(cue)));
    }

    private int shiftClick(AbstractContainerMenu menu, int from, int to, UUID contract) throws Exception {
        return onClient(() -> {
            int moved = 0;
            for (int slot = from; slot < to; slot++) {
                if (ContractItemHelper.matchesContract(menu.getSlot(slot).getItem(), contract)) {
                    moved += menu.getSlot(slot).getItem().getCount();
                    minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.QUICK_MOVE,
                            minecraft.player);
                }
            }
            return moved;
        });
    }

    private void drop() throws Exception {
        onClient(() -> {
            minecraft.level.disconnect();
            minecraft.clearLevel(new TitleScreen());
            return null;
        });
    }

    private void rejoin() throws Exception {
        String address = "127.0.0.1:" + port;
        onClient(() -> {
            ConnectScreen.startConnecting(minecraft.screen, minecraft, ServerAddress.parseString(address),
                    new ServerData("BusinessCraft mp smoke", address, false), false);
            return null;
        });
        await("the world after rejoining", () ->
                minecraft.player != null && minecraft.level != null && minecraft.screen == null ? true : null);
    }

    private void closeScreens() throws Exception {
        onClient(() -> {
            if (minecraft.player != null) {
                minecraft.player.closeContainer();
            }
            minecraft.setScreen(null);
            return null;
        });
    }

    private void send(Object packet) throws Exception {
        onClient(() -> {
            PlatformAccess.getNetworkMessages().sendToServer(packet);
            return null;
        });
    }

    private <T> T onClient(Supplier<T> work) throws Exception {
        return minecraft.submit(work).get();
    }

    private <T> T await(String what, Supplier<T> look) throws Exception {
        long deadline = System.currentTimeMillis() + WAIT_MILLIS;
        while (true) {
            T found = onClient(look);
            if (found != null) {
                return found;
            }
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("waited too long for " + what);
            }
            Thread.sleep(50);
        }
    }

    private static UUID contract(JsonObject cue) {
        return UUID.fromString(cue.get("contract").getAsString());
    }

    private static BlockPos pos(JsonObject cue) {
        return new BlockPos(cue.get("x").getAsInt(), cue.get("y").getAsInt(), cue.get("z").getAsInt());
    }
}
