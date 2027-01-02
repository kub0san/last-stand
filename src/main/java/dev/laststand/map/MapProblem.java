package dev.laststand.map;

import dev.laststand.core.BlockPos;

/**
 * One map-definition validation finding. Structured so commands, the studio problem list
 * and in-world markers can render the same result.
 *
 * @param severity whether the finding blocks saving (ERROR) or is informational (WARNING)
 * @param path     YAML path the finding refers to, when known (may be null)
 * @param at       in-world coordinate the finding refers to, when known (enables click-to-teleport/markers)
 * @param message  admin-facing description
 */
public record MapProblem(Severity severity, String path, BlockPos at, String message) {

    public enum Severity { ERROR, WARNING }

    public static MapProblem error(String path, BlockPos at, String message) {
        return new MapProblem(Severity.ERROR, path, at, message);
    }

    public static MapProblem warning(String path, BlockPos at, String message) {
        return new MapProblem(Severity.WARNING, path, at, message);
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }
}
