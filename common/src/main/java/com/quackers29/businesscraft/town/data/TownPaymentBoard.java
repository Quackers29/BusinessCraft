package com.quackers29.businesscraft.town.data;

import com.quackers29.businesscraft.config.EconomyConfig;
import com.quackers29.businesscraft.mc.McIds;
import com.quackers29.businesscraft.core.ResourceId;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.quackers29.businesscraft.debug.DebugConfig;
import com.quackers29.businesscraft.api.PlatformAccess;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Manages the payment board system for a town, replacing the simple communal storage
 * with a structured reward system that tracks sources, timestamps, and claim status.
 */
public class TownPaymentBoard {
    private static final Logger LOGGER = LoggerFactory.getLogger(TownPaymentBoard.class);
    
    private final List<RewardEntry> rewards = new ArrayList<>();
    private final SlotBasedStorage bufferStorage = new SlotBasedStorage(18); // 2x9 buffer storage (18 slots)
    
    // Configuration
    private static final long DAY_MILLIS = 24L * 60 * 60 * 1000L;
    
    /**
     * Add a new reward to the payment board
     */
    public UUID addReward(RewardSource source, List<ItemStack> rewardItems, String eligibility) {
        if (rewardItems == null || rewardItems.isEmpty()) {
            LOGGER.warn("Attempted to add empty reward to payment board");
            return null;
        }
        
        RewardEntry entry = new RewardEntry(source, rewardItems, eligibility);
        entry.setExpirationTime(System.currentTimeMillis() + EconomyConfig.get().paymentRewardExpiryDays * DAY_MILLIS);
        
        rewards.add(entry);
        
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, 
            "Added reward to payment board: {} from {} with {} items", 
            entry.getId(), source.getDisplayName(), rewardItems.size());
        
