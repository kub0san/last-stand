package dev.laststand.setup;

import java.util.List;

/** Outcome of one setup run: human-readable report lines plus overall success. */
public record SetupReport(List<String> lines, boolean ok, String error) {
    public SetupReport {
        lines = List.copyOf(lines);
    }

    public static SetupReport ok(List<String> lines) { return new SetupReport(lines, true, null); }

    public static SetupReport failed(List<String> lines, String error) { return new SetupReport(lines, false, error); }
}
