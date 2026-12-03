package com.quackers29.businesscraft.config;

import java.util.List;
import java.util.concurrent.Executor;

/** All the domain holders together, in the order their sections are saved. */
public final class DomainConfigs {

    private static final Executor DIRECT = Runnable::run;
    /** Where hot reloads run: the server thread while a world is loaded, so a tick never sees a half-applied reload. */
    private static volatile Executor reloadExecutor = DIRECT;

    public static void setReloadExecutor(Executor executor) {
        reloadExecutor = executor == null ? DIRECT : executor;
    }

    static Executor reloadExecutor() {
        return reloadExecutor;
    }

    private DomainConfigs() {
    }

    /** The settings in force. */
    static List<ConfigDomain> current() {
        return List.of(GeneralConfig.get(), PlatformConfig.get(), TouristConfig.get(), EconomyConfig.get(),
                ContractConfig.get(), ProductionConfig.get(), ResearchConfig.get(), NetworkConfig.get(),
                VisualizationConfig.get());
    }

    /** Reads every domain into fresh holders and publishes them only once all have been read. */
    public static void load(ConfigReader in) {
        GeneralConfig general = read(new GeneralConfig(), in);
        PlatformConfig platform = read(new PlatformConfig(), in);
        TouristConfig tourist = read(new TouristConfig(), in);
        EconomyConfig economy = read(new EconomyConfig(), in);
        ContractConfig contract = read(new ContractConfig(), in);
        ProductionConfig production = read(new ProductionConfig(), in);
        ResearchConfig research = read(new ResearchConfig(), in);
        NetworkConfig network = read(new NetworkConfig(), in);
        VisualizationConfig visualization = read(new VisualizationConfig(), in);

        GeneralConfig.use(general);
        PlatformConfig.use(platform);
        TouristConfig.use(tourist);
        EconomyConfig.use(economy);
        ContractConfig.use(contract);
        ProductionConfig.use(production);
        ResearchConfig.use(research);
        NetworkConfig.use(network);
        VisualizationConfig.use(visualization);
    }

    public static void save(ConfigWriter out) {
        current().forEach(domain -> domain.write(out));
    }

    /** Replaces every holder with its defaults. */
    public static void reset() {
        GeneralConfig.use(new GeneralConfig());
        PlatformConfig.use(new PlatformConfig());
        TouristConfig.use(new TouristConfig());
        EconomyConfig.use(new EconomyConfig());
        ContractConfig.use(new ContractConfig());
        ProductionConfig.use(new ProductionConfig());
        ResearchConfig.use(new ResearchConfig());
        NetworkConfig.use(new NetworkConfig());
        VisualizationConfig.use(new VisualizationConfig());
    }

    private static <T extends ConfigDomain> T read(T domain, ConfigReader in) {
        domain.read(in);
        return domain;
    }
}
