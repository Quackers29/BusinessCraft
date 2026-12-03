package com.quackers29.businesscraft.config;

/** World outlines and optional Jade tooltips. */
public final class VisualizationConfig implements ConfigDomain {
    private static volatile VisualizationConfig current = new VisualizationConfig();

    /** The settings in force. */
    public static VisualizationConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(VisualizationConfig config) {
        current = config;
    }

    public int durationTicks = 600;
    public int platformRenderDistance = 128;
    public int boundaryRenderDistance = 256;
    public boolean jadePlatformInterfaceTooltip = true;
    public boolean jadeTownInterfaceTooltip = true;
    public boolean jadeTouristTooltip = true;

    @Override
    public void read(ConfigReader in) {
        durationTicks = in.positiveInt("visualization.durationTicks", durationTicks);
        platformRenderDistance = in.positiveInt("visualization.platformRenderDistance", platformRenderDistance);
        boundaryRenderDistance = in.positiveInt("visualization.boundaryRenderDistance", boundaryRenderDistance);
        jadePlatformInterfaceTooltip = in.bool("jade.platformInterface", jadePlatformInterfaceTooltip);
        jadeTownInterfaceTooltip = in.bool("jade.townInterface", jadeTownInterfaceTooltip);
        jadeTouristTooltip = in.bool("jade.tourist", jadeTouristTooltip);
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("visualization.durationTicks", durationTicks,
                " Ticks a platform path or town boundary outline stays on screen.");
        out.set("visualization.platformRenderDistance", platformRenderDistance,
                " Platform paths are drawn within this many blocks.");
        out.set("visualization.boundaryRenderDistance", boundaryRenderDistance,
                " Town boundary outlines are drawn within this many blocks.");
        out.set("jade.platformInterface", jadePlatformInterfaceTooltip,
                " Show Platform Interface block tooltips when Jade is installed");
        out.set("jade.townInterface", jadeTownInterfaceTooltip,
                " Show Town Centre block tooltips when Jade is installed");
        out.set("jade.tourist", jadeTouristTooltip,
                " Show tourist entity tooltips when Jade is installed");
    }
}
