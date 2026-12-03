package com.quackers29.businesscraft.command;

import com.quackers29.businesscraft.config.ValidationReport;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Prints a {@link ValidationReport} to whoever ran a config command. */
final class ConfigReportMessages {
    /** Most issues shown to a player, so a broken file cannot flood the chat. The console gets all. */
    static final int MAX_CHAT_ISSUES = 15;

    private ConfigReportMessages() {
    }

    /** Sends a summary line and then the issues, errors first. */
    static void send(CommandSourceStack source, ValidationReport report) {
        if (report.isClean()) {
            source.sendSuccess(() -> Component.literal("BusinessCraft config: no problems found.")
                    .withStyle(ChatFormatting.GREEN), false);
            return;
        }
        ChatFormatting colour = report.errors().isEmpty() ? ChatFormatting.YELLOW : ChatFormatting.RED;
        source.sendSuccess(() -> Component.literal("BusinessCraft config: " + report.summary() + ".")
                .withStyle(colour), false);

        List<ValidationReport.Issue> issues = new ArrayList<>(report.errors());
        issues.addAll(report.warnings());
        int shown = source.getEntity() == null ? issues.size() : Math.min(issues.size(), MAX_CHAT_ISSUES);
        for (ValidationReport.Issue issue : issues.subList(0, shown)) {
            boolean error = issue.severity() == ValidationReport.Severity.ERROR;
            Component line = Component.literal((error ? "[error] " : "[warning] ") + issue.describe())
                    .withStyle(error ? ChatFormatting.RED : ChatFormatting.YELLOW);
            source.sendSuccess(() -> line, false);
        }
        if (shown < issues.size()) {
            int hidden = issues.size() - shown;
            source.sendSuccess(() -> Component.literal("... and " + hidden + " more; see the server log."), false);
        }
    }
}
