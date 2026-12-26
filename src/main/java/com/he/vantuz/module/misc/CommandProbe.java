package com.he.vantuz.module.misc;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure text side of ServerProbe's active check: compares a candidate command's
 * server reply with the reply to a control (non-existent) command.
 *
 * <p>No Minecraft types live here, so the classifier can be checked from a
 * plain JavaExec task.
 */
public final class CommandProbe {
    /** Command names tried in the active probe, in order. */
    public static final List<String> CANDIDATES = List.of(
            "grim", "vulcan", "matrix", "spartan", "karhu", "verus", "intave", "polar",
            "themis", "sentinel", "reflex", "horizon", "aac", "ncp", "negativity",
            "ares", "anticheat");

    public enum Verdict { PRESENT, ABSENT, UNKNOWN }

    private CommandProbe() {
    }

    /** Lower-case, collapse whitespace. A missing or blank reply stays empty. */
    public static String normalize(String reply) {
        if (reply == null) {
            return "";
        }
        return reply.replace('\u00a0', ' ').toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ").trim();
    }

    /**
     * Normalized reply with standalone occurrences of the command name removed, so
     * "Unknown or incomplete command grim&lt;--[HERE]" and the same text for the
     * control command compare equal.
     */
    public static String withoutCommand(String reply, String command) {
        String text = normalize(reply);
        if (command == null || command.isBlank()) {
            return text;
        }
        String name = command.toLowerCase(Locale.ROOT).trim();
        text = text.replaceAll("(?<![a-z0-9_])/?" + Pattern.quote(name) + "(?![a-z0-9_])", " ");
        return text.replaceAll("\\s+", " ").trim();
    }

    /**
     * PRESENT when the candidate reply differs from the control reply, ABSENT when
     * it is the same server "unknown command" text, UNKNOWN when either side is
     * silent. UNKNOWN on a silent control means the probe cannot tell absence from
     * silence.
     */
    public static Verdict classify(String controlReply, String controlCommand,
                                   String candidateReply, String candidateCommand) {
        if (normalize(candidateReply).isEmpty() || normalize(controlReply).isEmpty()) {
            return Verdict.UNKNOWN;
        }
        String control = withoutCommand(controlReply, controlCommand);
        String candidate = withoutCommand(candidateReply, candidateCommand);
        return candidate.equals(control) ? Verdict.ABSENT : Verdict.PRESENT;
    }

    /** Single-line reply clipped for chat and probe.txt. */
    public static String clip(String reply, int limit) {
        String text = reply == null ? "" : reply.replace("\r", "").replace("\n", "\\n").trim();
        if (text.length() <= limit) {
            return text;
        }
        return text.substring(0, limit) + "…";
    }
}
