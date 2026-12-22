# G1 environment diagnosis (Paper 26.3 startup stalls)

Date: 2026-12-22

## Symptom (as received)
Instances 8fc71c0f…, e2e147a3…, 1004b2f9… (temporary) and 72a53f0b… (persistent) started Paper 26.3 but never became
READY. `latest.log` ended at:

```
[19:55:07] [Server thread/INFO]: Done preparing level "world" (2.808s)
[19:55:07] [Server thread/INFO]: [spark] Starting background profiler...
[19:55:07] [Server thread/INFO]: [spark] The async-profiler engine is not supported for your os/arch (windows11/amd64), so the built-in Java engine will be used instead.
```

and mctest readiness failed with `startup timeout: no Done ( in new log bytes`.
jcmd `Thread.print` showed the Server thread ticking, while the Log4j async appender was blocked writing to stdout
(JLine `NonCloseableOutputStream` -> `FileOutputStream.writeBytes`): the JVM was blocked on a full stdout pipe.

## Cause 1 - stale mctest binary (fixed)
Installed `C:\Tools\mctest\mctest.exe` was from **2026-12-18 02:15**, before the upstream fix
`6b1f644` "fix(instance): drain both stdout/stderr so server does not stall at startup (#1)" (2026-12-20).
Plan: `C:\Tools\mctest\docs\superpowers\plans\2026-12-20-issue-1-startup-stall.md`.

Fix: rebuilt the CLI from the mctest source and restarted the daemon.

```
C:\Tools\go\bin\go.exe build -o %TEMP%\opencode\mctest-new.exe .\cmd\mctest   # cwd C:\Tools\mctest
C:\Tools\mctest\mctest.exe daemon stop
copy %TEMP%\opencode\mctest-new.exe C:\Tools\mctest\mctest.exe
C:\Tools\mctest\mctest.exe daemon start        # daemon pid 13788
```

Result: instance eb920a02… reached READY; `Done (11.133s)!` appeared (evidence `02-readiness-ready.json`, `02-boot-ready-latest.log`).

## Cause 2 - mctest appends raw process stdout into Paper's own latest.log (fixed locally, uncommitted)
After the binary update the server booted, but readiness still timed out with `no Done ( in new log bytes` even though
`Done (11.133s)!` was in latest.log. `drainProcess` in `internal/instance/create.go` writes the process stdout/stderr to
`logs/latest.log` - the same file Paper's log4j appender writes. Two unsynchronized writers interleave and overwrite each
other; the readiness tail had already read the region where the `Done (` line later appeared (the JLine echo of the same
line is overwritten). Evidence: `02-boot-ready-latest.log` contains `Done (` exactly once but 66 raw `\r` prompt bytes,
and the timeout diagnostics listed lines after `Done (` yet `booted` was never set.

Local patch (see `13-mctest-local-patches.diff`): drain the raw streams into a separate
`logs/mctest-console.log` instead of `latest.log`, and create the logs directory before opening it.

## Cause 3 - `mctest server start` (restart path) never drains the process (fixed locally, uncommitted)
`Lifecycle.startForOperation` (`internal/instance/lifecycle.go`) launches the JVM but has no `drainProcess` and no
readiness assessment (it marks STARTING->READY optimistically). After a restart the stdout pipe filled and the console
locked up: thread dump showed the Log4j async appender blocked in `FileOutputStream.writeBytes` and the
"Server console handler" waiting on the JLine lock; `mctest server console <id> ...` commands were silently ignored.

Local patch: call `drainProcess(out, consoleLogPathFor(inst))` right after `l.procs[inst.ID] = proc`.
After rebuilding + daemon restart + instance restart, `mctest server console <id> say CONSOLE_ALIVE_PROBE`
appeared in latest.log (`[20:28:02] [Server thread/INFO]: [Not Secure] [Server] CONSOLE_ALIVE_PROBE`).

## Verification of the mctest patches
- `go build ./cmd/mctest` clean.
- `go vet ./internal/instance/...` clean.
- `go test ./internal/instance/ -run 'TestDrainProcess'` green.
- Pre-existing failure confirmed unrelated: `TestRestartStopFailureDoesNotStartSecondProcess` fails identically on a clean
  `git stash` checkout (`INVALID_STATE: cannot restart instance in state FAILED`).

## Caveat for the orchestrator
`C:\Tools\mctest` (source) and `C:\Tools\mctest\mctest.exe` (binary) now carry the two local patches above; they are NOT
committed. The old binary is backed up at `%TEMP%\opencode\mctest.exe.bak-20261222`. Upstreaming them to the mctest repo
is recommended so the next rebuild does not lose them.