        // Clean up old rewards if we have too many
        if (rewards.size() > EconomyConfig.get().paymentBoardMaxRewards) {
            cleanupExpiredRewards();
            while (rewards.size() > EconomyConfig.get().paymentBoardMaxRewards) {
                // Oldest claimed or expired entry first; unclaimed rewards only when nothing else is left
                RewardEntry removed = Collections.min(rewards, Comparator
                        .comparing((RewardEntry r) -> r.getStatus() == ClaimStatus.UNCLAIMED)
                        .thenComparingLong(RewardEntry::getTimestamp));
                rewards.remove(removed);
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, 
                    "Removed old reward due to size limit: {}", removed.getId());
            }
        }
        
        return entry.getId();
    }
    
    /**
     * Get all unclaimed rewards
     */
    public List<RewardEntry> getUnclaimedRewards() {
        cleanupExpiredRewards();
        return rewards.stream()
                .filter(entry -> entry.getStatus() == ClaimStatus.UNCLAIMED && !entry.isExpired())
                .sorted(Comparator.comparing(RewardEntry::getTimestamp).reversed())
                .collect(Collectors.toList());
    }
    
    /**
     * Get all rewards (for display purposes)
     */
    public List<RewardEntry> getAllRewards() {
        return rewards.stream()
                .sorted(Comparator.comparing(RewardEntry::getTimestamp).reversed())
                .collect(Collectors.toList());
    }
    
    /**
     * Get rewards by source type
     */
    public List<RewardEntry> getRewardsBySource(RewardSource source) {
        return rewards.stream()
                .filter(entry -> entry.getSource() == source)
                .sorted(Comparator.comparing(RewardEntry::getTimestamp).reversed())
                .collect(Collectors.toList());
    }
    
    /**
     * Claim a reward by ID, attempting to place items in player inventory first,
     * then in buffer storage if inventory is full
     */
    public ClaimResult claimReward(UUID rewardId, String claimerEligibility, boolean toBuffer) {
        RewardEntry entry = findRewardById(rewardId);
        if (entry == null) {
            return new ClaimResult(false, "Reward not found");
        }
        
        if (!entry.canBeClaimed(claimerEligibility)) {
            String reason = entry.getStatus() == ClaimStatus.CLAIMED ? "already claimed" :
                           entry.getStatus() == ClaimStatus.EXPIRED ? "expired" :
                           entry.isExpired() ? "expired" : "not eligible";
            return new ClaimResult(false, "Reward cannot be claimed: " + reason);
        }
        
        if (toBuffer) {
            // Claim directly to buffer
            boolean success = addToBufferStorage(entry.getRewards());
            if (success) {
                entry.setStatus(ClaimStatus.CLAIMED);
                DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, 
                    "Claimed reward {} to buffer storage", rewardId);
                return new ClaimResult(true, "Claimed to buffer storage", entry.getRewards());
            } else {
                return new ClaimResult(false, "Buffer storage is full");
            }
        } else {
            // For claiming to inventory, we'll return the items and let the caller handle inventory placement
            entry.setStatus(ClaimStatus.CLAIMED);
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, 
                "Claimed reward {} to inventory", rewardId);
            return new ClaimResult(true, "Claimed to inventory", entry.getRewards());
        }
    }
    
    /**
     * Add items to buffer storage (2x9 grid).
     * Transactional (T-012 fix): either every stack fits entirely and is committed,
     * or the buffer is left untouched and false is returned. Prevents partial-add
     * leaks (dupe vector) and silent loss of excess counts.
     */
    private boolean addToBufferStorage(List<ItemStack> items) {
        SlotBasedStorage staged = bufferStorage.copy();
        for (ItemStack stack : items) {
            if (!staged.addItemFully(stack)) {
                return false;
            }
        }

        bufferStorage.copyFrom(staged);
        return true;
    }
    
    /**
     * Get buffer storage items (legacy compatibility method)
     * Converts SlotBasedStorage to Map format for existing code
     */
    public Map<ResourceId, Long> getBufferStorage() {
        Map<ResourceId, Long> itemMap = new HashMap<>();
        for (int i = 0; i < bufferStorage.getSlotCount(); i++) {
            ItemStack stack = bufferStorage.getSlot(i);
            if (!stack.isEmpty()) {
                itemMap.merge(McIds.id(stack.getItem()), (long) stack.getCount(), Long::sum);
            }
        }
        return Collections.unmodifiableMap(itemMap);
    }

    /**
     * Get buffer storage as SlotBasedStorage (new method)
     */
    public SlotBasedStorage getBufferStorageSlots() {
        return bufferStorage;
    }

    /**
     * Add items to buffer storage directly (legacy compatibility).
     * Transactional (T-012 fix): either the full count is added or the buffer is
     * left untouched and false is returned — callers rely on the boolean to know
     * whether the items were stored (e.g. communal storage, inventory overflow).
     * Note: Individual ItemStack counts are still limited to int (MC API constraint).
     */
    public boolean addToBuffer(ResourceId item, long count) {
        if (count <= 0) return true;

        // ItemStack counts are limited to int, so we add in chunks if needed
        SlotBasedStorage staged = bufferStorage.copy();
        long remaining = count;
        while (remaining > 0) {
            int chunkSize = (int) Math.min(remaining, Integer.MAX_VALUE);
            ItemStack stackToAdd = McIds.stack(item, chunkSize);
            if (stackToAdd.isEmpty()) {
                return false;
            }
            if (!staged.addItemFully(stackToAdd)) {
                return false;
            }
            remaining -= chunkSize;
        }

        bufferStorage.copyFrom(staged);
        return true;
    }

    /**
     * Adds a full stack (tags, enchantments and damage preserved) to buffer storage.
     * Transactional: either the whole stack fits or the buffer is left untouched.
     */
    public boolean addStackToBuffer(ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        SlotBasedStorage staged = bufferStorage.copy();
        if (!staged.addItemFully(stack)) {
            return false;
        }
        bufferStorage.copyFrom(staged);
        return true;
    }

    /**
     * Remove items from buffer storage (legacy compatibility).
     * Atomic: the available count is checked first, so a failed removal never
     * destroys part of the buffer.
     */
    public boolean removeFromBuffer(ResourceId item, long count) {
        if (count <= 0) return true;

        long available = bufferStorage.getPlainCount(item);
        if (available < count) {
            return false;
        }

        // Remove in chunks if needed
        long remaining = count;
        while (remaining > 0) {
            int chunkSize = (int) Math.min(remaining, Integer.MAX_VALUE);
            ItemStack removed = bufferStorage.removeItem(item, chunkSize);
            remaining -= removed.getCount();
            if (removed.getCount() < chunkSize) {
                break; // Unreachable after the pre-check; guards against an endless loop
            }
        }
        return remaining == 0;
    }
    
    /**
     * Clean up expired and old rewards
     */
    public void cleanupExpiredRewards() {
        int removedCount = 0;
        Iterator<RewardEntry> iterator = rewards.iterator();
        while (iterator.hasNext()) {
            RewardEntry entry = iterator.next();
            if (entry.isExpired() && entry.getStatus() != ClaimStatus.CLAIMED) {
                entry.setStatus(ClaimStatus.EXPIRED);
            }
            
            // Remove very old expired rewards (older than payment.expiredPurgeDays)
            long purgeBefore = System.currentTimeMillis() - EconomyConfig.get().paymentExpiredPurgeDays * DAY_MILLIS;
            if (entry.getTimestamp() < purgeBefore && entry.getStatus() == ClaimStatus.EXPIRED) {
                iterator.remove();
                removedCount++;
            }
        }
        
        if (removedCount > 0) {
            DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, 
                "Cleaned up {} old expired rewards", removedCount);
        }
    }
    
    /**
     * Find a reward by ID
     */
    private RewardEntry findRewardById(UUID rewardId) {
        return rewards.stream()
                .filter(entry -> entry.getId().equals(rewardId))
                .findFirst()
                .orElse(null);
    }
    
    /**
     * Get a reward by ID (public method for metadata access)
     */
    public Optional<RewardEntry> getRewardById(UUID rewardId) {
        return rewards.stream()
                .filter(entry -> entry.getId().equals(rewardId))
                .findFirst();
    }
    
    /**
     * Get statistics about the payment board
     */
    public PaymentBoardStats getStats() {
        cleanupExpiredRewards();
        
        long unclaimed = rewards.stream().filter(r -> r.getStatus() == ClaimStatus.UNCLAIMED).count();
        long claimed = rewards.stream().filter(r -> r.getStatus() == ClaimStatus.CLAIMED).count();
        long expired = rewards.stream().filter(r -> r.getStatus() == ClaimStatus.EXPIRED).count();
        
        return new PaymentBoardStats(unclaimed, claimed, expired, rewards.size());
    }
    
    /**
     * Serialize to NBT
     */
    public CompoundTag toNBT() {
        CompoundTag tag = new CompoundTag();
        
        // Save rewards
        ListTag rewardsList = new ListTag();
        for (RewardEntry entry : rewards) {
            rewardsList.add(entry.toNBT());
        }
        tag.put("rewards", rewardsList);
        
        // Save buffer storage using SlotBasedStorage NBT serialization
        tag.put("bufferStorage", bufferStorage.toNBT());
        
        return tag;
    }
    
    /**
     * Deserialize from NBT
     */
    public void fromNBT(CompoundTag tag) {
        rewards.clear();
        bufferStorage.clear();
        
        // Load rewards
        if (tag.contains("rewards")) {
            ListTag rewardsList = tag.getList("rewards", 10); // 10 = CompoundTag
            for (int i = 0; i < rewardsList.size(); i++) {
                RewardEntry entry = RewardEntry.fromNBT(rewardsList.getCompound(i));
                if (entry != null) {
                    rewards.add(entry);
                }
            }
        }
        
        // Load buffer storage
        if (tag.contains("bufferStorage")) {
            CompoundTag bufferTag = tag.getCompound("bufferStorage");
            
            // Load slot-based buffer storage
            bufferStorage.fromNBT(bufferTag);
        }
        
        DebugConfig.debug(LOGGER, DebugConfig.TOWN_DATA_SYSTEMS, 
            "Loaded payment board with {} rewards and buffer storage", 
            rewards.size());
    }
    
    
    /**
     * Result of a claim operation
     */
    public static class ClaimResult {
        private final boolean success;
        private final String message;
        private final List<ItemStack> claimedItems;
        
        public ClaimResult(boolean success, String message) {
            this(success, message, Collections.emptyList());
        }
        
        public ClaimResult(boolean success, String message, List<ItemStack> claimedItems) {
            this.success = success;
            this.message = message;
            this.claimedItems = claimedItems != null ? new ArrayList<>(claimedItems) : Collections.emptyList();
        }
        
        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public List<ItemStack> getClaimedItems() { return Collections.unmodifiableList(claimedItems); }
    }
    
    /**
     * Statistics about the payment board
     */
    public static class PaymentBoardStats {
        private final long unclaimedCount;
        private final long claimedCount;
        private final long expiredCount;
        private final long totalCount;
        
        public PaymentBoardStats(long unclaimedCount, long claimedCount, long expiredCount, long totalCount) {
            this.unclaimedCount = unclaimedCount;
            this.claimedCount = claimedCount;
            this.expiredCount = expiredCount;
            this.totalCount = totalCount;
        }
        
        public long getUnclaimedCount() { return unclaimedCount; }
        public long getClaimedCount() { return claimedCount; }
        public long getExpiredCount() { return expiredCount; }
        public long getTotalCount() { return totalCount; }
    }
}
