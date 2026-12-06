package com.quackers29.businesscraft.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shared helpers for the editable CSV config files ({@code items.csv}, {@code productions.csv},
 * {@code upgrades.csv}, {@code biomes.csv}, {@code kits.csv}, {@code tourist_trades.csv}): installing the bundled copy on a fresh install and
 * splitting rows with the same rules everywhere.
 */
public final class CsvConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(CsvConfig.class);

    /** Every editable CSV file. Each one is watched for hot-reload. */
    public static final List<String> FILE_NAMES = List.of(
            "items.csv", "productions.csv", "needs.csv", "upgrades.csv", "biomes.csv", "kits.csv",
            "tourist_trades.csv");

    /** Classpath folder holding the bundled default config files. */
    public static final String BUNDLED_CONFIG_DIR = "/assets/businesscraft/config/";

    /** A data row that starts with a {@code #namespace:tag} first column, which is not a comment. */
    private static final Pattern TAG_ROW = Pattern.compile("^#[a-z0-9_.-]+:[a-z0-9_./-]+[;,].*");

    private CsvConfig() {
    }

    /** One data row: the 1-based line number in the file plus its trimmed, unquoted columns. */
    public record Row(int lineNumber, String[] columns) {
    }

    /**
     * Makes sure {@code <configDir>/businesscraft/<fileName>} exists by copying the bundled
     * default from the jar when missing. Existing files are never overwritten.
     *
     * @return the config file (it may still not exist if the bundled copy is missing or unwritable)
     */
    public static File ensureInstalled(Path configDir, String fileName) {
        File target = configDir.resolve("businesscraft").resolve(fileName).toFile();
        if (target.exists()) {
            return target;
        }
        try (InputStream in = CsvConfig.class.getResourceAsStream(BUNDLED_CONFIG_DIR + fileName)) {
            if (in == null) {
                LOGGER.error("Bundled default {} is missing from the jar; cannot install it", fileName);
                return target;
            }
            Files.createDirectories(target.toPath().getParent());
            Files.copy(in, target.toPath());
            LOGGER.info("Installed default {}", target);
        } catch (IOException e) {
            LOGGER.error("Failed to install default {}", fileName, e);
        }
        return target;
    }

    /**
     * Quote-aware comma split. Commas inside double quotes do not split, trailing empty columns
     * are kept, every column is trimmed and one pair of enclosing quotes is removed.
     */
    public static String[] splitLine(String line) {
        String[] raw = line.split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)", -1);
        for (int i = 0; i < raw.length; i++) {
            String col = raw[i].trim();
            if (col.length() >= 2 && col.startsWith("\"") && col.endsWith("\"")) {
                col = col.substring(1, col.length() - 1).trim();
            }
            raw[i] = col;
        }
        return raw;
    }

    /**
     * Reads all data rows: skips the header (first line), blank lines and {@code #} comment lines.
     * A line starting with a {@code #namespace:tag} column is a data row.
     */
    public static List<Row> readRows(File file) throws IOException {
        List<Row> rows = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1) {
                    continue;
                }
                String trimmed = line.trim();
                if (trimmed.isEmpty() || (trimmed.startsWith("#") && !TAG_ROW.matcher(trimmed).matches())) {
                    continue;
                }
                rows.add(new Row(lineNumber, splitLine(trimmed)));
            }
        }
        return rows;
    }

    /**
     * The typed loader behind every CSV config: installs the bundled file if missing, checks
     * that the header is the current one and returns the rows, each padded or trimmed to the
     * header's column count. Problems go to {@link ValidationReport#current()}. There is no
     * migration: a file with another header loads nothing until the owner deletes it.
     *
     * @param header          the exact expected header line
     * @param requiredColumns fewest columns a row may have; missing later columns read as empty
     */
    public static List<Row> readTable(Path configDir, String fileName, String header, int requiredColumns) {
        ValidationReport report = ValidationReport.current();
        File file = ensureInstalled(configDir, fileName);
        String[] expected = splitLine(header);
        try {
            String found;
            try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                found = reader.readLine();
            }
            if (found == null || !Arrays.equals(expected, withoutTrailingEmpty(splitLine(stripBom(found)), 0))) {
                report.error(fileName, "header does not match the current format (expected '" + header
                        + "'); nothing was loaded from it. Delete " + file.getAbsolutePath()
                        + " to regenerate the bundled default");
                return List.of();
            }
            List<Row> rows = new ArrayList<>();
            for (Row row : readRows(file)) {
                String[] columns = withoutTrailingEmpty(row.columns(), expected.length);
                if (row.columns().length < requiredColumns || columns.length > expected.length) {
                    String wanted = requiredColumns == expected.length ? String.valueOf(expected.length)
                            : requiredColumns + " to " + expected.length;
                    report.error(fileName, row.lineNumber(), "expected " + wanted + " columns, found "
                            + row.columns().length + "; row skipped");
                    continue;
                }
                String[] padded = Arrays.copyOf(columns, expected.length);
                for (int i = columns.length; i < padded.length; i++) {
                    padded[i] = "";
                }
                rows.add(new Row(row.lineNumber(), padded));
            }
            return rows;
        } catch (IOException e) {
            report.error(fileName, "could not be read: " + e);
            return List.of();
        }
    }

    private static String stripBom(String line) {
        return line.startsWith("\uFEFF") ? line.substring(1) : line;
    }

    /** Drops empty columns beyond {@code keep}, as spreadsheet editors like to append them. */
    private static String[] withoutTrailingEmpty(String[] columns, int keep) {
        int length = columns.length;
        while (length > keep && columns[length - 1].isEmpty()) {
            length--;
        }
        return length == columns.length ? columns : Arrays.copyOf(columns, length);
    }
}
