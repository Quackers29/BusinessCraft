package com.quackers29.businesscraft.contract;

import com.quackers29.businesscraft.config.ContractConfig;
import com.quackers29.businesscraft.data.codec.MarketCodec;
import com.quackers29.businesscraft.economy.GlobalMarket;
import com.quackers29.businesscraft.testutil.McBootstrap;
import com.quackers29.businesscraft.testutil.ProductionTestEnv;
import com.quackers29.businesscraft.testutil.RegistryFields;
import com.quackers29.businesscraft.testutil.WalkCampaign;
import com.quackers29.businesscraft.util.GameClock;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.LongSupplier;

@TestMethodOrder(MethodOrderer.MethodName.class)
class ContractWalkTest {
    private final WalkCampaign campaign = new WalkCampaign("contracts", ContractWalk::new);
    private final ContractConfig config = ContractConfig.get();
    private final LongSupplier clock = RegistryFields.get(GameClock.class, "source");
    private final CompoundTag market = new CompoundTag();
    private Runnable marketCallback;
    private ProductionTestEnv env;

    @BeforeAll
    static void boot() {
        McBootstrap.init();
    }

    @BeforeEach
    void setup(@TempDir Path root) throws IOException, ReflectiveOperationException {
        var callback = GlobalMarket.class.getDeclaredField("dirtyCallback");
        callback.setAccessible(true);
        marketCallback = (Runnable) callback.get(GlobalMarket.get());
        MarketCodec.write(GlobalMarket.get(), market);
        GameClock.set(() -> ContractWalk.NOW);
        ContractConfig.use(new ContractConfig());
        ContractConfig.get().courierBlocksPerEmerald = 10;
        env = ProductionTestEnv.install(root);
        env.writeCsv("items.csv", "item_id,display_name,mc_item_id,equivalents,base_price\n"
                + "iron,Iron,minecraft:iron_ingot,,1\nmoney,Money,minecraft:emerald,,1\n");
        env.loadBundledItems();
    }

    @AfterEach
    void close() {
        env.close();
        ContractConfig.use(config);
        GameClock.set(clock);
        MarketCodec.read(GlobalMarket.get(), market);
        GlobalMarket.get().setDirtyCallback(marketCallback);
    }

    @Test
    void campaign() throws IOException {
        campaign.run(List.of("OPEN.expire.SOLD", "COURIER.drop.PAID", "COURIER.expire.MAIL",
                "MAIL.expire.DONE", "COURIER.reload.COURIER", "PAID.reload.PAID"));
    }

    @Test
    void regressions() throws IOException {
        for (String trace : List.of(
                "assign list:4 list:5 cancel cancel",
                "list:13 b:32 a:39 withdrawA",
                "list:12 a:7 reload b:20 withdrawB expire",
                "list:20 b:10 a:21 expire assign drop:3 reload expire drop:17 expire drop:1 clear",
                "list:10 a:11 expire assign drop:5 drop:99 reload tick drop:1 clear",
                "list:10 a:11 b:6 expire assign drop:3 reload clear drop:9",
                "list:10 a:11 a:19 b:12 reload cancel cancel tick")) {
            campaign.verify("example", campaign.replay(trace));
        }
    }
}
