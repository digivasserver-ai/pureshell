#!/bin/bash
trap '' 36
# Conformance harness for PureShell's bundled shell vs /system/bin/sh (mksh).
# Usage: run.sh <shell-binary> [label]
# Each case: one or more command lines fed to the shell on stdin; stdout+stderr is
# compared to the expected output, followed by an "RC=<n>" marker line showing $?.
#
# 2026-12-19 harness correction (batch 0) — measurement trustworthiness only;
# NO shell behaviour was changed. Baseline (original harness, 18/25) preserved in
# conformance/BASELINE-20261219.txt and in git history (parent of this revision):
#
#  1. Phantom newline: expected="" previously built "\nRC=0", which zero-output
#     commands can never match (they produce "RC=0"). Expectation building is now
#     explicit: empty expected -> "RC=<n>"; expected ending in \n keeps it and adds
#     no separator; otherwise exactly one \n before the marker. "echo-empty" now
#     carries an explicit $'\n' expected — it passed under the old scheme only
#     because echo's own newline filled the phantom slot.
#  2. Exit-status expectations: the marker RC was hard-coded 0. Each case may now
#     carry its expected RC (4th arg, default 0): false-rc and and-fail expect 1.
#  3. exit-code redesign: `exit 3` ends the shell before any marker can run, so
#     the marker model cannot measure it. Mode "exit" (5th arg) feeds the input
#     with NO marker and compares the process exit status directly.
#  4. syntax-error: investigated live 2026-12-19 — GENUINE shell defect, not a
#     harness artifact. PureShell on `echo 'unterminated` prints "unterminated"
#     to stdout and exits 0 with empty stderr: it silently completes the
#     unterminated quote at EOF and EXECUTES. The dash control errors on stderr
#     with rc 2 and executes nothing. The expectation now encodes the POSIX
#     convention (dash/bash: rc 2, command not executed) so the failure line
#     documents the defect. This case stays RED until shell.c quote handling is
#     fixed — deferred by design; batch 0 changes the harness only.
#  4b. batch 2 (2026-12-19) FIXED the shell: an unterminated quote at EOF is
#     now a loud syntax error — stderr message + status 2 + statement not
#     executed. Reference parity verified the same day: dash 0.5.13.6 prints
#     "Syntax error: Unterminated quoted string" (rc 2), bash prints
#     "unexpected EOF while looking for matching" (rc 2); neither executes.
#     The expectation moved WITH the behavior (fa5b20d lesson: table and
#     artifact move together): it now encodes the exact stderr+stdout merged
#     message + RC=2, and two sibling cases cover double-quote and backtick.
#     Case count 30 -> 32. Known edge NOT in scope (batch 3 candidate): an
#     unterminated quote nested inside $(...) — the outer tokenizer's paren
#     matcher IS quote-aware, so the unclosed quote hides the closing paren;
#     the construct is never executed and expand_word emits the quote-stripped
#     raw text with status 0. Verified 2026-12-19: `echo $(echo 'oops)` ->
#     stdout "$(echo oops)", RC=0 (dash: stderr syntax error, RC=2, nothing
#     executed). stdout+status diverge from dash there; top-level quotes do not.
#  5. Failure reports dump the FULL od -An -c of expected and got (previously
#     head -1 truncated long outputs, hiding exactly the evidence #4 needed).
#
# Case count: 32 (25 batch-0 + 5 batch-1 signal-trap + 2 batch-2 quote cases;
# the batch-0 syntax-error case was re-encoded in batch 2 — see note 4b).
# Gate note: tools/verify_measurements.sh counts the
# run.py case table (18 cases, floor >= 18) — this file is not gate-counted.
SHELL_BIN="${1:-/system/bin/sh}"
LABEL="${2:-$(basename "$SHELL_BIN")}"
TMP="${TMPDIR:-/tmp}"
WORK=$(mktemp -d "$TMP/pureshell-conf.XXXXXX")
cd "$WORK" || exit 99

NL=$'\n'   # literal newline, for the trailing-newline comparison in check()

pass=0; fail=0
declare -a failures

