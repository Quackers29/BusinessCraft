package com.quackers29.businesscraft.config;

import java.util.ArrayList;
import java.util.List;

/** Town founding, display and player-facing settings. */
public final class GeneralConfig implements ConfigDomain {
    private static volatile GeneralConfig current = new GeneralConfig();

    /** The settings in force. */
    public static GeneralConfig get() {
        return current;
    }

    /** Publishes a new set of settings. */
    public static void use(GeneralConfig config) {
        current = config;
    }

    public int defaultStartingPopulation = 5;
    /** Starting boundary radius (blocks) of every town; {@code border} upgrades add to it. */
    public int defaultBorderRadius = 10;
    public boolean craftableTownInterface = true;
    public String displayTimezone = "UTC";
    public boolean townBoundaryMessages = true;
    public int notificationRange = 64;
    /** Names drawn for new towns. */
    public List<String> townNames = new ArrayList<>();

    @Override
    public void read(ConfigReader in) {
        defaultStartingPopulation = in.integer("general.defaultStartingPopulation", defaultStartingPopulation);
        defaultBorderRadius = in.integer("general.defaultBorderRadius", defaultBorderRadius);
        craftableTownInterface = in.bool("general.craftableTownInterface", craftableTownInterface);
        displayTimezone = in.string("display.timezone", displayTimezone);
        townBoundaryMessages = in.bool("player.townBoundaryMessages", townBoundaryMessages);
        notificationRange = in.positiveInt("player.notificationRange", notificationRange);
        townNames = in.stringList("general.townNames", defaultTownNames());
    }

    @Override
    public void write(ConfigWriter out) {
        out.set("general.defaultStartingPopulation", defaultStartingPopulation,
                " Default starting population for new towns");
        out.set("general.defaultBorderRadius", defaultBorderRadius,
                " Starting boundary radius in blocks of every town; border upgrades add to it. A new town must be at least this plus the existing town's radius away.");
        out.set("general.craftableTownInterface", craftableTownInterface,
                " When false: the Town Centre crafting recipe is disabled and placed Town Centres are nearly indestructible in survival (creative players can still break them). The recipe follows a change after /reload or a restart.");
        out.set("display.timezone", displayTimezone,
                " Timezone for time display (UTC, SYSTEM, or timezone ID like America/New_York)");
        out.set("player.townBoundaryMessages", townBoundaryMessages,
                " Show town boundary entry/exit messages");
        out.set("player.notificationRange", notificationRange,
                " Players within this many blocks receive town and platform notifications.");
        out.set("general.townNames", townNames,
                " List of random town names for auto-naming");
    }

    static List<String> defaultTownNames() {
        return List.of("Riverside", "Hillcrest", "Meadowbrook", "Oakville", "Stonebridge",
                "Willowglen", "Sunnyvale", "Cedarwood", "Maplehaven", "Brookside",
                "Fairview", "Pinehurst", "Elmwood", "Greystone");
    }
}
