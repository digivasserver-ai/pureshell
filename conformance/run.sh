#!/bin/bash
trap '' 36
# Conformance harness for PureShell's bundled shell vs /system/bin/sh (mksh).
# Usage: run.sh <shell-binary> [label]
# Each case is a single command line fed to the shell on stdin; stdout+stderr is
# compared to the expected string. Exit code is captured via a trailing marker.
SHELL_BIN="${1:-/system/bin/sh}"
LABEL="${2:-$(basename "$SHELL_BIN")}"
TMP="${TMPDIR:-/tmp}"
WORK=$(mktemp -d "$TMP/pureshell-conf.XXXXXX")
cd "$WORK" || exit 99

pass=0; fail=0
declare -a failures

check() {
  local name="$1" input="$2" expected="$3"
  # Run shell non-interactively: feed input, then echo a marker showing $?
  local out rc
  out=$("$SHELL_BIN" 2>&1 <<EOF
$input
echo "RC=\$?"
EOF
)
  rc=$?
  # out contains the command output plus the RC= line; compare whole output
  local expect_full="${expected}
RC=0"
  if [ "$out" = "$expect_full" ]; then
    pass=$((pass+1))
  else
    fail=$((fail+1))
    failures+=("$name: expected=$(printf %s "$expect_full" | od -An -c | head -1) got=$(printf %s "$out" | od -An -c | head -1)")
  fi
}

check "echo-basic"      "echo hello"                "hello"
check "echo-empty"      "echo"                      ""
check "echo-args"       "echo a b c"                "a b c"
check "echo-quote"      "echo 'a b' c"              "a b c"
check "echo-dquote"     'echo "a b" c'              "a b c"
check "true"            "true"                      ""
check "false-rc"        "false
echo \"RC=\$?\""        ""
check "pwd-builtin"     "pwd"                       "$PWD"
check "cd-root-pwd"     "cd /; pwd"                 "/"
check "exit-code"       "exit 3"                    ""
check "var-assign"      "X=42; echo \$X"            "42"
check "var-empty"       "echo \"[\$UNSET_VAR_XYZ]\"" "[]"
check "semicolon"       "echo one; echo two"        "one
two"
check "and-success"     "true && echo yes"          "yes"
check "and-fail"        "false && echo no"          ""
check "or-success"      "true || echo no"           ""
check "or-fail"         "false || echo yes"         "yes"
check "pipe-echo"       "echo abc | cat"            "abc"
check "pipe-wc"         "printf 'a\\nb\\n' | wc -l" "2"

check "redirect-out"    "echo hi > f.txt; cat f.txt" "hi"
check "arith-basic"     "echo \$((2+3))"            "5"
check "cmdsub"          "echo \$(echo inner)"       "inner"
check "backtick"        "echo \`echo inner\`"       "inner"

# syntax / error cases (expected output may vary by shell; we only check they don't crash the harness)
check "syntax-error"    "echo 'unterminated"        ""
check "empty-line"      ""                          ""

printf '%s\n' "== $LABEL ($SHELL_BIN) =="
printf 'PASS=%s FAIL=%s TOTAL=%s\n' "$pass" "$fail" "$((pass+fail))"
if [ "$fail" -gt 0 ]; then
  printf '%s\n' "Failures:"
  printf '  %s\n' "${failures[@]}"
fi
rm -rf "$WORK"
printf 'SCORE=%s/%s\n' "$pass" "$((pass+fail))"
