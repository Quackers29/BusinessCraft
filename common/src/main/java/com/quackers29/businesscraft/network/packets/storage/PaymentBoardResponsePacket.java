package com.quackers29.businesscraft.network.packets.storage;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.network.BCPacket;
import com.quackers29.businesscraft.network.ClientPacketDispatcher;
import com.quackers29.businesscraft.network.PacketContext;
import com.quackers29.businesscraft.network.ServerPacketGuards;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.economy.Currency;
import com.quackers29.businesscraft.town.data.RewardEntry;
import com.quackers29.businesscraft.town.data.RewardSource;
import com.quackers29.businesscraft.town.data.ClaimStatus;

/**
 * Client-bound packet that sends the current state of payment board rewards to the client.
 */
public class PaymentBoardResponsePacket implements BCPacket {
    private static final Logger LOGGER = LoggerFactory.getLogger(PaymentBoardResponsePacket.class);
    private final List<RewardEntry> rewards;
    /** The server's currency item id, so the client labels fares as the server pays them. */
    private final String currencyItemId;

    /** Server side: carries this server's {@link Currency}. */
    public PaymentBoardResponsePacket(List<RewardEntry> rewards) {
        this(rewards, Currency.itemId().toString());
    }

    public PaymentBoardResponsePacket(List<RewardEntry> rewards, String currencyItemId) {
        this.rewards = new ArrayList<>(rewards);
        this.currencyItemId = currencyItemId != null ? currencyItemId : "";
    }

    public PaymentBoardResponsePacket(FriendlyByteBuf buf) {
        this.currencyItemId = buf.readUtf(ServerPacketGuards.maxPacketStringLength());
        int size = ServerPacketGuards.readBoundedSize(buf);
        this.rewards = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            // Read RewardEntry data
            UUID id = buf.readUUID();
            long timestamp = buf.readLong();
            long expirationTime = buf.readLong();
            String sourceName = buf.readUtf();
            String statusName = buf.readUtf();
            String eligibility = buf.readUtf();

            // Read rewards list
            int rewardCount = ServerPacketGuards.readBoundedSize(buf);
            List<ItemStack> rewardItems = new ArrayList<>(rewardCount);
            for (int j = 0; j < rewardCount; j++) {
                rewardItems.add(buf.readItem());
            }

            // Read metadata map
            int metadataCount = ServerPacketGuards.readBoundedSize(buf);
            java.util.Map<String, String> metadata = new java.util.HashMap<>(metadataCount);
            for (int j = 0; j < metadataCount; j++) {
                String key = buf.readUtf();
                String value = buf.readUtf();
                metadata.put(key, value);
            }

            try {
                RewardSource source = RewardSource.valueOf(sourceName);
                ClaimStatus status = ClaimStatus.valueOf(statusName);
                RewardEntry entry = RewardEntry.fromNetworkWithMetadata(id, timestamp, expirationTime,
                        source, rewardItems, status, eligibility, metadata);
                rewards.add(entry);
            } catch (IllegalArgumentException e) {
                LOGGER.warn("Skipped RewardEntry {} with unknown enum value (source={}, status={})",
                        id, sourceName, statusName);
            }
        }
    }
    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(currencyItemId, ServerPacketGuards.maxPacketStringLength());
        buf.writeInt(rewards.size());
        for (RewardEntry entry : rewards) {
            // Write RewardEntry data
            buf.writeUUID(entry.getId());
            buf.writeLong(entry.getTimestamp());
            buf.writeLong(entry.getExpirationTime());
            buf.writeUtf(entry.getSource().name());
            buf.writeUtf(entry.getStatus().name());
            buf.writeUtf(entry.getEligibility() != null ? entry.getEligibility() : "");

            // Write rewards list
            List<ItemStack> rewardItems = entry.getRewards();
            buf.writeInt(rewardItems.size());
            for (ItemStack stack : rewardItems) {
                buf.writeItem(stack);
            }

            // Write metadata map
            java.util.Map<String, String> metadata = entry.getMetadata();
            buf.writeInt(metadata.size());
            for (java.util.Map.Entry<String, String> metaEntry : metadata.entrySet()) {
                buf.writeUtf(metaEntry.getKey() != null ? metaEntry.getKey() : "");
                buf.writeUtf(metaEntry.getValue() != null ? metaEntry.getValue() : "");
            }
        }
    }

    /**
     * Static encode method needed by ModMessages registration
     */
    public static void encode(PaymentBoardResponsePacket msg, FriendlyByteBuf buf) {
        msg.toBytes(buf);
    }

    /**
     * Static decode method needed by ModMessages registration
     */
    public static PaymentBoardResponsePacket decode(FriendlyByteBuf buf) {
        return new PaymentBoardResponsePacket(buf);
    }

    public void handle(PacketContext context) {
        context.enqueueWork(() -> ClientPacketDispatcher.dispatch(this));
    }

    /**
     * Returns the rewards
     */
    public List<RewardEntry> getRewards() {
        return rewards;
    }

    /** The server's currency item id ("minecraft:emerald" by default). */
    public String getCurrencyItemId() {
        return currencyItemId;
    }
}
