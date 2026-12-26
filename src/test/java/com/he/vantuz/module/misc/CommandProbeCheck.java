package com.he.vantuz.module.misc;

import static com.he.vantuz.module.misc.CommandProbe.Verdict.ABSENT;
import static com.he.vantuz.module.misc.CommandProbe.Verdict.PRESENT;
import static com.he.vantuz.module.misc.CommandProbe.Verdict.UNKNOWN;

public final class CommandProbeCheck {
    public static void main(String[] args) {
        String control = "vantuzprobe1234";

        // The server answers every unknown command the same way.
        assert CommandProbe.classify("Такой команды нет", control,
                "Такой команды нет", "grim") == ABSENT : "identical unknown-command reply is ABSENT";

        // Custom "unknown" text on the control, Brigadier's error on a registered command.
        assert CommandProbe.classify("Такой команды нет", control,
                "Неизвестная или неполная команда", "grim") == PRESENT
                : "registered command with no permission/usage is PRESENT";

        // Vanilla: the only difference is the echoed command name.
        assert CommandProbe.classify(
                "Unknown or incomplete command\nvantuzprobe1234<--[HERE]", control,
                "Unknown or incomplete command\ngrim<--[HERE]", "grim") == ABSENT
                : "vanilla echo with a different command name is still ABSENT";
        assert CommandProbe.classify(
                "Unknown or incomplete command\nVANTUZPROBE1234<--[HERE]", control,
                "  unknown   or incomplete command\r\n/grim<--[here]  ", "grim") == ABSENT
                : "case and whitespace do not change ABSENT";

        assert CommandProbe.classify("Такой команды нет", control,
                "У вас нет прав на использование этой команды", "grim") == PRESENT
                : "no-permission reply is PRESENT";
        assert CommandProbe.classify("Unknown or incomplete command\nvantuzprobe1234<--[HERE]", control,
                "Unknown or incomplete command\ngrim help<--[HERE]", "grim") == PRESENT
                : "usage hint that differs from control is PRESENT";

        assert CommandProbe.classify("Такой команды нет", control, "", "grim") == UNKNOWN
                : "no reply is UNKNOWN";
        assert CommandProbe.classify("Такой команды нет", control, "   ", "grim") == UNKNOWN
                : "blank reply is UNKNOWN";
        assert CommandProbe.classify("", control, "Такой команды нет", "grim") == UNKNOWN
                : "silent control makes the probe inconclusive";
        assert CommandProbe.classify(null, control, null, "grim") == UNKNOWN
                : "missing replies are UNKNOWN";

        // A reply that is only the command name is not "no reply".
        assert CommandProbe.classify("Такой команды нет", control, "grim", "grim") == PRESENT
                : "name-only reply differs from control";

        // Stripping is whole-word: "grim" must not be cut out of "grimac".
        assert CommandProbe.withoutCommand("GrimAC blocked this", "grim").equals("grimac blocked this")
                : "command name is stripped only as a standalone word";
        assert CommandProbe.normalize("  A\n\t B  ").equals("a b") : "normalization";
        assert CommandProbe.clip("abcdef", 3).equals("abc…") : "clip";
        assert CommandProbe.clip("a\nb", 200).equals("a\\nb") : "clip keeps replies on one line";

        for (String required : new String[]{"grim", "vulcan", "matrix", "intave", "polar", "verus",
                "ares", "anticheat"}) {
            assert CommandProbe.CANDIDATES.contains(required) : "candidate list contains " + required;
        }
        System.out.println("Command probe checks passed.");
    }
}
