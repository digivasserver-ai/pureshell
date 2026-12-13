#!/usr/bin/env python3
"""Conformance harness: feeds each case to a shell on stdin, strips prompts, compares."""
import os, subprocess, sys

CASES = [
    ("echo-basic",    "echo hello",            "hello\n"),
    ("echo-empty",    "echo",                  "\n"),
    ("pwd",           "pwd",                   "/tmp\n"),  # cwd set below
    ("cd-root",       "cd /",                  ""),
    ("exit-0",        "exit",                  ""),
    ("semicolon",     "echo one; echo two",    "one\ntwo\n"),
    ("and",           "true && echo yes",      "yes\n"),
    ("or",            "false || echo yes",     "yes\n"),
    ("pipe",          "echo abc | cat",        "abc\n"),
    ("redirect",      "echo hi > f.txt; cat f.txt", "hi\n"),
    ("var",           "X=42; echo $X",         "42\n"),
    ("quote-s",       "echo 'a b' c",          "a b c\n"),
    ("quote-d",       'echo "a b" c',          "a b c\n"),
    ("arith",         "echo $((2+3))",         "5\n"),
    ("cmdsub",        "echo $(echo inner)",    "inner\n"),
    ("backtick",      "echo `echo inner`",     "inner\n"),
    ("empty-line",    "",                      ""),
    ("external-ls",   "ls /",                  ""),  # just must not crash; any output counts as pass-ish -> check non-empty handled below
]

def run_one(shell, cmd, cwd):
    inp = (cmd + "\n").encode()
    try:
        p = subprocess.run([shell], input=inp, capture_output=True, timeout=10, cwd=cwd)
        out = p.stdout.decode(errors="replace") + p.stderr.decode(errors="replace")
    except subprocess.TimeoutExpired:
        return None, "TIMEOUT"
    # strip leading "$ " prompts our shell prints
    lines = []
    for ln in out.splitlines():
        ln = ln.removeprefix("$ ")
        if ln.strip() == "":
            continue
        lines.append(ln)
    return "\n".join(lines) + ("\n" if lines else ""), p.returncode

def main():
    # Absolute path: cases run with cwd=/tmp, so a relative shell path would
    # resolve against /tmp and fail with FileNotFoundError.
    shell = os.path.abspath(sys.argv[1])
    label = sys.argv[2] if len(sys.argv) > 2 else shell
    cwd = "/tmp"
    passed, failed = 0, []
    for name, cmd, expected in CASES:
        exp = expected.replace("/tmp\n", cwd + "\n") if name == "pwd" else expected
        got, rc = run_one(shell, cmd, cwd)
        ok = (rc == 0) and (got == exp or (exp == "\n" and got == ""))
        if name == "external-ls":
            ok = rc == 0 and bool(got)
        if ok:
            passed += 1
        else:
            failed.append(name)
    print(f"{label}: PASS={passed} FAIL={len(failed)} TOTAL={len(CASES)}")
    for f in failed:
        print(f"  FAIL {f}")
    print(f"SCORE={passed}/{len(CASES)}")

if __name__ == "__main__":
    main()
