package com.quackers29.businesscraft.config;

/** Destination for settings being saved. */
public interface ConfigWriter {

    /** {@code value} is a boolean, number, string, list, or list of string-keyed maps (an array of tables). */
    void set(String key, Object value, String comment);
}
