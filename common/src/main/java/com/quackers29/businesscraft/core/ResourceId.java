package com.quackers29.businesscraft.core;

import java.util.Objects;

/**
 * A namespaced identifier such as {@code minecraft:oak_log}, with the same syntax as a Minecraft
 * resource location but no Minecraft dependency. Domain code names items with it.
 * <p>
 * Ledger ids (items.csv {@code item_id}, e.g. {@code wood}) stay plain strings; only an item no
 * resource covers is stored under the string form of its {@code ResourceId}.
 */
public record ResourceId(String namespace, String path) implements Comparable<ResourceId> {
    public static final String DEFAULT_NAMESPACE = "minecraft";
    public static final ResourceId AIR = new ResourceId(DEFAULT_NAMESPACE, "air");
    public static final ResourceId EMERALD = new ResourceId(DEFAULT_NAMESPACE, "emerald");

    public ResourceId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        if (!isValid(namespace, false) || !isValid(path, true)) {
            throw new IllegalArgumentException("Invalid resource id: " + namespace + ":" + path);
        }
    }

    /**
     * Parses {@code namespace:path}; without a namespace, {@code minecraft} is assumed.
     *
     * @throws IllegalArgumentException if the text is not a valid id
     */
    public static ResourceId parse(String text) {
        Objects.requireNonNull(text, "text");
        int colon = text.indexOf(':');
        String namespace = colon > 0 ? text.substring(0, colon) : DEFAULT_NAMESPACE;
        return new ResourceId(namespace, text.substring(colon + 1));
    }

    /** {@link #parse}, returning null instead of throwing. */
    public static ResourceId tryParse(String text) {
        if (text == null) {
            return null;
        }
        try {
            return parse(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isValid(String part, boolean path) {
        if (part.isEmpty()) {
            return false;
        }
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            boolean ok = c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.'
                    || path && c == '/';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** Orders by path, then namespace. */
    @Override
    public int compareTo(ResourceId other) {
        int byPath = path.compareTo(other.path);
        return byPath != 0 ? byPath : namespace.compareTo(other.namespace);
    }

    @Override
    public String toString() {
        return namespace + ":" + path;
    }
}