check() {
  local name="$1" input="$2" expected="$3" exp_rc="${4:-0}" mode="${5:-marker}" exp_out="${6-__unset__}"
  local out expect_full
  if [ "$mode" = "exit" ]; then
    # no marker: the process exit status IS the measurement; optional 6th arg
    # checks output too (batch 1: the EXIT trap fires when no marker can run)
    out=$("$SHELL_BIN" 2>&1 <<< "$input")
    local rc=$?
    if [ "$rc" = "$exp_rc" ] && { [ "$exp_out" = "__unset__" ] || [ "$out" = "$exp_out" ]; }; then
      pass=$((pass+1))
    else
      fail=$((fail+1))
      failures+=("$name: expected process rc=$exp_rc got rc=$rc output=$(printf %s "$out" | od -An -c | tr '\n' '|')")
    fi
    return
  fi
  # marker mode: RC travels in-band via the marker line
  out=$("$SHELL_BIN" 2>&1 <<EOF
$input
echo "RC=\$?"
EOF
)
  if [ -z "$expected" ]; then
    expect_full="RC=$exp_rc"
  elif [ "${expected: -1}" = "$NL" ]; then
    expect_full="${expected}RC=$exp_rc"
  else
    expect_full="${expected}
RC=$exp_rc"
  fi
  if [ "$out" = "$expect_full" ]; then
    pass=$((pass+1))
  else
    fail=$((fail+1))
    failures+=("$name: expected=$(printf %s "$expect_full" | od -An -c | tr '\n' '|') got=$(printf %s "$out" | od -An -c | tr '\n' '|')")
  fi
}

check "echo-basic"      "echo hello"                "hello"
check "echo-empty"      "echo"                      $'\n'
check "echo-args"       "echo a b c"                "a b c"
check "echo-quote"      "echo 'a b' c"              "a b c"
check "echo-dquote"     'echo "a b" c'              "a b c"
check "true"            "true"                      ""
check "false-rc"        "false
echo \"RC=\$?\""        "RC=1"
check "pwd-builtin"     "pwd"                       "$PWD"
check "cd-root-pwd"     "cd /; pwd"                 "/"
check "exit-code"       "exit 3"                    ""     3    exit
check "var-assign"      "X=42; echo \$X"            "42"
check "var-empty"       "echo \"[\$UNSET_VAR_XYZ]\"" "[]"
check "semicolon"       "echo one; echo two"        "one
two"
check "and-success"     "true && echo yes"          "yes"
check "and-fail"        "false && echo no"          ""     1
check "or-success"      "true || echo no"           ""
check "or-fail"         "false || echo yes"         "yes"
check "pipe-echo"       "echo abc | cat"            "abc"
check "pipe-wc"         "printf 'a\\nb\\n' | wc -l" "2"

check "redirect-out"    "echo hi > f.txt; cat f.txt" "hi"
check "arith-basic"     "echo \$((2+3))"            "5"
check "cmdsub"          "echo \$(echo inner)"       "inner"
check "backtick"        "echo \`echo inner\`"       "inner"

# syntax / error cases. syntax-error encodes the POSIX convention (dash control:
# rc 2, stderr syntax error, nothing executed); it stays RED while shell.c
# silently completes unterminated quotes at EOF (genuine defect, see header #4).
check "syntax-error"    "echo 'unterminated"        "pureshell: syntax error: unterminated single quote"     2
check "syntax-error-dq" 'echo "unterminated'        "pureshell: syntax error: unterminated double quote"     2
check "syntax-error-bq" 'echo `unterminated'        "pureshell: syntax error: unterminated backtick quote"   2
check "empty-line"      ""                          ""

# signal traps (batch 1, 2026-12-19): deferred execution at statement
# boundaries; $$ expands to the shell's own pid (verified in double quotes).
check "trap-execute-int"      "trap 'echo T' INT; kill -INT \$\$; echo after"  "T
after"
check "trap-ignore-usr2"      "trap '' USR2; kill -USR2 \$\$; echo ignored"    "ignored"
check "trap-exit-preserved"   "trap 'echo E' EXIT; exit 0" "" 0 exit "E"
check "trap-unsupported-kill" "trap 'x' KILL" "pureshell: trap: signal KILL cannot be trapped here" 2
check "trap-status-preserved" "true; trap 'false' INT; kill -INT \$\$; echo st=\$?" "st=0"

printf '%s\n' "== $LABEL ($SHELL_BIN) =="
printf 'PASS=%s FAIL=%s TOTAL=%s\n' "$pass" "$fail" "$((pass+fail))"
if [ "$fail" -gt 0 ]; then
  printf '%s\n' "Failures:"
  printf '  %s\n' "${failures[@]}"
fi
rm -rf "$WORK"
printf 'SCORE=%s/%s\n' "$pass" "$((pass+fail))"