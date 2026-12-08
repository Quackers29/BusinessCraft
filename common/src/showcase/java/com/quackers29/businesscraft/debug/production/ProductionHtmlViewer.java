package com.quackers29.businesscraft.debug.production;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Writes {@code production-viewer-*.html}: one self-contained page (no network, no build step) with the run's
 * data embedded as JSON and the viewer's CSS and JS modules inlined from {@code /production-viewer/}.
 */
public final class ProductionHtmlViewer {
    static final String RESOURCE_DIR = "/production-viewer/";
    /** Inlined in this order: each module adds itself to the global {@code BCV} namespace. */
    static final List<String> MODULES = List.of("modules/format.js", "modules/data.js", "modules/time-axis.js",
            "modules/store.js", "modules/chart-canvas.js", "modules/controls.js", "modules/panels.js",
            "modules/compare.js", "modules/hash.js", "app.js");
    static final String DATA_ELEMENT_ID = "sim-data";

    private ProductionHtmlViewer() {
    }

    static void write(Path html, ProductionReport.Analysis analysis) throws IOException {
        Files.writeString(html, page(ProductionViewerData.json(analysis), title(analysis)), StandardCharsets.UTF_8);
    }

    /**
     * Writes the viewer for an existing event log beside it ({@code production-events-X.csv} gives
     * {@code production-viewer-X.html}) and returns its path. Run metrics the simulation measured itself
     * (wall time, board size) are not in the log and are left out.
     */
    public static Path writeFor(Path events) throws IOException {
        String name = events.getFileName().toString();
        String base = name.startsWith("production-events-") && name.endsWith(".csv")
                ? name.substring("production-events-".length(), name.length() - ".csv".length())
                : name.replaceAll("\\.csv$", "");
        Path html = events.resolveSibling("production-viewer-" + base + ".html");
        write(html, ProductionReport.analyse(events, List.of(), Map.of()));
        return html;
    }

    static String page(String json, String title) throws IOException {
        StringBuilder js = new StringBuilder();
        for (String module : MODULES) {
            js.append("// ---- ").append(module).append('\n').append(resource(module)).append('\n');
        }
        return resource("viewer.html")
                .replace("{{TITLE}}", escapeHtml(title))
                .replace("/*{{CSS}}*/", resource("viewer.css"))
                .replace("{{DATA}}", json.replace("</", "<\\/"))
                .replace("/*{{JS}}*/", js.toString().replace("</script", "<\\/script"));
    }

    private static String title(ProductionReport.Analysis analysis) {
        ProductionReport.Model model = analysis.model();
        String profile = model.run.getOrDefault("profile", "");
        return "BusinessCraft production" + (profile.isEmpty() ? "" : " · " + profile) + " · "
                + Detail.number(Math.round(model.hours(model.lastTick) * 10.0) / 10.0) + " h";
    }

    static String resource(String name) throws IOException {
        try (InputStream in = ProductionHtmlViewer.class.getResourceAsStream(RESOURCE_DIR + name)) {
            if (in == null) {
                throw new IOException("viewer resource missing: " + RESOURCE_DIR + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
