package com.quackers29.businesscraft.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every problem found in the config files ({@code businesscraft.toml} and the CSVs) during one load. {@link ConfigLoader}
 * starts a new report before each registry reload; the loaders and {@link ConfigValidator} add to
 * it. Each issue is also logged once.
 * <p>
 * An {@link Severity#ERROR} means part of the config was skipped or cannot work. A
 * {@link Severity#WARNING} means the config loaded, with a fallback or a likely mistake.
 */
public final class ValidationReport {
    private static final Logger LOGGER = LoggerFactory.getLogger(ValidationReport.class);

    private static volatile ValidationReport current = new ValidationReport();

    public enum Severity {
        ERROR, WARNING
    }

    /**
     * @param line  1-based line number, or 0 when the issue is not tied to a line
     * @param entry recipe, node, kit or resource id, or null
     */
    public record Issue(Severity severity, String file, int line, String entry, String message) {
        /** {@code file line N: message}, {@code file [entry]: message} or {@code file: message}. */
        public String describe() {
            String where = file;
            if (line > 0) {
                where += " line " + line;
            }
            if (entry != null) {
                where += " [" + entry + "]";
            }
            return where + ": " + message;
        }
    }

    private final List<Issue> issues = Collections.synchronizedList(new ArrayList<>());

    /** The report of the latest load. */
    public static ValidationReport current() {
        return current;
    }

    /** Starts an empty report for a new load and returns it. */
    public static ValidationReport reset() {
        ValidationReport report = new ValidationReport();
        current = report;
        return report;
    }

    public void error(String file, String message) {
        add(new Issue(Severity.ERROR, file, 0, null, message));
    }

    public void error(String file, int line, String message) {
        add(new Issue(Severity.ERROR, file, line, null, message));
    }

    public void error(String file, String entry, String message) {
        add(new Issue(Severity.ERROR, file, 0, entry, message));
    }

    public void warning(String file, String message) {
        add(new Issue(Severity.WARNING, file, 0, null, message));
    }

    public void warning(String file, int line, String message) {
        add(new Issue(Severity.WARNING, file, line, null, message));
    }

    public void warning(String file, String entry, String message) {
        add(new Issue(Severity.WARNING, file, 0, entry, message));
    }

    private void add(Issue issue) {
        issues.add(issue);
        if (issue.severity() == Severity.ERROR) {
            LOGGER.error("Config error: {}", issue.describe());
        } else {
            LOGGER.warn("Config warning: {}", issue.describe());
        }
    }

    public List<Issue> issues() {
        synchronized (issues) {
            return List.copyOf(issues);
        }
    }

    public List<Issue> errors() {
        return issues().stream().filter(i -> i.severity() == Severity.ERROR).toList();
    }

    public List<Issue> warnings() {
        return issues().stream().filter(i -> i.severity() == Severity.WARNING).toList();
    }

    public boolean isClean() {
        return issues.isEmpty();
    }

    /** {@link Issue#describe()} of every issue, in the order found. */
    public List<String> lines() {
        return issues().stream().map(Issue::describe).toList();
    }

    public String summary() {
        return errors().size() + " error(s), " + warnings().size() + " warning(s)";
    }
}
