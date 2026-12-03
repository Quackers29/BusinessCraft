package com.quackers29.businesscraft.config;

/**
 * One domain's settings. Holders are plain Java: the file format lives behind {@link ConfigReader} and
 * {@link ConfigWriter}. A load fills a fresh holder (whose field initialisers are the defaults) and then
 * publishes it, so readers never see a half-applied reload.
 */
public interface ConfigDomain {

    /** Replaces each field with the file's value, keeping the current value where the file has none. */
    void read(ConfigReader in);

    void write(ConfigWriter out);
}
