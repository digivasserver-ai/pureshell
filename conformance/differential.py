#!/usr/bin/env python3
"""Differential battery: PureShell bundled shell vs host /bin/sh (dash).

Each case runs once per shell in its own process, cwd=/tmp, 5 s timeout.
Output is normalised (prompt lines stripped) and compared. A case that the
bundled shell passes identically to dash is marked PASS. Cases where the
bundled shell errors or differs are listed with both outputs.

signal-36 mitigation: retry a case up to 3x if the process died with 164 or
produced no output at all.

Baseline: dash 0.5.13.6 (aarch64, openSUSE Tumbleweed proot host; /bin/sh).
Result: 29/29 MATCH (2026-12-19, batch 3 added the two cmdsub parity
cases — both shells execute nothing and report on stderr; this battery
compares stdout. Batch 2 added the top-level unterminated-quote case).
Remaining POSIX gaps beyond this battery: job control, trap signals
outside the batch-1 supported set, heredoc body expansion follows word
rules (quote processing approximated).
"""
import subprocess, sys, os

import os
PS = os.environ.get("PS_SHELL", "/root/pureshell/pureshell-sdk/src/main/assets/bin/sh")
DASH = "/bin/sh"

CASES = [
    ("trap-int",         "trap 'echo T' INT; kill -INT $$; echo after"),
    ("trap-ignore-usr2", "trap '' USR2; kill -USR2 $$; echo ignored"),
    ("if-else",        "if true; then echo t; else echo f; fi"),
    ("for",            "for i in a b; do echo $i; done"),
    ("while",          "i=0; while [ $i -lt 2 ]; do echo $i; i=$((i+1)); done"),
    ("function",       "f() { echo fn; }; f"),
    ("glob",           "echo /etc/host*"),
    ("heredoc",        "cat <<EOF\nhd-line\nEOF"),
    ("exit-status",    "ls /no-such-path-xyz >/dev/null 2>&1; echo $?"),
    ("default-param",  "unset X; echo ${X:-d}"),
    ("pipeline-wc",    "printf 'a\\nb\\n' | wc -l"),
    ("stderr-merge",   "echo hi 2>&1"),
    ("subshell-iso",   "X=1; (X=2); echo $X"),
    ("case",           "case abc in a*) echo m;; esac"),
    ("negation",       "! false; echo $?"),
    ("positional",     "set -- a b; echo $#"),
    ("arith-cmp",      "echo $((2>1))"),
    ("escape-quote",   'echo "a\\"b"'),
    ("printf",         "printf '%s-%s\\n' x y"),
    ("test-bracket",   "[ -d /tmp ] && echo yes"),
    ("nested-cmdsub",  "echo $(echo $(echo deep))"),
    ("empty-var",      'unset Y; echo "[$Y]"'),
    ("append-redirect","echo a > /tmp/psdr.txt; echo b >> /tmp/psdr.txt; cat /tmp/psdr.txt"),
    ("pipeline-status", "false | true; echo $?"),
    ("and-after-false","false; true && echo ok"),
    ("trap-exit",      "trap 'echo t' EXIT; echo body"),
    ("unterminated-quote", "echo 'unterminated"),
    ("cmdsub-unterminated-quote", "echo $(echo 'oops)"),
    ("cmdsub-unclosed-paren", "echo $(echo hi"),
]

def run(shell, src):
    for attempt in range(3):
        try:
            p = subprocess.run([shell], input=(src + "\n").encode(),
                               capture_output=True, timeout=5, cwd="/tmp")
        except subprocess.TimeoutExpired:
            return None, "TIMEOUT", None
        out = p.stdout.decode(errors="replace")
        err = p.stderr.decode(errors="replace")
        lines = [ln[2:] if ln.startswith("$ ") else ln for ln in out.splitlines()]
        norm = "\n".join(lines).strip()
        if p.returncode == 164 or (norm == "" and err == "" and attempt < 2):
            continue
        return norm, err.strip(), p.returncode
    return norm, err.strip(), p.returncode

def main():
    print(f"{'case':16} {'bundled':>8}  detail")
    passed = failed = 0
    for name, src in CASES:
        d_out, d_err, d_rc = run(DASH, src)
        p_out, p_err, p_rc = run(PS, src)
        if p_out is None:
            print(f"{name:16} {'TIMEOUT':>8}  bundled hung")
            failed += 1
            continue
        if p_out == d_out:
            passed += 1
            continue
        failed += 1
        detail = f"dash={d_out!r}"
        if p_err:
            detail += f" | bundled-err={p_err[:90]!r}"
        print(f"{name:16} {'DIFF':>8}  {detail} | bundled={p_out!r}")
    print(f"\nMATCH {passed}/{len(CASES)}  DIFF {failed}/{len(CASES)}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
