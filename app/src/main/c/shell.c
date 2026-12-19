// PATENT APPLICATION IN PREPARATION (NOT YET FILED): Evidence-gated PTY/JNI shell embedding architecture
// Patent owner: Digivas Connect
// No application number yet - provisionals in preparation

/*
 * PureShell - tiny shell for Android
 * Apache License 2.0
 *
 * A minimal shell built for the Digivas Connect project.
 * Reads commands from stdin, executes built-ins or external programs via fork/execvp/waitpid.
 * Supports: quoting, $VAR/$? expansion, $(( arithmetic )), $(...) and
 * backtick substitution, assignments, ; && || sequencing, pipelines,
 * and > >> < 2> 2>> redirection. Kernel/process tooling builtins:
 * uname, ps (via /proc), kill, sysctl, and the script builtins
 * test/[ read shift true false wait exec eval export. Not a full POSIX shell.
 */

#define _POSIX_C_SOURCE 200809L

#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/wait.h>
#include <signal.h>
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <ctype.h>
#include <dirent.h>
#include <fnmatch.h>
#include <sys/syscall.h>
#include <sys/utsname.h>
#include <sys/stat.h>

#define MAX_LINE 4096
#define MAX_ARGS 128

static int g_last_status = 0;

/* positional parameters ($1..$9, $#, $@) set by the `set` builtin */
static char *g_pos[10];
static int g_npos = 0;

/* EXIT trap action string (`trap 'cmd' EXIT`), run once at shell exit */
static char *g_trap_exit = NULL;

/* Signal traps (2026-12-19): deferred model. The handler only raises a flag;
 * the action runs at the next statement boundary inside execute_line(), and
 * again at the top of shell_loop() / before the exit trap. Supported set:
 * HUP INT QUIT TERM USR1 USR2 PIPE ALRM. EXIT/0 stays on g_trap_exit
 * (unchanged). KILL/STOP cannot be trapped (kernel); the error signals ILL
 * ABRT BUS FPE SEGV TRAP are rejected loudly (shell policy: fail loudly,
 * never guess). `trap '' SIG` ignores (SIG_IGN - children inherit the ignore
 * through exec, per POSIX); `trap - SIG` restores the shell's startup
 * disposition (SIGINT: ignored, the Ctrl-C design; everything else: SIG_DFL).
 * A signal arriving during a command substitution waits for that construct. */
#define TRAP_SLOT_COUNT 8
static const int g_trap_slots[TRAP_SLOT_COUNT] = {
    SIGHUP, SIGINT, SIGQUIT, SIGTERM, SIGUSR1, SIGUSR2, SIGPIPE, SIGALRM
};
static char *g_trap_action[TRAP_SLOT_COUNT];
static volatile sig_atomic_t g_trap_pending[TRAP_SLOT_COUNT];

/* loop/function control flags: break/continue are consumed by the nearest
 * loop; return is consumed by the innermost function call. */
static int g_break = 0;
static int g_continue = 0;
static int g_returning = 0;
static int g_func_depth = 0;
static int g_loop_depth = 0;      // nested loop depth; break/continue error at 0
static int g_return_status = 0;   /* status 'return N' asked for; separate from g_last_status */

/* ---- dynamic string buffer -------------------------------------------- */

typedef struct { char *buf; size_t len; size_t cap; } StrBuf;

static void sb_putc(StrBuf *sb, char c) {
    if (sb->len + 2 > sb->cap) {
        sb->cap = sb->cap ? sb->cap * 2 : 64;
        sb->buf = realloc(sb->buf, sb->cap);
        if (!sb->buf) _exit(EXIT_FAILURE);
    }
    sb->buf[sb->len++] = c;
    sb->buf[sb->len] = '\0';
}

static void sb_puts(StrBuf *sb, const char *s) {
    while (*s) sb_putc(sb, *s++);
}

static char *sb_finish(StrBuf *sb) {
    if (!sb->buf) { sb->buf = malloc(1); if (!sb->buf) _exit(EXIT_FAILURE); sb->buf[0] = '\0'; }
    return sb->buf;
}

static char *xstrdup_range(const char *s, size_t n) {
    char *r = malloc(n + 1);
    if (!r) _exit(EXIT_FAILURE);
    memcpy(r, s, n);
    r[n] = '\0';
    return r;
}

/* ---- forward declarations ---------------------------------------------- */

static int execute_line(const char *line);
static int run_statement(const char *text);   /* compound-aware: line + if/while/for/funcs */
static char *read_line(void);
static char *capture_command(const char *cmd);
static char *expand_word(const char *s);

/* ---- arithmetic expansion ---------------------------------------------- */

static const char *g_arith_s;
static int g_arith_i;

/* Unsupported constructs must fail loudly (stderr + status 2), never silently
 * expand to empty/wrong output — a script must not get a plausible wrong answer. */
static void unsupported(const char *what, const char *detail) {
    fprintf(stderr, "pureshell: unsupported %s: %s\n", what, detail);
    g_last_status = 2;
}

/* Unterminated construct at EOF: quotes (batch 2, 2026-12-19) and command
 * substitutions (batch 3, same day). A POSIX syntax error — fail loudly like
 * `unsupported': stderr + status 2, and the statement is NOT executed.
 * Reference parity verified the same day: dash 0.5.13.6 and bash both print
 * an stderr message and exit 2 without executing (dash attributes a quote
 * that swallowed a cmdsub paren to the quote; eofq carries that through).
 * The tokenizer reports the char through its uq out-parameter: ' " ` for a
 * quote span, '(' for an unclosed substitution. */
static void syntax_unterminated(int q) {
    if (q == '(') {
        fprintf(stderr, "pureshell: syntax error: unterminated command substitution\n");
    } else {
        const char *what = (q == '\'') ? "single" : (q == '"') ? "double" : "backtick";
        fprintf(stderr, "pureshell: syntax error: unterminated %s quote\n", what);
    }
    g_last_status = 2;
}

static void arith_skip_spaces(void) {
    while (g_arith_s[g_arith_i] && isspace((unsigned char)g_arith_s[g_arith_i])) g_arith_i++;
}

static int arith_expr(void);
static int arith_and(void);
static int arith_cmp(void);
static int arith_add(void);

static int arith_factor(void) {
    arith_skip_spaces();
    char c = g_arith_s[g_arith_i];
    if (c == '(') {
        g_arith_i++;
        int v = arith_expr();
        arith_skip_spaces();
        if (g_arith_s[g_arith_i] == ')') g_arith_i++;
        return v;
    }
    if (c == '!') { g_arith_i++; return !arith_factor(); }
    if (c == '-') { g_arith_i++; return -arith_factor(); }
    if (c == '+') { g_arith_i++; return arith_factor(); }
    if (isdigit((unsigned char)c)) {
        char *end = NULL;
        long v = strtol(g_arith_s + g_arith_i, &end, 0);  /* 0x hex, leading 0 octal */
        if (end && end > g_arith_s + g_arith_i) g_arith_i = (int)(end - g_arith_s);
        return (int)v;
    }
    if (isalpha((unsigned char)c) || c == '_') {
        char name[64];
        int n = 0;
        while (isalnum((unsigned char)g_arith_s[g_arith_i]) || g_arith_s[g_arith_i] == '_') {
            if (n < (int)sizeof(name) - 1) name[n++] = g_arith_s[g_arith_i];
            g_arith_i++;
        }
        name[n] = '\0';
        const char *val = getenv(name);
        return val ? atoi(val) : 0;
    }
    if (c) {
        char detail[2] = {c, '\0'};
        unsupported("arithmetic token", detail);
        g_arith_i++;
    }
    return 0;
}

static int arith_term(void) {
    int v = arith_factor();
    for (;;) {
        arith_skip_spaces();
        char c = g_arith_s[g_arith_i];
        if (c != '*' && c != '/' && c != '%') return v;
        g_arith_i++;
        int rhs = arith_factor();
        if (c == '*') v = v * rhs;
        else if (rhs == 0) v = 0;
        else if (c == '/') v = v / rhs;
        else v = v % rhs;
    }
}

static int arith_add(void) {
    int v = arith_term();
    for (;;) {
        arith_skip_spaces();
        char c = g_arith_s[g_arith_i];
        if (c != '+' && c != '-') return v;
        g_arith_i++;
        int rhs = arith_term();
        v = (c == '+') ? v + rhs : v - rhs;
    }
}

/* relational + equality, above additive: < <= > >= == != */
static int arith_cmp(void) {
    int v = arith_add();
    for (;;) {
        arith_skip_spaces();
        char c = g_arith_s[g_arith_i];
        char c2 = g_arith_s[g_arith_i + 1];
        int op = 0;  /* 1:< 2:<= 3:> 4:>= 5:== 6:!= */
        if (c == '<' && c2 == '=') op = 2;
        else if (c == '>' && c2 == '=') op = 4;
        else if (c == '=' && c2 == '=') op = 5;
        else if (c == '!' && c2 == '=') op = 6;
        else if (c == '<') op = 1;
        else if (c == '>') op = 3;
        else return v;
        g_arith_i += (op >= 2 && op <= 6) ? 2 : 1;
        int rhs = arith_add();
        v = (op == 1) ? v < rhs : (op == 2) ? v <= rhs : (op == 3) ? v > rhs
          : (op == 4) ? v >= rhs : (op == 5) ? v == rhs : v != rhs;
    }
}

static int arith_and(void) {
    int v = arith_cmp();
    for (;;) {
        arith_skip_spaces();
        if (g_arith_s[g_arith_i] == '&' && g_arith_s[g_arith_i + 1] == '&') {
            g_arith_i += 2;
            v = (v && arith_cmp());
        } else return v;
    }
}

static int arith_expr(void) {  /* logical or, top level */
    int v = arith_and();
    for (;;) {
        arith_skip_spaces();
        if (g_arith_s[g_arith_i] == '|' && g_arith_s[g_arith_i + 1] == '|') {
            g_arith_i += 2;
            v = (v || arith_and());
        } else return v;
    }
}

static int eval_arith(const char *expr) {
    g_arith_s = expr;
    g_arith_i = 0;
    return arith_expr();
}

/* ---- command substitution ---------------------------------------------- */

static char *capture_command(const char *cmd) {
    int fds[2];
    if (pipe(fds) != 0) return xstrdup_range("", 0);
    pid_t pid = fork();
    if (pid == 0) {
        dup2(fds[1], STDOUT_FILENO);
        close(fds[0]);
        close(fds[1]);
        signal(SIGINT, SIG_DFL);
        signal(SIGQUIT, SIG_DFL);
        execute_line(cmd);
        fflush(stdout);
        _exit(g_last_status);
    }
    close(fds[1]);
    StrBuf sb = {0};
    char tmp[256];
    ssize_t n;
    while ((n = read(fds[0], tmp, sizeof(tmp))) > 0) {
        for (ssize_t i = 0; i < n; i++) sb_putc(&sb, tmp[i]);
    }
    close(fds[0]);
    int status = 0;
    while (waitpid(pid, &status, 0) < 0 && errno == EINTR) { }
    char *out = sb_finish(&sb);
    size_t len = strlen(out);
    while (len > 0 && out[len - 1] == '\n') out[--len] = '\0';
    return out;
}

/* Find matching close for a $-expansion starting at s[i]=='$'.
 * mode 1: $(...) depth1; mode 2: $((...)) depth2. Returns index of the
 * first closing paren of the outermost pair, or -1. */
/* eof_q (out, may be NULL): if the scan ends at EOF INSIDE a quoted span,
 * that quote char is reported — batch 3, so a command substitution whose
 * paren was swallowed by an unterminated quote can attribute the root
 * cause (as dash does) instead of blaming the paren. */
static int find_matching_paren(const char *s, int i, int mode, char *eof_q) {
    int depth = (mode == 2) ? 2 : 1;
    int j = i + (mode == 2 ? 3 : 2);
    while (s[j]) {
        char c = s[j];
        if (c == '\\' && s[j + 1]) { j += 2; continue; }
        if (c == '\'') {
            j++;
            while (s[j] && s[j] != '\'') j++;
            if (s[j]) j++; else if (eof_q) *eof_q = '\'';
            continue;
        }
        if (c == '"') {
            j++;
            while (s[j] && s[j] != '"') {
                if (s[j] == '\\' && s[j + 1]) j++;
                j++;
            }
            if (s[j]) j++; else if (eof_q) *eof_q = '"';
            continue;
        }
        if (c == '`') {
            j++;
            while (s[j] && s[j] != '`') {
                if (s[j] == '\\' && s[j + 1]) j++;
                j++;
            }
            if (s[j]) j++; else if (eof_q) *eof_q = '`';
            continue;
        }
        if (c == '(') depth++;
        else if (c == ')') {
            depth--;
            if (depth == 0) return j;
        }
        j++;
    }
    return -1;
}

/* Value of a ${...} expansion. Supports ${NAME}, ${#NAME}, and the
 * -, :- , =, :=, +, :+, ?, :? operators (word is itself expanded).
 * Anything else (%, #, /, @, substring, ...) fails loudly via unsupported(). */
static char *braced_value(const char *inner) {
    if (inner[0] == '#' && (isalpha((unsigned char)inner[1]) || inner[1] == '_')) {
        const char *p = inner + 1;
        while (isalnum((unsigned char)*p) || *p == '_') p++;
        if (*p == '\0') {
            const char *v = getenv(inner + 1);
            char num[16];
            snprintf(num, sizeof(num), "%d", v ? (int)strlen(v) : 0);
            return xstrdup_range(num, strlen(num));
        }
        unsupported("expansion", inner);
        return xstrdup_range("", 0);
    }
    int n = 0;
    while (isalnum((unsigned char)inner[n]) || inner[n] == '_') n++;
    if (n == 0 || !(isalpha((unsigned char)inner[0]) || inner[0] == '_')) {
        unsupported("expansion", inner);
        return xstrdup_range("", 0);
    }
    char *name = xstrdup_range(inner, (size_t)n);
    const char *rest = inner + n;
    const char *val = getenv(name);
    int is_set = val != NULL;
    int nonempty = is_set && val[0] != '\0';
    char *result;
    if (rest[0] == '\0') {
        result = xstrdup_range(val ? val : "", val ? strlen(val) : 0);
    } else {
        int colon = rest[0] == ':';
        char op = colon ? rest[1] : rest[0];
        const char *word = rest + (colon ? 2 : 1);
        int present = colon ? nonempty : is_set;
        if (op == '-') {
            result = present ? xstrdup_range(val, strlen(val)) : expand_word(word);
        } else if (op == '=') {
            if (present) result = xstrdup_range(val, strlen(val));
            else { result = expand_word(word); setenv(name, result, 1); }
        } else if (op == '+') {
            result = present ? expand_word(word) : xstrdup_range("", 0);
        } else if (op == '?') {
            if (present) result = xstrdup_range(val, strlen(val));
            else { unsupported("parameter", name); result = xstrdup_range("", 0); }
        } else {
            unsupported("expansion", inner);
            result = xstrdup_range("", 0);
        }
    }
    free(name);
    return result;
}

static void append_dollar(StrBuf *out, const char *s, int *pi) {
    int i = *pi;
    char next = s[i + 1];
    if (next == '(' && s[i + 2] == '(') {
        int close = find_matching_paren(s, i, 2, NULL);
        if (close < 0) { sb_putc(out, '$'); *pi = i + 1; return; }
        char *expr = xstrdup_range(s + i + 3, (size_t)(close - 1 - (i + 3)));
        char num[32];
        snprintf(num, sizeof(num), "%d", eval_arith(expr));
        free(expr);
        sb_puts(out, num);
        *pi = close + 1;
        return;
    }
    if (next == '(') {
        int close = find_matching_paren(s, i, 1, NULL);
        if (close < 0) { sb_putc(out, '$'); *pi = i + 1; return; }
        char *inner = xstrdup_range(s + i + 2, (size_t)(close - (i + 2)));
        char *captured = capture_command(inner);
        free(inner);
        sb_puts(out, captured);
        free(captured);
        *pi = close + 1;
        return;
    }
    if (next == '{') {
        int j = i + 2;
        while (s[j] && s[j] != '}') j++;
        char *inner = xstrdup_range(s + i + 2, (size_t)(j - (i + 2)));
        char *v = braced_value(inner);
        sb_puts(out, v);
        free(v);
        free(inner);
        *pi = (s[j] == '}') ? j + 1 : j;
        return;
    }
    if (next == '?') {
        char num[32];
        snprintf(num, sizeof(num), "%d", g_last_status);
        sb_puts(out, num);
        *pi = i + 2;
        return;
    }
    if (next == '$') {
        char num[32];
        snprintf(num, sizeof(num), "%ld", (long)getpid());
        sb_puts(out, num);
        *pi = i + 2;
        return;
    }
    if (isalpha((unsigned char)next) || next == '_') {
        int j = i + 1;
        while (isalnum((unsigned char)s[j]) || s[j] == '_') j++;
        char *name = xstrdup_range(s + i + 1, (size_t)(j - (i + 1)));
        const char *val = getenv(name);
        if (val) sb_puts(out, val);
        free(name);
        *pi = j;
        return;
    }
    if (isdigit((unsigned char)next)) {
        int d = next - '0';
        if (d == 0) sb_puts(out, "sh");
        else if (d <= g_npos && g_pos[d]) sb_puts(out, g_pos[d]);
        *pi = i + 2;
        return;
    }
    if (next == '#') {
        char num[16];
        snprintf(num, sizeof(num), "%d", g_npos);
        sb_puts(out, num);
        *pi = i + 2;
        return;
    }
    if (next == '@' || next == '*') {
        for (int k = 1; k <= g_npos; k++) {
            if (k > 1) sb_putc(out, ' ');
            if (g_pos[k]) sb_puts(out, g_pos[k]);
        }
        *pi = i + 2;
        return;
    }
    if (next == '-') {
        unsupported("special parameter", "-");
        *pi = i + 2;
        return;
    }
    sb_putc(out, '$');
    *pi = i + 1;
}

static void append_backtick(StrBuf *out, const char *s, int *pi) {
    int i = *pi;
    int j = i + 1;
    while (s[j] && s[j] != '`') {
        if (s[j] == '\\' && (s[j + 1] == '`' || s[j + 1] == '$' || s[j + 1] == '\\')) j++;
        j++;
    }
    char *inner = xstrdup_range(s + i + 1, (size_t)(j - (i + 1)));
    char *captured = capture_command(inner);
    free(inner);
    sb_puts(out, captured);
    free(captured);
    *pi = (s[j] == '`') ? j + 1 : j;
}

/* Expand one raw word (quotes still present) at execution time, so
 * expansions observe assignments made by earlier commands on the line:
 * $VAR, $?, $((arith)), $(cmdsub), backticks, quote removal. */
static char *expand_word(const char *s) {
    StrBuf out = {0};
    int i = 0;
    while (s[i]) {
        char ch = s[i];
        if (ch == '\'') {
            i++;
            while (s[i] && s[i] != '\'') sb_putc(&out, s[i++]);
            if (s[i] == '\'') i++;
            continue;
        }
        if (ch == '"') {
            i++;
            while (s[i] && s[i] != '"') {
                if (s[i] == '\\' && (s[i + 1] == '$' || s[i + 1] == '`' ||
                                     s[i + 1] == '"' || s[i + 1] == '\\')) {
                    sb_putc(&out, s[i + 1]);
                    i += 2;
                } else if (s[i] == '`') {
                    append_backtick(&out, s, &i);
                } else if (s[i] == '$') {
                    append_dollar(&out, s, &i);
                } else {
                    sb_putc(&out, s[i++]);
                }
            }
            if (s[i] == '"') i++;
            continue;
        }
        if (ch == '`') { append_backtick(&out, s, &i); continue; }
        if (ch == '$') { append_dollar(&out, s, &i); continue; }
        if (ch == '\\' && s[i + 1]) { sb_putc(&out, s[i + 1]); i += 2; continue; }
        sb_putc(&out, ch);
        i++;
    }
    return sb_finish(&out);
}

/* ---- tokenizer ---------------------------------------------------------- */

enum TokType { T_WORD, T_SEMI, T_AND, T_OR, T_PIPE, T_GT, T_GTGT, T_LT, T_EGT, T_EGTGT, T_HEREDOC };

/* start/end are byte offsets into the SOURCE the tokenizer was given, and are
 * half-open: [start, end), so length == end - start and the token text is
 * source[start .. end-1]. They are recorded for every token (operators too —
 * body slicing ends at separator tokens) so compound statements can slice
 * raw bodies out of the source.
 * `text` is a SEPARATELY OWNED copy of the token (quotes/$ constructs still
 * present); it is NOT source + start, so freeing it is always correct and
 * never a double free. Offsets are relative to the string passed to
 * tokenize(); the line reader passes one collected statement text, so they
 * remain valid across multi-line compound bodies. int (not size_t) matches
 * TokenVec.n/cap and bounds statements well below the 2 GiB concern. */
typedef struct { int type; char *text; int start; int end; } Token;

typedef struct { Token *v; int n; int cap; } TokenVec;

static void tok_push(TokenVec *tv, int type, char *text, int start, int end) {
    if (tv->n >= tv->cap) {
        tv->cap = tv->cap ? tv->cap * 2 : 16;
        tv->v = realloc(tv->v, sizeof(Token) * (size_t)tv->cap);
        if (!tv->v) _exit(EXIT_FAILURE);
    }
    tv->v[tv->n++] = (Token){type, text, start, end};
}

/* Heredoc helpers. A T_HEREDOC token's text is the delimiter with flag
 * prefix bytes: \x01 = was quoted (no expansion), \x02 = strip leading tabs
 * (<<-). The body is NOT part of the token span — it lives on following
 * lines in the source and is extracted by heredoc_body(). */
static int heredoc_line_is_delim(const char *s, int a, int b,
                                 const char *delim, int strip_tabs) {
    if (strip_tabs) while (a < b && s[a] == '\t') a++;
    while (b > a && (s[b - 1] == '\r' || s[b - 1] == '\n')) b--;
    size_t dl = strlen(delim);
    return (size_t)(b - a) == dl && strncmp(s + a, delim, dl) == 0;
}

/* Skip one heredoc body starting at body_start (just past the newline ending
 * the command line). Returns index just past the delimiter line. */
static int heredoc_skip_body(const char *s, int i, const char *delim, int strip_tabs) {
    int len = (int)strlen(s);
    while (i < len) {
        int eol = i;
        while (eol < len && s[eol] != '\n') eol++;
        int matched = heredoc_line_is_delim(s, i, eol, delim, strip_tabs);
        i = (eol < len) ? eol + 1 : eol;
        if (matched) break;
    }
    return i;
}

/* Extract heredoc body (lines between command line and delimiter, joined
 * with '\n', leading tabs stripped when requested). Caller frees. */
static char *heredoc_body(const char *s, int body_start, const char *delim, int strip_tabs) {
    StrBuf sb = {0};
    int len = (int)strlen(s);
    int i = body_start;
    while (i < len) {
        int eol = i;
        while (eol < len && s[eol] != '\n') eol++;
        if (heredoc_line_is_delim(s, i, eol, delim, strip_tabs)) break;
        int a = i;
        if (strip_tabs) while (a < eol && s[a] == '\t') a++;
        for (int k = a; k < eol; k++) sb_putc(&sb, s[k]);
        sb_putc(&sb, '\n');
        i = (eol < len) ? eol + 1 : eol;
    }
    return sb_finish(&sb);
}

/* uq (out, may be NULL): set to the quote character (\' " or `) when the
 * input ends inside a quoted span (batch 2, 2026-12-19), or to '(' for an
 * unterminated command substitution (batch 3). The quote/scan loops stop at
 * NUL, so the word/outer loops then drain to EOF naturally and the partial
 * token set is returned — callers that EXECUTE must treat uq != 0 as a
 * syntax error (execute_line/run_statement do; collect_statement, which only
 * asks the balance question, ignores it). */
static TokenVec tokenize(const char *s, int *uq) {
    TokenVec tv = {0};
    int i = 0;
    if (uq) *uq = 0;
    /* Pending heredocs whose bodies start at the next newline. */
    char *hd_delims[8];
    int hd_strip[8];
    int hd_n = 0;
    memset(hd_delims, 0, sizeof(hd_delims));
    while (s[i]) {
        char c = s[i];
        if (c == '\n' && hd_n > 0) {
            i++;
            for (int h = 0; h < hd_n; h++) {
                i = heredoc_skip_body(s, i, hd_delims[h], hd_strip[h]);
                free(hd_delims[h]);
                hd_delims[h] = NULL;
            }
            hd_n = 0;
            continue;
        }
        if (c == ' ' || c == '\t' || c == '\r' || c == '\n') { i++; continue; }
        if (c == ';') { tok_push(&tv, T_SEMI, NULL, i, i + 1); i++; continue; }
        if (c == '|') {
            if (s[i + 1] == '|') { tok_push(&tv, T_OR, NULL, i, i + 2); i += 2; }
            else { tok_push(&tv, T_PIPE, NULL, i, i + 1); i++; }
            continue;
        }
        if (c == '&' && s[i + 1] == '&') { tok_push(&tv, T_AND, NULL, i, i + 2); i += 2; continue; }
        if (c == '>') {
            if (s[i + 1] == '>') { tok_push(&tv, T_GTGT, NULL, i, i + 2); i += 2; }
            else { tok_push(&tv, T_GT, NULL, i, i + 1); i++; }
            continue;
        }
        if (c == '<' && s[i + 1] == '<') {
            /* Heredoc operator: <<[-]DELIM or <<[-]'DELIM'. Token text carries
             * flag prefixes (\x01 quoted, \x02 strip-tabs) before the delimiter. */
            int start = i;
            int j = i + 2;
            int strip = 0, quoted = 0;
            char q = 0;
            if (s[j] == '-') { strip = 1; j++; }
            while (s[j] == ' ' || s[j] == '\t') j++;
            if (s[j] == '\'' || s[j] == '"') { quoted = 1; q = s[j]; j++; }
            int dstart = j;
            while (s[j] && s[j] != ' ' && s[j] != '\t' && s[j] != '\n' &&
                   s[j] != ';' && s[j] != '|' && s[j] != '&' &&
                   s[j] != '<' && s[j] != '>' && s[j] != q) j++;
            int dend = j;
            if (quoted && s[j] == q) j++;
            StrBuf sd = {0};
            if (quoted) sb_putc(&sd, '\x01');
            if (strip) sb_putc(&sd, '\x02');
            for (int k = dstart; k < dend; k++) sb_putc(&sd, s[k]);
            if (hd_n < 8) {
                hd_delims[hd_n] = xstrdup_range(s + dstart, (size_t)(dend - dstart));
                hd_strip[hd_n] = strip;
                hd_n++;
            }
            tok_push(&tv, T_HEREDOC, sb_finish(&sd), start, j);
            i = j;
            continue;
        }
        if (c == '<') { tok_push(&tv, T_LT, NULL, i, i + 1); i++; continue; }
        if (c == '2' && s[i + 1] == '>') {
            if (s[i + 2] == '>') { tok_push(&tv, T_EGTGT, NULL, i, i + 3); i += 3; }
            else { tok_push(&tv, T_EGT, NULL, i, i + 2); i += 2; }
            continue;
        }

        /* word: collect RAW text (quotes/$ constructs preserved) so
         * expansion happens at execution time in expand_word(). Only the
         * scanning skips over quoted/substituted spans to find boundaries.
         * Offsets are kept so compound statements can slice raw bodies. */
        int word_start = i;
        StrBuf word = {0};
        while (s[i]) {
            char ch = s[i];
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n' || ch == ';' ||
                ch == '|' || ch == '>' || ch == '<' ||
                (ch == '&' && s[i + 1] == '&')) {
                break;
            }
            if (ch == '\'') {
                sb_putc(&word, s[i++]);
                while (s[i] && s[i] != '\'') sb_putc(&word, s[i++]);
                if (s[i] == '\'') sb_putc(&word, s[i++]);
                else if (uq) *uq = '\'';  /* EOF inside quotes: syntax error (batch 2) */
                continue;
            }
            if (ch == '"') {
                sb_putc(&word, s[i++]);
                while (s[i] && s[i] != '"') {
                    if (s[i] == '\\' && s[i + 1]) { sb_putc(&word, s[i++]); sb_putc(&word, s[i++]); continue; }
                    sb_putc(&word, s[i++]);
                }
                if (s[i] == '"') sb_putc(&word, s[i++]);
                else if (uq) *uq = '"';  /* EOF inside quotes: syntax error (batch 2) */
                continue;
            }
            if (ch == '`') {
                sb_putc(&word, s[i++]);
                while (s[i] && s[i] != '`') {
                    if (s[i] == '\\' && s[i + 1]) { sb_putc(&word, s[i++]); sb_putc(&word, s[i++]); continue; }
                    sb_putc(&word, s[i++]);
                }
                if (s[i] == '`') sb_putc(&word, s[i++]);
                else if (uq) *uq = '`';  /* EOF inside backticks: syntax error (batch 2) */
                continue;
            }
            if (ch == '$' && s[i + 1] == '(') {
                int mode = (s[i + 2] == '(') ? 2 : 1;
                char eofq = 0;
                int close = find_matching_paren(s, i, mode, &eofq);
                if (close < 0) {
                    /* batch 3: unterminated command substitution — EOF before the
                     * matching paren. Either the paren is genuinely unclosed, or a
                     * quote inside the span swallowed it (eofq names that quote so
                     * the error attributes the root cause, as dash does). Loud
                     * syntax error; the statement does not execute. */
                    if (uq) *uq = eofq ? eofq : '(';
                    while (s[i]) sb_putc(&word, s[i++]);
                    continue;
                }
                int stop = close + 1;
                while (i < stop) sb_putc(&word, s[i++]);
                continue;
            }
            if (ch == '\\' && s[i + 1]) { sb_putc(&word, s[i++]); sb_putc(&word, s[i++]); continue; }
            sb_putc(&word, ch);
            i++;
        }
        tok_push(&tv, T_WORD, sb_finish(&word), word_start, i);
    }
    /* Unterminated heredoc(s): body ran to EOF; release pending delimiters. */
    for (int h = 0; h < hd_n; h++) free(hd_delims[h]);
    return tv;
}

static void free_tokens(TokenVec *tv) {
    for (int i = 0; i < tv->n; i++) free(tv->v[i].text);
    free(tv->v);
}

/* ---- built-in commands -------------------------------------------------- */

static int sh_cd(char **args) {
    const char *dest = args[1];
    if (dest == NULL) {
        dest = getenv("HOME");
        if (dest == NULL) dest = getenv("PWD");
        if (dest == NULL) dest = "/";
    }
    if (chdir(dest) != 0) {
        perror("cd");
        return 1;
    }
    return 0;
}

static int sh_pwd(char **args) {
    (void)args;
    char cwd[MAX_LINE];
    if (getcwd(cwd, sizeof(cwd)) != NULL) {
        printf("%s\n", cwd);
        return 0;
    }
    perror("pwd");
    return 1;
}

static void run_exit_trap(void) {
    if (!g_trap_exit) return;
    char *t = g_trap_exit;
    g_trap_exit = NULL;  /* clear first: an `exit` in the trap must not recurse */
    execute_line(t);
    free(t);
}

static int sh_exit(char **args) {
    int code = (args[1] != NULL) ? atoi(args[1]) : g_last_status;
    /* In a pipeline child, exit() flushes stdio then ends the child;
     * in-process it ends the shell, which is the builtin's job. */
    run_exit_trap();
    exit(code);
}

/* ---- kernel / process tooling builtins ---------------------------------- */

static int sh_uname(char **args) {
    struct utsname u;
    if (uname(&u) != 0) {
        perror("uname");
        return 1;
    }
    int want_s = 0, want_n = 0, want_r = 0, want_v = 0, want_m = 0, want_all = 0;
    int any = 0;
    for (int i = 1; args[i]; i++) {
        if (args[i][0] != '-') {
            fprintf(stderr, "uname: unsupported operand: %s\n", args[i]);
            return 1;
        }
        any = 1;
        for (const char *p = args[i] + 1; *p; p++) {
            switch (*p) {
                case 'a': want_all = 1; break;
                case 's': want_s = 1; break;
                case 'n': want_n = 1; break;
                case 'r': want_r = 1; break;
                case 'v': want_v = 1; break;
                case 'm': case 'p': want_m = 1; break;
                case 'o': want_s = 1; break;
                case 'i': want_m = 1; break;
                default:
                    fprintf(stderr, "uname: invalid option -- '%c'\n", *p);
                    return 1;
            }
        }
    }
    if (!any || want_s) printf("%s\n", u.sysname);
    if (want_all) {
        /* -a printed after -s above would duplicate; handle the common
         * pure "-a" case by printing the full line instead. */
        if (!want_s && !want_n && !want_r && !want_v && !want_m) {
            printf("%s %s %s %s %s\n", u.sysname, u.nodename, u.release, u.version, u.machine);
        }
        return 0;
    }
    if (want_n) printf("%s\n", u.nodename);
    if (want_r) printf("%s\n", u.release);
    if (want_v) printf("%s\n", u.version);
    if (want_m) printf("%s\n", u.machine);
    return 0;
}

static int cmp_int(const void *a, const void *b) {
    int x = *(const int *)a, y = *(const int *)b;
    return (x > y) - (x < y);
}

static int sh_ps(char **args) {
    const char *filter = NULL;
    for (int i = 1; args[i]; i++) {
        if (strcmp(args[i], "-e") == 0 || strcmp(args[i], "-A") == 0 ||
            strcmp(args[i], "aux") == 0) {
            continue;
        }
        if (args[i][0] == '-') {
            fprintf(stderr, "ps: unsupported option: %s\n", args[i]);
            return 1;
        }
        filter = args[i];
    }

    DIR *dir = opendir("/proc");
    if (!dir) {
        perror("ps: /proc");
        return 1;
    }
    int *pids = NULL;
    int npids = 0, cap = 0;
    struct dirent *ent;
    while ((ent = readdir(dir)) != NULL) {
        if (!isdigit((unsigned char)ent->d_name[0])) continue;
        int pid = atoi(ent->d_name);
        if (pid <= 0) continue;
        if (npids >= cap) {
            cap = cap ? cap * 2 : 64;
            pids = realloc(pids, sizeof(int) * (size_t)cap);
            if (!pids) _exit(EXIT_FAILURE);
        }
        pids[npids++] = pid;
    }
    closedir(dir);
    qsort(pids, (size_t)npids, sizeof(int), cmp_int);

    printf("PID PPID STATE COMMAND\n");
    int rc = 0;
    for (int i = 0; i < npids; i++) {
        char path[64];
        snprintf(path, sizeof(path), "/proc/%d/stat", pids[i]);
        FILE *f = fopen(path, "r");
        if (!f) continue;
        char buf[1024];
        size_t got = fread(buf, 1, sizeof(buf) - 1, f);
        fclose(f);
        if (got == 0) continue;
        buf[got] = '\0';
        char *open_paren = strchr(buf, '(');
        char *close_paren = strrchr(buf, ')');
        if (!open_paren || !close_paren || close_paren <= open_paren + 1) continue;
        *close_paren = '\0';
        char comm[128];
        size_t clen = (size_t)(close_paren - open_paren - 1);
        if (clen >= sizeof(comm)) clen = sizeof(comm) - 1;
        memcpy(comm, open_paren + 1, clen);
        comm[clen] = '\0';
        char state = '?';
        int ppid = 0;
        if (sscanf(close_paren + 1, " %c %d", &state, &ppid) != 2) continue;
        if (filter && !strstr(comm, filter)) continue;
        printf("%d %d %c %s\n", pids[i], ppid, state, comm);
    }
    free(pids);
    return rc;
}

static const struct { const char *name; int sig; } signal_names[] = {
    {"HUP", SIGHUP}, {"INT", SIGINT}, {"QUIT", SIGQUIT}, {"ILL", SIGILL},
    {"TRAP", SIGTRAP}, {"ABRT", SIGABRT}, {"BUS", SIGBUS}, {"FPE", SIGFPE},
    {"KILL", SIGKILL}, {"USR1", SIGUSR1}, {"SEGV", SIGSEGV}, {"USR2", SIGUSR2},
    {"PIPE", SIGPIPE}, {"ALRM", SIGALRM}, {"TERM", SIGTERM},
};

static int parse_signal(const char *text) {
    if (!text || !*text) return -1;
    if (isdigit((unsigned char)text[0]) || (text[0] == '-' && isdigit((unsigned char)text[1]))) {
        return atoi(text);
    }
    const char *name = text;
    if (strncmp(name, "SIG", 3) == 0) name += 3;
    for (size_t i = 0; i < sizeof(signal_names) / sizeof(signal_names[0]); i++) {
        if (strcmp(name, signal_names[i].name) == 0) return signal_names[i].sig;
    }
    return -1;
}

static int sh_kill(char **args) {
    int sig = SIGTERM;
    int i = 1;
    if (args[1] && strcmp(args[1], "-l") == 0) {
        for (size_t k = 0; k < sizeof(signal_names) / sizeof(signal_names[0]); k++) {
            printf("%d %s\n", signal_names[k].sig, signal_names[k].name);
        }
        return 0;
    }
    if (args[1] && args[1][0] == '-' && args[1][1]) {
        sig = parse_signal(args[1] + 1);
        if (sig < 0) {
            fprintf(stderr, "kill: unknown signal: %s\n", args[1]);
            return 1;
        }
        i = 2;
    }
    if (!args[i]) {
        fprintf(stderr, "usage: kill [-signal] pid...\n");
        return 2;
    }
    int rc = 0;
    for (; args[i]; i++) {
        char *end = NULL;
        long pid = strtol(args[i], &end, 10);
        if (!end || *end != '\0' || pid <= 0) {
            fprintf(stderr, "kill: invalid pid: %s\n", args[i]);
            rc = 1;
            continue;
        }
        if (kill((pid_t)pid, sig) != 0) {
            fprintf(stderr, "kill: %ld: %s\n", pid, strerror(errno));
            rc = 1;
        }
    }
    return rc;
}

static int sh_sysctl(char **args) {
    int quiet = 0;
    int start = 1;
    if (args[1] && strcmp(args[1], "-n") == 0) {
        quiet = 1;
        start = 2;
    }
    if (!args[start]) {
        fprintf(stderr, "usage: sysctl [-n] key [key=value ...]\n");
        return 2;
    }
    int rc = 0;
    for (int i = start; args[i]; i++) {
        char *eq = strchr(args[i], '=');
        char keybuf[256];
        const char *key = args[i];
        if (eq) {
            size_t klen = (size_t)(eq - args[i]);
            if (klen >= sizeof(keybuf)) klen = sizeof(keybuf) - 1;
            memcpy(keybuf, args[i], klen);
            keybuf[klen] = '\0';
            key = keybuf;
        }
        char path[512];
        snprintf(path, sizeof(path), "/proc/sys/");
        for (size_t j = 0; key[j] && j < sizeof(path) - 10; j++) {
            size_t len = strlen(path);
            path[len] = (key[j] == '.') ? '/' : key[j];
            path[len + 1] = '\0';
        }
        if (eq) {
            FILE *f = fopen(path, "w");
            if (!f) {
                fprintf(stderr, "sysctl: %s: %s\n", key, strerror(errno));
                rc = 1;
                continue;
            }
            fputs(eq + 1, f);
            if (fclose(f) != 0) {
                fprintf(stderr, "sysctl: %s: %s\n", key, strerror(errno));
                rc = 1;
            }
            continue;
        }
        FILE *f = fopen(path, "r");
        if (!f) {
            fprintf(stderr, "sysctl: %s: %s\n", key, strerror(errno));
            rc = 1;
            continue;
        }
        char buf[1024];
        size_t got = fread(buf, 1, sizeof(buf) - 1, f);
        fclose(f);
        buf[got] = '\0';
        while (got > 0 && (buf[got - 1] == '\n' || buf[got - 1] == '\r')) buf[--got] = '\0';
        if (quiet) printf("%s\n", buf);
        else printf("%s = %s\n", key, buf);
    }
    return rc;
}

static int sh_unset(char **args) {
    int rc = 0;
    for (int i = 1; args[i]; i++) {
        if (strcmp(args[i], "-v") == 0 || strcmp(args[i], "-f") == 0) continue;
        if (unsetenv(args[i]) != 0) rc = 1;
    }
    return rc;
}

static int sh_set(char **args) {
    int i = 1;
    if (args[i] && strcmp(args[i], "--") == 0) i++;
    if (!args[i]) { unsupported("set", "(listing variables)"); return 2; }
    for (int k = 1; k <= 9; k++) { free(g_pos[k]); g_pos[k] = NULL; }
    g_npos = 0;
    for (; args[i] && g_npos < 9; i++) {
        g_pos[++g_npos] = xstrdup_range(args[i], strlen(args[i]));
    }
    return 0;
}

static int sh_break(char **args) {
    if (g_loop_depth == 0) {
        fprintf(stderr, "pureshell: break: not in a loop\n");
        return 2;
    }
    int n = (args[1] != NULL) ? atoi(args[1]) : 1;
    g_break = (n < 1) ? 1 : n;
    return 0;
}

static int sh_continue(char **args) {
    if (g_loop_depth == 0) {
        fprintf(stderr, "pureshell: continue: not in a loop\n");
        return 2;
    }
    int n = (args[1] != NULL) ? atoi(args[1]) : 1;
    g_continue = (n < 1) ? 1 : n;
    return 0;
}

static int sh_return(char **args) {
    if (g_func_depth == 0) {
        fprintf(stderr, "pureshell: return: not in a function\n");
        return 2;
    }
    g_return_status = args[1] ? atoi(args[1]) : g_last_status;
    g_returning = 1;
    return g_return_status;
}

/* ---- signal trap machinery (2026-12-19) ----------------------------------
 * Deferred model: the handler is async-signal-safe (sets a flag only); the
 * action executes between statements. See the globals comment for the exact
 * semantics and the supported/unsupported signal sets. */

static int trap_slot(int sig) {
    for (int i = 0; i < TRAP_SLOT_COUNT; i++)
        if (g_trap_slots[i] == sig) return i;
    return -1;
}

static void trap_handler(int sig) {
    int i = trap_slot(sig);
    if (i >= 0) g_trap_pending[i] = 1;
}

static const char *sig_name(int sig) {
    for (size_t k = 0; k < sizeof(signal_names) / sizeof(signal_names[0]); k++)
        if (signal_names[k].sig == sig) return signal_names[k].name;
    return "?";
}

static void set_trap_signal(int sig, const char *action) {
    int i = trap_slot(sig);
    if (i < 0) return;
    free(g_trap_action[i]);
    g_trap_action[i] = action ? xstrdup_range(action, strlen(action)) : NULL;
    if (!action) {
        /* trap - SIG: back to the shell's startup disposition */
        signal(sig, (sig == SIGINT) ? SIG_IGN : SIG_DFL);
        return;
    }
    if (action[0] == '\0') { signal(sig, SIG_IGN); return; }  /* trap '' SIG */
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_handler = trap_handler;
    sigemptyset(&sa.sa_mask);
    sa.sa_flags = 0;  /* no SA_RESTART: interrupted syscalls return EINTR */
    sigaction(sig, &sa, NULL);
}

static void run_pending_traps(void) {
    for (int i = 0; i < TRAP_SLOT_COUNT; i++) {
        if (!g_trap_pending[i]) continue;
        g_trap_pending[i] = 0;
        if (g_trap_action[i]) {
            /* The action sees the triggering status; afterwards $? is restored
             * to its pre-trap value (bash convention - dash instead exposes
             * the trap's own status; documented deviation). The restore also
             * keeps && / || sequencing decisions on the original status. */
            int saved = g_last_status;
            execute_line(g_trap_action[i]);
            g_last_status = saved;
        }
    }
}

static void list_traps(void) {
    for (int i = 0; i < TRAP_SLOT_COUNT; i++)
        if (g_trap_action[i])
            printf("trap -- '%s' %s\n", g_trap_action[i], sig_name(g_trap_slots[i]));
    if (g_trap_exit) printf("trap -- '%s' EXIT\n", g_trap_exit);
}

/* trap - set, reset and list signal actions (extended beyond EXIT 2026-12-19).
 *   trap                    list the traps in effect
 *   trap 'action' SIG ...   set; action '' ignores the signal
 *   trap - SIG ...          reset to the shell's startup disposition
 * EXIT/0 keeps the existing g_trap_exit path. Signals: EXIT|0 or anything
 * parse_signal knows (name with optional SIG prefix, or number). KILL/STOP
 * cannot be trapped; ILL ABRT BUS FPE SEGV TRAP are rejected loudly.
 * Unsupported input fails loudly (status 2), never silently. */
static int sh_trap(char **args) {
    if (!args[1]) {
        list_traps();
        return 0;
    }
    if (strcmp(args[1], "-") == 0) {
        if (!args[2]) {
            fprintf(stderr, "pureshell: trap: usage: trap - SIG...\n");
            return 2;
        }
        for (int i = 2; args[i]; i++) {
            if (strcmp(args[i], "EXIT") == 0 || strcmp(args[i], "0") == 0) {
                free(g_trap_exit);
                g_trap_exit = NULL;
                continue;
            }
            int sig = parse_signal(args[i]);
            if (sig < 0 || trap_slot(sig) < 0) {
                fprintf(stderr, "pureshell: trap: unsupported signal: %s\n", args[i]);
                return 2;
            }
            set_trap_signal(sig, NULL);
        }
        return 0;
    }
    if (!args[2]) {
        unsupported("trap without signal", args[1]);
        return 2;
    }
    for (int i = 2; args[i]; i++) {
        if (strcmp(args[i], "EXIT") == 0 || strcmp(args[i], "0") == 0) {
            free(g_trap_exit);
            g_trap_exit = xstrdup_range(args[1], strlen(args[1]));
            continue;
        }
        int sig = parse_signal(args[i]);
        if (sig < 0) {
            unsupported("trap signal", args[i]);
            return 2;
        }
        if (sig == SIGKILL || sig == SIGSTOP || sig == SIGILL || sig == SIGABRT ||
            sig == SIGBUS || sig == SIGFPE || sig == SIGSEGV || sig == SIGTRAP) {
            fprintf(stderr, "pureshell: trap: signal %s cannot be trapped here\n", args[i]);
            return 2;
        }
        set_trap_signal(sig, args[1]);
    }
    return 0;
}


/* ---- capability builtins (2026-12-18) -----------------------------------
 * test/[ read shift true false wait exec eval export. Each is deliberately
 * small; anything unimplemented says so instead of guessing. */

static int sh_true(char **args) { (void)args; return 0; }
static int sh_false(char **args) { (void)args; return 1; }

/* shift [N] - drop N positional parameters (default 1). */
static int sh_shift(char **args) {
    int n = (args[1] != NULL) ? atoi(args[1]) : 1;
    if (n < 0) { fprintf(stderr, "shift: %s: bad count\n", args[1]); return 2; }
    if (n > g_npos) n = g_npos;
    for (int k = 1; k <= n; k++) { free(g_pos[k]); g_pos[k] = NULL; }
    for (int k = n + 1; k <= g_npos; k++) g_pos[k - n] = g_pos[k];
    for (int k = g_npos - n + 1; k <= 9; k++) g_pos[k] = NULL;
    g_npos -= n;
    return 0;
}

/* read [-r] [NAME...] - one line from stdin. The last NAME gets the rest of
 * the line; with no NAME the line goes to REPLY. */
static int sh_read(char **args) {
    int raw = 0, i = 1;
    if (args[i] && strcmp(args[i], "-r") == 0) { raw = 1; i++; }
    char line[4096];
    if (!fgets(line, sizeof(line), stdin)) return 1;
    size_t len = strlen(line);
    while (len > 0 && (line[len - 1] == '\n' || line[len - 1] == '\r')) line[--len] = '\0';
    if (!raw) {
        char *out = line, *in = line;
        while (*in) {
            if (*in == '\\' && in[1]) { in++; *out++ = *in++; }
            else *out++ = *in++;
        }
        *out = '\0';
    }
    if (!args[i]) { return setenv("REPLY", line, 1) == 0 ? 0 : 1; }
    /* Split on IFS whitespace; the final name swallows the remainder. */
    char *rest = line;
    for (int k = i; args[k]; k++) {
        while (*rest == ' ' || *rest == '\t') rest++;
        char *val;
        if (args[k + 1] == NULL) {
            val = rest;
        } else {
            char *sep = rest;
            while (*sep && *sep != ' ' && *sep != '\t') sep++;
            if (*sep) *sep++ = '\0';
            val = rest;
            rest = sep;
        }
        if (setenv(args[k], val, 1) != 0) return 1;
        if (args[k + 1] == NULL) break;
    }
    return 0;
}

/* test / [ expression ] - file, string and integer primaries, !, ( ). */
static int test_eval(char **a, int n);

static int test_binary(const char *l, const char *op, const char *r) {
    if (!strcmp(op, "=") || !strcmp(op, "==")) return strcmp(l, r) == 0;
    if (!strcmp(op, "!=")) return strcmp(l, r) != 0;
    if (!strcmp(op, "<")) return strcmp(l, r) < 0;
    if (!strcmp(op, ">")) return strcmp(l, r) > 0;
    long li = strtol(l, NULL, 10), ri = strtol(r, NULL, 10);
    if (!strcmp(op, "-eq")) return li == ri;
    if (!strcmp(op, "-ne")) return li != ri;
    if (!strcmp(op, "-lt")) return li < ri;
    if (!strcmp(op, "-le")) return li <= ri;
    if (!strcmp(op, "-gt")) return li > ri;
    if (!strcmp(op, "-ge")) return li >= ri;
    fprintf(stderr, "test: %s: unknown operator\n", op);
    return -1;
}

static int test_unary(const char *op, const char *arg) {
    struct stat st;
    if (!strcmp(op, "-e")) return stat(arg, &st) == 0;
    if (!strcmp(op, "-f")) return stat(arg, &st) == 0 && S_ISREG(st.st_mode);
    if (!strcmp(op, "-d")) return stat(arg, &st) == 0 && S_ISDIR(st.st_mode);
    if (!strcmp(op, "-s")) return stat(arg, &st) == 0 && st.st_size > 0;
    if (!strcmp(op, "-r")) return access(arg, R_OK) == 0;
    if (!strcmp(op, "-w")) return access(arg, W_OK) == 0;
    if (!strcmp(op, "-x")) return access(arg, X_OK) == 0;
    if (!strcmp(op, "-z")) return arg[0] == '\0';
    if (!strcmp(op, "-n")) return arg[0] != '\0';
    fprintf(stderr, "test: %s: unknown operator\n", op);
    return -1;
}

static int test_eval(char **a, int n) {
    if (n == 0) return 0;
    if (!strcmp(a[0], "!") && n > 1) {
        int r = test_eval(a + 1, n - 1);
        return r < 0 ? r : !r;
    }
    if (n >= 2 && !strcmp(a[0], "(") && !strcmp(a[n - 1], ")"))
        return test_eval(a + 1, n - 2);
    if (n == 1) return a[0][0] != '\0';
    if (n == 2) return test_unary(a[0], a[1]);
    if (n == 3) return test_binary(a[0], a[1], a[2]);
    /* -a / -o chains, left to right (no precedence, like the classic). */
    for (int i = 1; i < n - 1; i++) {
        if (!strcmp(a[i], "-a") || !strcmp(a[i], "-o")) {
            int l = test_eval(a, i);
            int r = test_eval(a + i + 1, n - i - 1);
            if (l < 0 || r < 0) return -1;
            return a[i][1] == 'a' ? (l && r) : (l || r);
        }
    }
    fprintf(stderr, "test: extra argument: %s\n", a[3]);
    return -1;
}

static int sh_test(char **args) {
    int argc = 0;
    while (args[argc + 1]) argc++;
    char **a = args + 1;
    if (!strcmp(args[0], "[")) {
        if (argc == 0 || strcmp(a[argc - 1], "]") != 0) {
            fprintf(stderr, "[: missing ]\n");
            return 2;
        }
        argc--;
    }
    int r = test_eval(a, argc);
    return r < 0 ? 2 : (r ? 0 : 1);
}

static int sh_wait(char **args) {
    int rc = 0, st;
    pid_t r;
    if (args[1]) {
        pid_t p = (pid_t)atoi(args[1]);
        /* retry on EINTR: a trapped signal may interrupt the wait (2026-12-19) */
        do { r = waitpid(p, &st, 0); } while (r < 0 && errno == EINTR);
        if (r >= 0) rc = WIFEXITED(st) ? WEXITSTATUS(st) : 128 + WTERMSIG(st);
    } else {
        for (;;) {
            r = waitpid(-1, &st, 0);
            if (r < 0) { if (errno == EINTR) continue; break; }
            rc = WIFEXITED(st) ? WEXITSTATUS(st) : 128 + WTERMSIG(st);
        }
    }
    return rc;
}

static int sh_exec(char **args) {
    if (!args[1]) return 0;
    execvp(args[1], args + 1);
    fprintf(stderr, "exec: %s: %s\n", args[1], strerror(errno));
    return 127;
}

static int sh_eval(char **args) {
    char buf[MAX_LINE * 2];
    size_t len = 0;
    buf[0] = '\0';
    for (int i = 1; args[i]; i++) {
        size_t l = strlen(args[i]);
        if (len + l + 2 >= sizeof(buf)) { fprintf(stderr, "eval: command too long\n"); return 2; }
        if (i > 1) buf[len++] = ' ';
        memcpy(buf + len, args[i], l);
        len += l;
        buf[len] = '\0';
    }
    if (len == 0) return 0;
    return run_statement(buf);
}

/* export NAME=value - variables already live in the process environment
 * (assignment calls setenv), so this is mostly a compatibility spelling. */
static int sh_export(char **args) {
    int rc = 0;
    for (int i = 1; args[i]; i++) {
        char *eq = strchr(args[i], '=');
        if (!eq) continue;
        *eq = '\0';
        if (setenv(args[i], eq + 1, 1) != 0) rc = 1;
        *eq = '=';
    }
    return rc;
}

static const char *builtin_str[] = {
    "cd", "pwd", "exit", "uname", "ps", "kill", "sysctl", "unset", "set",
    "break", "continue", "return", "trap",
    "test", "[", "read", "shift", "true", "false", "wait", "exec", "eval", "export"
};

static int (*builtin_func[])(char **) = {
    &sh_cd, &sh_pwd, &sh_exit, &sh_uname, &sh_ps, &sh_kill, &sh_sysctl,
    &sh_unset, &sh_set, &sh_break, &sh_continue, &sh_return, &sh_trap,
    &sh_test, &sh_test, &sh_read, &sh_shift, &sh_true, &sh_false, &sh_wait,
    &sh_exec, &sh_eval, &sh_export
};

static int find_builtin(const char *name) {
    if (!name) return -1;
    for (size_t i = 0; i < sizeof(builtin_str) / sizeof(builtin_str[0]); i++) {
        if (strcmp(name, builtin_str[i]) == 0) return (int)i;
    }
    return -1;
}

/* ---- parsed command structures ------------------------------------------ */

typedef struct {
    char **argv;
    int argc;
    int acap;
    char **assigns;
    int nassign;
    int assigncap;
    int redir_fd[8];
    int redir_append[8];
    char *redir_file[8];
    int nredir;
    char *heredoc_body;      /* raw body text, or NULL */
    int heredoc_expand;      /* 1 unless delimiter was quoted */
} SimpleCmd;

typedef struct { SimpleCmd *v; int n; int cap; } Pipeline;
typedef struct { Pipeline pipe; int op_before; } SeqItem;
typedef struct { SeqItem *v; int n; int cap; } Seq;

enum { OP_NONE = 0, OP_SEMI = 1, OP_AND = 2, OP_OR = 3 };

static void simple_push_word(SimpleCmd *cmd, char *word) {
    /* leading NAME=value words before any command word are assignments */
    int is_assign = 0;
    if (cmd->argc == 0 && word) {
        const char *eq = strchr(word, '=');
        if (eq && eq != word) {
            is_assign = 1;
            for (const char *p = word; p < eq; p++) {
                if (!isalnum((unsigned char)*p) && *p != '_') { is_assign = 0; break; }
                if (p == word && isdigit((unsigned char)*p)) { is_assign = 0; break; }
            }
        }
    }
    if (is_assign) {
        if (cmd->nassign >= cmd->assigncap) {
            cmd->assigncap = cmd->assigncap ? cmd->assigncap * 2 : 4;
            cmd->assigns = realloc(cmd->assigns, sizeof(char *) * (size_t)cmd->assigncap);
            if (!cmd->assigns) _exit(EXIT_FAILURE);
        }
        cmd->assigns[cmd->nassign++] = word;
        return;
    }
    if (cmd->argc + 1 >= cmd->acap) {
        cmd->acap = cmd->acap ? cmd->acap * 2 : 8;
        cmd->argv = realloc(cmd->argv, sizeof(char *) * (size_t)cmd->acap);
        if (!cmd->argv) _exit(EXIT_FAILURE);
    }
    cmd->argv[cmd->argc++] = word;
    cmd->argv[cmd->argc] = NULL;
}

static void simple_add_redir(SimpleCmd *cmd, int fd, int append, char *file) {
    if (cmd->nredir >= 8) return;
    cmd->redir_fd[cmd->nredir] = fd;
    cmd->redir_append[cmd->nredir] = append;
    cmd->redir_file[cmd->nredir] = file;
    cmd->nredir++;
}

static void pipeline_push(Pipeline *p, SimpleCmd *cmd) {
    if (p->n >= p->cap) {
        p->cap = p->cap ? p->cap * 2 : 4;
        p->v = realloc(p->v, sizeof(SimpleCmd) * (size_t)p->cap);
        if (!p->v) _exit(EXIT_FAILURE);
    }
    p->v[p->n++] = *cmd;
    memset(cmd, 0, sizeof(*cmd));
}

static void seq_push(Seq *seq, Pipeline *pipe, int op_before) {
    if (seq->n >= seq->cap) {
        seq->cap = seq->cap ? seq->cap * 2 : 4;
        seq->v = realloc(seq->v, sizeof(SeqItem) * (size_t)seq->cap);
        if (!seq->v) _exit(EXIT_FAILURE);
    }
    seq->v[seq->n++] = (SeqItem){*pipe, op_before};
    memset(pipe, 0, sizeof(*pipe));
}

static Seq parse_tokens(TokenVec *tv, const char *src) {
    Seq seq = {0};
    Pipeline pipe = {0};
    SimpleCmd cur;
    memset(&cur, 0, sizeof(cur));
    int pending_op = OP_NONE;
    int i = 0;
    while (i < tv->n) {
        Token *tok = &tv->v[i];
        switch (tok->type) {
            case T_WORD:
                simple_push_word(&cur, tok->text);
                tok->text = NULL;
                i++;
                break;
            case T_GT: case T_GTGT: case T_LT: case T_EGT: case T_EGTGT: {
                int fd = (tok->type == T_LT) ? 0 : (tok->type == T_EGT || tok->type == T_EGTGT) ? 2 : 1;
                int append = (tok->type == T_GTGT || tok->type == T_EGTGT);
                i++;
                if (i < tv->n && tv->v[i].type == T_WORD) {
                    simple_add_redir(&cur, fd, append, tv->v[i].text);
                    tv->v[i].text = NULL;
                    i++;
                }
                break;
            }
            case T_HEREDOC: {
                /* First heredoc on a command wins; body is sliced from the
                 * source lines following the operator's line. The tokenizer
                 * already skipped the body, so following tokens resume after
                 * the delimiter line. */
                if (!cur.heredoc_body) {
                    const char *p = tok->text ? tok->text : "";
                    int strip = 0, quoted = 0;
                    if (*p == '\x01') { quoted = 1; p++; }
                    if (*p == '\x02') { strip = 1; p++; }
                    int body_start = tok->end;
                    int slen = (int)strlen(src);
                    while (body_start < slen && src[body_start] != '\n') body_start++;
                    if (body_start < slen) body_start++;
                    cur.heredoc_body = heredoc_body(src, body_start, p, strip);
                    cur.heredoc_expand = !quoted;
                }
                i++;
                break;
            }
            case T_PIPE:
                pipeline_push(&pipe, &cur);
                i++;
                break;
            case T_SEMI: case T_AND: case T_OR: {
                pipeline_push(&pipe, &cur);
                int op = (tok->type == T_SEMI) ? OP_SEMI : (tok->type == T_AND) ? OP_AND : OP_OR;
                seq_push(&seq, &pipe, pending_op);
                pending_op = op;
                i++;
                break;
            }
        }
    }
    pipeline_push(&pipe, &cur);
    if (pipe.n > 0 || seq.n == 0) seq_push(&seq, &pipe, pending_op);
    else free(pipe.v);
    return seq;
}

static void free_simple(SimpleCmd *cmd) {
    free(cmd->argv);
    free(cmd->assigns);
    for (int i = 0; i < cmd->nredir; i++) free(cmd->redir_file[i]);
    free(cmd->heredoc_body);
}

static void free_seq(Seq *seq) {
    for (int i = 0; i < seq->n; i++) {
        for (int j = 0; j < seq->v[i].pipe.n; j++) free_simple(&seq->v[i].pipe.v[j]);
        free(seq->v[i].pipe.v);
    }
    free(seq->v);
}

/* ---- execution ------------------------------------------------------------ */

static void apply_assignments(SimpleCmd *cmd) {
    for (int i = 0; i < cmd->nassign; i++) {
        char *eq = strchr(cmd->assigns[i], '=');
        if (!eq) continue;
        char *name = xstrdup_range(cmd->assigns[i], (size_t)(eq - cmd->assigns[i]));
        setenv(name, eq + 1, 1);
        free(name);
    }
}

/* Does the RAW word contain *, ? or [ outside quotes/escapes? Quoted glob
 * chars must stay literal, so this runs on the raw token, before expansion. */
static int word_has_unquoted_glob(const char *s) {
    int i = 0;
    while (s[i]) {
        char c = s[i];
        if (c == '\\' && s[i + 1]) { i += 2; continue; }
        if (c == '\'') { i++; while (s[i] && s[i] != '\'') i++; if (s[i]) i++; continue; }
        if (c == '"') {
            i++;
            while (s[i] && s[i] != '"') { if (s[i] == '\\' && s[i + 1]) i++; i++; }
            if (s[i]) i++;
            continue;
        }
        if (c == '*' || c == '?' || c == '[') return 1;
        i++;
    }
    return 0;
}

static int cmp_str(const void *a, const void *b) {
    return strcmp(*(char *const *)a, *(char *const *)b);
}

/* Match pattern's final component against one directory level (multi-level
 * patterns are not supported). Returns count, or 0 for no match,
 * in which case *out is untouched and the word stays literal (POSIX default). */
static int glob_matches(const char *pattern, char ***out) {
    const char *slash = strrchr(pattern, '/');
    const char *base = slash ? slash + 1 : pattern;
    char *dir;
    if (!slash) dir = xstrdup_range(".", 1);
    else if (slash == pattern) dir = xstrdup_range("/", 1);
    else dir = xstrdup_range(pattern, (size_t)(slash - pattern));
    DIR *d = opendir(dir);
    if (!d) { free(dir); return 0; }
    char **list = NULL;
    int n = 0, cap = 0;
    struct dirent *ent;
    while ((ent = readdir(d)) != NULL) {
        if (ent->d_name[0] == '.' && base[0] != '.') continue;
        if (fnmatch(base, ent->d_name, 0) != 0) continue;
        if (n >= cap) {
            cap = cap ? cap * 2 : 8;
            list = realloc(list, sizeof(char *) * (size_t)cap);
            if (!list) _exit(EXIT_FAILURE);
        }
        if (slash) {
            size_t need = strlen(dir) + 1 + strlen(ent->d_name) + 1;
            char *p = malloc(need);
            if (!p) _exit(EXIT_FAILURE);
            snprintf(p, need, "%s/%s", dir, ent->d_name);
            list[n++] = p;
        } else {
            list[n++] = xstrdup_range(ent->d_name, strlen(ent->d_name));
        }
    }
    closedir(d);
    free(dir);
    if (n == 0) { free(list); return 0; }
    qsort(list, (size_t)n, sizeof(char *), cmp_str);
    *out = list;
    return n;
}

static void argv_insert(SimpleCmd *cmd, int idx, char *word) {
    if (cmd->argc + 1 >= cmd->acap) {
        cmd->acap = cmd->acap ? cmd->acap * 2 : 8;
        cmd->argv = realloc(cmd->argv, sizeof(char *) * (size_t)cmd->acap);
        if (!cmd->argv) _exit(EXIT_FAILURE);
    }
    for (int k = cmd->argc; k > idx; k--) cmd->argv[k] = cmd->argv[k - 1];
    cmd->argv[idx] = word;
    cmd->argc++;
    cmd->argv[cmd->argc] = NULL;
}

static void expand_simple_words(SimpleCmd *cmd) {
    for (int i = 0; i < cmd->argc; i++) {
        int glob = word_has_unquoted_glob(cmd->argv[i]);
        char *expanded = expand_word(cmd->argv[i]);
        free(cmd->argv[i]);
        cmd->argv[i] = expanded;
        if (glob) {
            char **matches = NULL;
            int nm = glob_matches(expanded, &matches);
            if (nm > 0) {
                free(cmd->argv[i]);
                cmd->argv[i] = matches[0];
                for (int m = nm - 1; m >= 1; m--) argv_insert(cmd, i + 1, matches[m]);
                free(matches);
                i += nm - 1;
            }
        }
    }
    for (int i = 0; i < cmd->nassign; i++) {
        char *expanded = expand_word(cmd->assigns[i]);
        free(cmd->assigns[i]);
        cmd->assigns[i] = expanded;
    }
    for (int i = 0; i < cmd->nredir; i++) {
        char *expanded = expand_word(cmd->redir_file[i]);
        free(cmd->redir_file[i]);
        cmd->redir_file[i] = expanded;
    }
}

static int apply_redirs(SimpleCmd *cmd) {
    for (int i = 0; i < cmd->nredir; i++) {
        int fd = cmd->redir_fd[i];
        int flags = (fd == 0) ? O_RDONLY
                              : O_WRONLY | O_CREAT | (cmd->redir_append[i] ? O_APPEND : O_TRUNC);
        int ofd = open(cmd->redir_file[i], flags, 0644);
        if (ofd < 0) {
            perror(cmd->redir_file[i]);
            return -1;
        }
        if (ofd != fd) {
            dup2(ofd, fd);
            close(ofd);
        }
    }
    return 0;
}

static int wait_status(pid_t pid) {
    int status = 0;
    pid_t r;
    do {
        r = waitpid(pid, &status, WUNTRACED);
    } while ((r < 0 && errno == EINTR) || (r == pid && !WIFEXITED(status) && !WIFSIGNALED(status)));
    if (r < 0) return 1;
    if (WIFEXITED(status)) return WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return 128 + WTERMSIG(status);
    return 1;
}

static void reset_child_signals(void) {
    /* Ignored dispositions survive execve; the shell ignores SIGINT, so
     * children must reset it or Ctrl-C could never interrupt them. */
    signal(SIGINT, SIG_DFL);
    signal(SIGQUIT, SIG_DFL);
}

/* syscall() may be hidden by _POSIX_C_SOURCE on glibc/bionic; declare it. */
extern long syscall(long number, ...);

/* Create a readable fd positioned at the start of cmd's heredoc body
 * (expanded unless the delimiter was quoted), or -1 if there is no heredoc.
 * Uses memfd_create when available; falls back to an unlinked temp file
 * under TMPDIR. Body expansion uses expand_word (v1 approximation: quote
 * processing inside the body follows word rules, not literal heredoc rules). */
static int heredoc_feed_fd(SimpleCmd *cmd) {
    if (!cmd->heredoc_body) return -1;
    char *body = cmd->heredoc_expand ? expand_word(cmd->heredoc_body)
                                     : xstrdup_range(cmd->heredoc_body,
                                                     strlen(cmd->heredoc_body));
    int fd = -1;
#ifdef SYS_memfd_create
    fd = (int)syscall(SYS_memfd_create, "ps-heredoc", 0);
#endif
    if (fd < 0) {
        const char *tmp = getenv("TMPDIR");
        if (!tmp || !*tmp) tmp = "/tmp";
        char tmpl[512];
        snprintf(tmpl, sizeof(tmpl), "%s/ps-heredoc-XXXXXX", tmp);
        fd = mkstemp(tmpl);
        if (fd >= 0) unlink(tmpl);
    }
    if (fd < 0) { free(body); return -1; }
    size_t len = strlen(body), off = 0;
    while (off < len) {
        ssize_t w = write(fd, body + off, len - off);
        if (w <= 0) break;
        off += (size_t)w;
    }
    free(body);
    if (lseek(fd, 0, SEEK_SET) < 0) { close(fd); return -1; }
    return fd;
}

static int exec_simple_forked(SimpleCmd *cmd) {
    pid_t pid = fork();
    if (pid == 0) {
        reset_child_signals();
        apply_assignments(cmd);
        int hfd = heredoc_feed_fd(cmd);
        if (hfd >= 0) { dup2(hfd, STDIN_FILENO); close(hfd); }
        if (apply_redirs(cmd) != 0) _exit(1);
        int bi = find_builtin(cmd->argc > 0 ? cmd->argv[0] : NULL);
        if (bi >= 0) {
            int rc = builtin_func[bi](cmd->argv);
            fflush(stdout);
            _exit(rc);
        }
        execvp(cmd->argv[0], cmd->argv);
        fprintf(stderr, "%s: %s\n", cmd->argv[0], strerror(errno));
        _exit(127);
    }
    if (pid < 0) {
        perror("fork");
        return 1;
    }
    return wait_status(pid);
}

/* ---- user-defined functions --------------------------------------------- */
/* Bodies are raw source text and are re-parsed on each call (see the note on
 * run_statement). Functions execute in the current shell process, so cd and
 * variable assignments inside a body take effect for the caller, as in POSIX. */
#define MAX_FUNCS 32
static struct { char *name; char *body; } g_funcs[MAX_FUNCS];
static int g_nfuncs = 0;

static const char *func_lookup(const char *name) {
    for (int i = 0; i < g_nfuncs; i++) {
        if (strcmp(g_funcs[i].name, name) == 0) return g_funcs[i].body;
    }
    return NULL;
}

/* Returns 1 if defined/replaced, 0 if the table is full. */
static int define_func(const char *name, const char *body) {
    for (int i = 0; i < g_nfuncs; i++) {
        if (strcmp(g_funcs[i].name, name) == 0) {
            free(g_funcs[i].body);
            g_funcs[i].body = xstrdup_range(body, strlen(body));
            return 1;
        }
    }
    if (g_nfuncs >= MAX_FUNCS) return 0;
    g_funcs[g_nfuncs].name = xstrdup_range(name, strlen(name));
    g_funcs[g_nfuncs].body = xstrdup_range(body, strlen(body));
    g_nfuncs++;
    return 1;
}

/* -1 when argv[0] is not a function; otherwise the body's exit status.
 * Arguments become positional parameters for the duration of the call. */
static int call_function(SimpleCmd *cmd) {
    if (cmd->argc == 0) return -1;
    const char *body = func_lookup(cmd->argv[0]);
    if (!body) return -1;
    char *saved[10];
    int saved_n = g_npos;
    for (int k = 1; k <= 9; k++) {
        saved[k] = g_pos[k];
        g_pos[k] = NULL;
    }
    g_npos = 0;
    for (int a = 1; a < cmd->argc && g_npos < 9; a++) {
        g_pos[++g_npos] = xstrdup_range(cmd->argv[a], strlen(cmd->argv[a]));
    }
    g_func_depth++;
    g_returning = 0;
    g_func_depth++;
    int rc = run_statement(body);
    if (g_returning) rc = g_return_status;   /* `return N` inside the body */
    g_returning = 0;
    g_func_depth--;
    for (int k = 1; k <= 9; k++) { free(g_pos[k]); g_pos[k] = saved[k]; }
    g_npos = saved_n;
    return rc;
}

static int exec_simple_single(SimpleCmd *cmd) {
    expand_simple_words(cmd);
    if (cmd->argc == 0) {
        /* Truly empty command (e.g. trailing ';'): preserve $? — resetting to
         * 0 here made sliced while-conditions (`[ $i -lt 2 ];`) always true. */
        if (cmd->nassign == 0 && cmd->nredir == 0) return g_last_status;
        /* assignment-only or redirection-only command */
        int saved[3];
        int have_saved = 0;
        for (int fd = 0; fd < 3; fd++) {
            saved[fd] = dup(fd);
            if (saved[fd] >= 0) have_saved = 1;
        }
        apply_assignments(cmd);
        int rc = (apply_redirs(cmd) == 0) ? 0 : 1;
        if (have_saved) {
            for (int fd = 0; fd < 3; fd++) {
                if (saved[fd] >= 0) { dup2(saved[fd], fd); close(saved[fd]); }
            }
        }
        return rc;
    }

    int fn = call_function(cmd);
    if (fn >= 0) return fn;

    int bi = find_builtin(cmd->argv[0]);
    if (bi < 0) {
        return exec_simple_forked(cmd);
    }

    /* builtin in-process so cd/exit take effect; apply redirs temporarily */
    int saved[3];
    for (int fd = 0; fd < 3; fd++) saved[fd] = dup(fd);
    apply_assignments(cmd);
    if (apply_redirs(cmd) != 0) {
        for (int fd = 0; fd < 3; fd++) {
            if (saved[fd] >= 0) { dup2(saved[fd], fd); close(saved[fd]); }
        }
        return 1;
    }
    int hfd = heredoc_feed_fd(cmd);
    if (hfd >= 0) { dup2(hfd, STDIN_FILENO); close(hfd); }
    int rc = builtin_func[bi](cmd->argv);
    fflush(stdout);
    for (int fd = 0; fd < 3; fd++) {
        if (saved[fd] >= 0) { dup2(saved[fd], fd); close(saved[fd]); }
    }
    return rc;
}

static int exec_pipeline(Pipeline *p) {
    /* Empty pipeline (e.g. trailing ';' in a sliced condition/body) must not
     * reset the exit status — an empty command leaves $? unchanged in POSIX. */
    if (p->n == 0) return g_last_status;
    if (p->n == 1) return exec_simple_single(&p->v[0]);

    int (*pipes)[2] = malloc(sizeof(int[2]) * (size_t)(p->n - 1));
    pid_t *pids = malloc(sizeof(pid_t) * (size_t)p->n);
    if (!pipes || !pids) _exit(EXIT_FAILURE);
    for (int i = 0; i < p->n - 1; i++) {
        if (pipe(pipes[i]) != 0) { perror("pipe"); _exit(1); }
    }

    for (int i = 0; i < p->n; i++) {
        pid_t pid = fork();
        if (pid == 0) {
            if (i > 0) dup2(pipes[i - 1][0], STDIN_FILENO);
            if (i < p->n - 1) dup2(pipes[i][1], STDOUT_FILENO);
            for (int j = 0; j < p->n - 1; j++) { close(pipes[j][0]); close(pipes[j][1]); }
            reset_child_signals();
            SimpleCmd *cmd = &p->v[i];
            expand_simple_words(cmd);
            apply_assignments(cmd);
            int hfd = heredoc_feed_fd(cmd);
            if (hfd >= 0) { dup2(hfd, STDIN_FILENO); close(hfd); }
            if (apply_redirs(cmd) != 0) _exit(1);
            if (cmd->argc == 0) _exit(0);
            int bi = find_builtin(cmd->argv[0]);
            if (bi >= 0) {
                int rc = builtin_func[bi](cmd->argv);
                fflush(stdout);
                _exit(rc);
            }
            execvp(cmd->argv[0], cmd->argv);
            fprintf(stderr, "%s: %s\n", cmd->argv[0], strerror(errno));
            _exit(127);
        }
        pids[i] = pid;
    }
    for (int i = 0; i < p->n - 1; i++) { close(pipes[i][0]); close(pipes[i][1]); }

    int status = 0;
    for (int i = 0; i < p->n; i++) {
        int st = (pids[i] > 0) ? wait_status(pids[i]) : 1;
        if (i == p->n - 1) status = st;
    }
    free(pipes);
    free(pids);
    return status;
}

/* `! pipeline` negation: a leading standalone "!" word on the first command
 * of a pipeline inverts its exit status. Returns 1 if negated. */
static int strip_negation(Pipeline *p) {
    if (p->n == 0) return 0;
    SimpleCmd *c = &p->v[0];
    if (c->argc == 0 || !c->argv[0] || strcmp(c->argv[0], "!") != 0) return 0;
    free(c->argv[0]);
    for (int k = 1; k < c->argc; k++) c->argv[k - 1] = c->argv[k];
    c->argc--;
    c->argv[c->argc] = NULL;
    return 1;
}

static int execute_line(const char *line) {
    int uq = 0;
    TokenVec tv = tokenize(line, &uq);
    if (uq) {  /* batch 2/3: unterminated quote or substitution — nothing executes */
        free_tokens(&tv);
        syntax_unterminated(uq);
        return 2;
    }
    if (tv.n == 0) {
        free_tokens(&tv);
        return g_last_status;
    }
    Seq seq = parse_tokens(&tv, line);
    free_tokens(&tv);

    for (int i = 0; i < seq.n; i++) {
        int op = seq.v[i].op_before;
        int run = (op == OP_NONE || op == OP_SEMI) ||
                  (op == OP_AND && g_last_status == 0) ||
                  (op == OP_OR && g_last_status != 0);
        if (run && g_returning) break;
        if (run) {
            int negated = strip_negation(&seq.v[i].pipe);
            if (seq.v[i].pipe.n > 0 && seq.v[i].pipe.v[0].argc == 0 && negated) {
                fprintf(stderr, "pureshell: !: expected command\n");
                g_last_status = 2;
            } else {
                g_last_status = exec_pipeline(&seq.v[i].pipe);
                if (negated) g_last_status = (g_last_status == 0) ? 1 : 0;
            }
            run_pending_traps();  /* deferred signal traps run between statements (2026-12-19) */
        }
    }
    int rc = g_last_status;
    free_seq(&seq);
    return rc;
}

/* ---- compound statements -------------------------------------------------- */
/* Bodies are sliced raw source text and re-parsed on each execution (see
 * run_statement). Cost: a loop re-tokenizes its body per iteration —
 * O(iterations x body length). Acceptable for ordinary scripts; a known cost
 * for tight loops, not a defect. Bodies may call `exit`, which terminates the
 * shell process (POSIX behaviour), including from inside a loop. */

static int tok_kw(TokenVec *tv, int i, const char *w) {
    return i >= 0 && i < tv->n && tv->v[i].type == T_WORD &&
           tv->v[i].text && strcmp(tv->v[i].text, w) == 0;
}

static int tok_depth_delta(TokenVec *tv, int i) {
    if (tok_kw(tv, i, "if") || tok_kw(tv, i, "while") || tok_kw(tv, i, "until") ||
        tok_kw(tv, i, "for") || tok_kw(tv, i, "case") || tok_kw(tv, i, "{")) return 1;
    if (tok_kw(tv, i, "fi") || tok_kw(tv, i, "done") || tok_kw(tv, i, "esac") ||
        tok_kw(tv, i, "}")) return -1;
    return 0;
}

/* Net nesting of the statement text: >0 means it needs more lines. */
static int compound_balance(TokenVec *tv) {
    int d = 0;
    for (int i = 0; i < tv->n; i++) d += tok_depth_delta(tv, i);
    return d;
}

/* Raw source between two token positions (half-open offsets, see Token). */
static char *slice_text(const char *src, int a, int b) {
    if (b < a) b = a;
    return xstrdup_range(src + a, (size_t)(b - a));
}

/* Keyword at nesting depth 0 (nested if/while bodies do not match). */
static int find_kw0(TokenVec *tv, int from, const char *w) {
    int d = 0;
    for (int i = from; i < tv->n; i++) {
        if (d == 0 && tok_kw(tv, i, w)) return i;
        d += tok_depth_delta(tv, i);
    }
    return -1;
}

/* Slice [after token a .. before token b) as raw text, converting unquoted
 * newlines to ';': a newline separates commands, and bodies are re-parsed by
 * the line-oriented executor. Quoted newlines stay literal. */
static char *between(TokenVec *tv, const char *src, int a, int b) {
    int from = tv->v[a].end;
    int to = b < tv->n ? tv->v[b].start : (int)strlen(src);
    char *out = slice_text(src, from, to);
    char q = 0;
    for (int i = 0; out[i]; i++) {
        char c = out[i];
        if (c == '\\' && out[i + 1]) { i++; continue; }
        if (q) { if (c == q) q = 0; continue; }
        if (c == '\'' || c == '"' || c == '`') { q = c; continue; }
        if (c == '\n') out[i] = ';';
    }
    return out;
}

/* while COND; do BODY; done  (until inverts the condition) */
static int exec_while(const char *text, TokenVec *tv, int until) {
    int d = find_kw0(tv, 1, "do");
    int z = find_kw0(tv, 1, "done");
    if (d < 0 || z < 0 || z < d) {
        fprintf(stderr, "pureshell: %s: missing do/done\n", until ? "until" : "while");
        return 2;
    }
    char *cond = between(tv, text, 0, d);
    char *body = between(tv, text, d, z);
    int rc = 0;
    g_loop_depth++;
    for (;;) {
        int cs = run_statement(cond);
        if (until) cs = (cs == 0) ? 1 : 0;
        if (cs != 0) break;
        rc = run_statement(body);
        if (g_returning) break;
        if (g_break > 0) { g_break--; break; }
        if (g_continue > 0) { g_continue--; continue; }
    }
    g_loop_depth--;
    free(cond);
    free(body);
    return rc;
}

/* for NAME in W1 W2 ...; do BODY; done  (word list expanded once, then fields iterated) */
static int exec_for(const char *text, TokenVec *tv) {
    int d = find_kw0(tv, 1, "do");
    int z = find_kw0(tv, 1, "done");
    if (tv->n < 2 || d < 0 || z < 0 || z < d) {
        fprintf(stderr, "pureshell: for: expected `for NAME in WORDS; do ...; done`\n");
        return 2;
    }
    char *name = xstrdup_range(tv->v[1].text, strlen(tv->v[1].text));
    int in_i = tok_kw(tv, 2, "in") ? 2 : -1;
    if (in_i < 0) { free(name); fprintf(stderr, "pureshell: for: missing in\n"); return 2; }
    char *words = between(tv, text, in_i, d);   /* raw word list text */
    /* Trim the separator before `do`: the raw slice ends with "; " (or a
     * newline already converted to ';'), which would otherwise attach to the
     * last word ("b;" instead of "b"). Only trailing chars are trimmed, so a
     * quoted trailing ';' inside the last word (slice ends with '"') is safe. */
    size_t wlen = strlen(words);
    while (wlen > 0 && (words[wlen - 1] == ' ' || words[wlen - 1] == '\t' ||
                        words[wlen - 1] == ';')) {
        words[--wlen] = '\0';
    }
    char *body = between(tv, text, d, z);
    /* Expand the list once, then iterate the fields. */
    char *expanded = expand_word(words);
    int rc = 0;
    g_loop_depth++;
    char *save = expanded, *tok;
    for (tok = strtok_r(expanded, " \t\n", &save); tok; tok = strtok_r(NULL, " \t\n", &save)) {
        setenv(name, tok, 1);
        rc = run_statement(body);
        if (g_returning) break;
        if (g_break > 0) { g_break--; break; }
        if (g_continue > 0) { g_continue--; continue; }
    }
    g_loop_depth--;
    free(expanded);
    free(words);
    free(body);
    free(name);
    return rc;
}

/* case WORD in PATTERN) BODY ;; ... esac — pattern matching via fnmatch,
 * alternatives split on unquoted |. BODY is sliced raw text re-parsed by
 * run_statement. `;&` fallthrough is not supported. */
static int case_matches(const char *pat_raw, const char *value) {
    const char *p = pat_raw;
    if (*p == '(') p++;  /* optional leading '(' before pattern */
    char *copy = xstrdup_range(p, strlen(p));
    /* trim trailing spaces */
    size_t cl = strlen(copy);
    while (cl > 0 && (copy[cl - 1] == ' ' || copy[cl - 1] == '\t')) copy[--cl] = '\0';
    char *save = copy, *alt;
    int matched = 0;
    for (alt = strtok_r(copy, "|", &save); alt && !matched; alt = strtok_r(NULL, "|", &save)) {
        char *expanded = expand_word(alt);
        if (fnmatch(expanded, value, 0) == 0) matched = 1;
        free(expanded);
    }
    free(copy);
    return matched;
}

static int exec_case(const char *text, TokenVec *tv) {
    if (tv->n < 3 || !tok_kw(tv, 2, "in")) {
        fprintf(stderr, "pureshell: case: expected `case WORD in ... esac`\n");
        return 2;
    }
    char *value = expand_word(tv->v[1].text);
    int rc = 0;
    int i = 3;
    while (i < tv->n && !tok_kw(tv, i, "esac")) {
        /* pattern: tokens up to and including the first ending in ')' */
        int pstart = tv->v[i].start;
        int j = i;
        while (j < tv->n) {
            Token *t = &tv->v[j];
            if (t->type == T_WORD && t->text && t->text[0] &&
                t->text[strlen(t->text) - 1] == ')') break;
            if (t->type == T_SEMI) break;  /* malformed; bail loudly below */
            j++;
        }
        if (j >= tv->n || tv->v[j].type != T_WORD) {
            fprintf(stderr, "pureshell: case: missing ) after pattern\n");
            free(value);
            return 2;
        }
        int pend = tv->v[j].end - 1;  /* exclude ')' */
        char *pat = slice_text(text, pstart, pend);
        /* body: tokens after ')' until ';;' or esac */
        int k = j + 1, body_end = -1, next = -1;
        while (k < tv->n) {
            if (tok_kw(tv, k, "esac")) { body_end = k; next = k; break; }
            if (tv->v[k].type == T_SEMI && k + 1 < tv->n &&
                tv->v[k + 1].type == T_SEMI) { body_end = k; next = k + 2; break; }
            k++;
        }
        if (body_end < 0) {
            fprintf(stderr, "pureshell: case: missing ;; or esac\n");
            free(pat); free(value);
            return 2;
        }
        if (case_matches(pat, value)) {
            char *body = between(tv, text, j, body_end);
            rc = run_statement(body);
            free(body);
            free(pat);
            free(value);
            return rc;
        }
        free(pat);
        i = next;
    }
    free(value);
    return rc;
}

/* if COND; then A; [elif ...] [else B;] fi */
static int exec_if(const char *text, TokenVec *tv) {
    int t = find_kw0(tv, 1, "then");
    int fi = find_kw0(tv, 1, "fi");
    if (t < 0 || fi < 0 || fi < t) {
        fprintf(stderr, "pureshell: if: missing then/fi\n");
        return 2;
    }
    char *cond = between(tv, text, 0, t);
    int status = run_statement(cond);
    free(cond);

    int e = find_kw0(tv, t + 1, "else");
    int el = find_kw0(tv, t + 1, "elif");
    int split = (el >= 0) ? el : e;
    char *a = between(tv, text, t, split < 0 ? fi : split);
    int rc = 0;
    if (status == 0) {
        rc = run_statement(a);
    } else if (split >= 0 && el >= 0) {
        /* rewrite `elif COND; then BODY` as a nested `if COND; then BODY fi` */
        char *rest = between(tv, text, split, fi);
        StrBuf sb = {0};
        sb_puts(&sb, "if ");
        sb_puts(&sb, rest);
        sb_puts(&sb, " fi");
        char *nested = sb_finish(&sb);
        rc = run_statement(nested);
        free(nested);
        free(rest);
    } else if (split >= 0) {
        char *b = between(tv, text, split, fi);
        rc = run_statement(b);
        free(b);
    }
    free(a);
    return rc;
}

/* name() { BODY }  or  function name { BODY }; returns 1 if it was a definition */
static int try_define_func(const char *text, TokenVec *tv, int *end_tok) {
    int ni = tok_kw(tv, 0, "function") ? 1 : 0;
    if (ni >= tv->n) return 0;
    Token *nm = &tv->v[ni];
    if (nm->type != T_WORD || !nm->text) return 0;
    char name[128];
    size_t len = strlen(nm->text);
    if (ni == 1) {
        snprintf(name, sizeof(name), "%s", nm->text);
    } else if (len > 2 && strcmp(nm->text + len - 2, "()") == 0) {
        size_t n = len - 2;
        if (n >= sizeof(name)) return 0;
        memcpy(name, nm->text, n);
        name[n] = '\0';
    } else {
        return 0;
    }
    int b = ni + 1;
    if (!tok_kw(tv, b, "{")) return 0;
    int e = find_kw0(tv, b + 1, "}");
    if (e < 0) {
        fprintf(stderr, "pureshell: %s: missing }\n", name);
        return 1;
    }
    char *body = between(tv, text, b, e);
    define_func(name, body);
    free(body);
    if (end_tok) *end_tok = e;
    return 1;
}

/* Top-level entry for one statement: compound forms, function definitions,
 * and (falling through) the ordinary pipeline path in execute_line(). */
static int run_statement(const char *text) {
    int uq = 0;
    TokenVec tv = tokenize(text, &uq);
    int rc;
    if (uq) { free_tokens(&tv); syntax_unterminated(uq); return 2; }  /* batch 2/3 */
    if (tv.n == 0) { free_tokens(&tv); return g_last_status; }
    /* Compound after ';' (e.g. `i=0; while ...`): execute the prefix as an
     * ordinary line, then recurse on the suffix starting at the compound.
     * Only depth-0 compound starts preceded by ';' split; nested bodies and
     * the statement-start dispatch below are unaffected. */
    {
        int depth = 0;
        for (int i = 1; i < tv.n; i++) {
            int is_compound = tok_kw(&tv, i, "if") || tok_kw(&tv, i, "while") ||
                tok_kw(&tv, i, "until") || tok_kw(&tv, i, "for") ||
                tok_kw(&tv, i, "case") || tok_kw(&tv, i, "{") ||
                tok_kw(&tv, i, "function");
            if (!is_compound && tv.v[i].type == T_WORD && tv.v[i].text) {
                size_t nl = strlen(tv.v[i].text);
                if (nl > 2 && strcmp(tv.v[i].text + nl - 2, "()") == 0 &&
                    tok_kw(&tv, i + 1, "{")) is_compound = 1;
            }
            if (depth == 0 && tv.v[i - 1].type == T_SEMI && is_compound) {
                int split = tv.v[i].start;
                char *prefix = slice_text(text, 0, (size_t)split);
                char *suffix = slice_text(text, split, (int)strlen(text));
                free_tokens(&tv);
                int prc = execute_line(prefix);
                free(prefix);
                if (g_returning) { free(suffix); g_last_status = prc; return prc; }
                int src = run_statement(suffix);
                free(suffix);
                return src;
            }
            depth += tok_depth_delta(&tv, i);
        }
    }
    if (tok_kw(&tv, 0, "if")) rc = exec_if(text, &tv);
    else if (tok_kw(&tv, 0, "while")) rc = exec_while(text, &tv, 0);
    else if (tok_kw(&tv, 0, "until")) rc = exec_while(text, &tv, 1);
    else if (tok_kw(&tv, 0, "for")) rc = exec_for(text, &tv);
    else if (tok_kw(&tv, 0, "case")) rc = exec_case(text, &tv);
    else if (tok_kw(&tv, 0, "{")) {
        int e = find_kw0(&tv, 1, "}");
        if (e < 0) { fprintf(stderr, "pureshell: { : missing }\n"); rc = 2; }
        else {
            char *body = between(&tv, text, 0, e);
            rc = run_statement(body);
            free(body);
        }
    } else if (tok_kw(&tv, 0, "}") || tok_kw(&tv, 0, "then") || tok_kw(&tv, 0, "do") ||
               tok_kw(&tv, 0, "fi") || tok_kw(&tv, 0, "done") || tok_kw(&tv, 0, "else")) {
        fprintf(stderr, "pureshell: syntax error near %s\n", tv.v[0].text);
        rc = 2;
    } else {
        int end_tok = -1;
        if (try_define_func(text, &tv, &end_tok)) {
            /* Definition consumed up to its closing brace; anything after a
             * following ';' (e.g. a call on the same line) runs as its own
             * statement, recursing so compounds/calls dispatch normally. */
            char *suffix = NULL;
            if (end_tok + 1 < tv.n && tv.v[end_tok + 1].type == T_SEMI &&
                end_tok + 2 < tv.n) {
                suffix = slice_text(text, tv.v[end_tok + 2].start, (int)strlen(text));
            }
            free_tokens(&tv);
            if (suffix) {
                int src = run_statement(suffix);
                free(suffix);
                g_last_status = src;
                return src;
            }
            g_last_status = 0;
            return 0;
        }
        rc = execute_line(text);
    }
    free_tokens(&tv);
    g_last_status = rc;
    return rc;
}

/* ---- line reading --------------------------------------------------------- */

/* Chunk-wise reader with leftover handling.
 * Canonical PTY mode: a line arrives on '\n', or as a partial chunk when
 * Ctrl-D (VEOF) flushes the buffer. getline() would block forever on that
 * partial chunk waiting for a newline that Ctrl-D just consumed, so:
 *  - read() == 0 with an empty buffer  -> EOF at prompt: exit (return NULL)
 *  - chunk without '\n'                 -> poll briefly; if no more data
 *                                          follows, treat it as a complete
 *                                          line (the Ctrl-D flush case)
 *  - '\n' inside a chunk                -> return up to it, keep the rest
 * A literal 0x04 byte (raw/latch delivery) is treated like EOF above. */
static char *read_line(void) {
    static char leftover[256];
    static size_t leftover_len = 0;
    char *line = NULL;
    size_t len = 0, cap = 0;

    for (;;) {
        if (leftover_len > 0) {
            size_t i = 0;
            while (i < leftover_len && leftover[i] != '\n' && leftover[i] != '\r') i++;
            if (i < leftover_len) {
                if (len + i + 1 > cap)cap = (len + i + 1) * 2, line = realloc(line, cap);
                if (!line) _exit(EXIT_FAILURE);
                memcpy(line + len, leftover, i); len += i;
                line[len] = '\0';
                memmove(leftover, leftover + i + 1, leftover_len - i - 1);
                leftover_len -= i + 1;
                return line;
            }
            if (len + leftover_len + 1 > cap)cap = (len + leftover_len + 1) * 2, line = realloc(line, cap);
            if (!line) _exit(EXIT_FAILURE);
            memcpy(line + len, leftover, leftover_len); len += leftover_len;
            leftover_len = 0;
        }
        char buf[128];
        ssize_t n = read(STDIN_FILENO, buf, sizeof(buf));
        if (n < 0) {
            if (errno == EINTR) continue;
            free(line); return NULL;
        }
        if (n == 0) { /* EOF: Ctrl-D at empty prompt, or hangup */
            if (len == 0) { free(line); return NULL; }
            break;
        }
        /* A literal Ctrl-D byte in the data acts as EOF for this chunk. */
        ssize_t term = -1;
        for (ssize_t i = 0; i < n; i++) if (buf[i] == '\004') { term = i; break; }
        int had_eof_byte = (term >= 0);
        if (had_eof_byte) n = term;
        if (n == 0 && had_eof_byte) {
            if (len == 0) { free(line); return NULL; }
            break;
        }
        memcpy(leftover, buf, n); leftover_len = (size_t)n;
        if (had_eof_byte) break; /* flush: deliver buffered line w/o newline */
        /* If this chunk had no newline, it is either more of a long line
         * arriving in pieces (already whole in canonical mode) or a Ctrl-D
         * flush. Peek: no data within 200ms => complete line. */
        struct pollfd pfd = { .fd = STDIN_FILENO, .events = POLLIN };
        if (memchr(buf, '\n', n) == NULL && poll(&pfd, 1, 200) == 0) break;
    }
    if (leftover_len > 0) {
        if (len + leftover_len + 1 > cap)cap = (len + leftover_len + 1) * 2, line = realloc(line, cap);
        if (!line) _exit(EXIT_FAILURE);
        memcpy(line + len, leftover, leftover_len); len += leftover_len;
        leftover_len = 0;
    }
    if (!line) { line = malloc(1); if (!line) _exit(EXIT_FAILURE); }
    line[len] = '\0';
    return line;
}

/* ---- main loop ------------------------------------------------------------ */

/* Collect continuation lines until compound keywords balance. A newline is a
 * statement separator, so joined lines use ';'. Interactive continuation has
 * no PS2 prompt in v1 (the body is executed once complete). */
/* Is the terminating delimiter line for this heredoc token present in text? */
static int heredoc_terminated(const char *text, Token *tok) {
    const char *p = tok->text ? tok->text : "";
    int strip = 0;
    if (*p == '\x01') p++;
    if (*p == '\x02') { strip = 1; p++; }
    int len = (int)strlen(text);
    int i = tok->end;
    while (i < len && text[i] != '\n') i++;
    if (i >= len) return 0;  /* no body line yet */
    i++;
    while (i < len) {
        int eol = i;
        while (eol < len && text[eol] != '\n') eol++;
        if (heredoc_line_is_delim(text, i, eol, p, strip)) return 1;
        i = (eol < len) ? eol + 1 : eol;
    }
    return 0;
}

static int heredoc_pending(const char *text, TokenVec *tv) {
    for (int i = 0; i < tv->n; i++) {
        if (tv->v[i].type == T_HEREDOC && !heredoc_terminated(text, &tv->v[i])) return 1;
    }
    return 0;
}

static char *collect_statement(char *first) {
    StrBuf sb = {0};
    sb_puts(&sb, first);
    free(first);
    for (;;) {
        char *buf = sb_finish(&sb);
        int uq = 0;
        /* uq deliberately ignored here: this pass only answers the
         * balance/heredoc question. An unterminated quote is reported when
         * the collected statement reaches run_statement()/execute_line(). */
        TokenVec tv = tokenize(buf, &uq);
        int bal = compound_balance(&tv);
        int pend = heredoc_pending(buf, &tv);
        free_tokens(&tv);
        if (!pend && bal <= 0) return buf;
        sb.buf = buf; sb.len = strlen(buf); sb.cap = sb.len + 1;
        char *more = read_line();
        if (!more) return sb_finish(&sb);
        /* Heredoc body lines join verbatim with '\n'; compound continuation
         * lines join with ';' (newline is only a separator there). */
        sb_puts(&sb, pend ? "\n" : ";");
        sb_puts(&sb, more);
        free(more);
    }
}

static void shell_loop(void) {
    signal(SIGINT, SIG_IGN);  /* Shell ignores Ctrl-C */

    for (;;) {
        /* Prompt only on a TTY: piped stdin is script mode, and a prompt
         * there pollutes captured stdout (and breaks empty-output cases
         * when two prompts concatenate on one harness line). */
        if (isatty(STDIN_FILENO)) {
            printf("$ ");
            fflush(stdout);
        }
        char *line = read_line();
        if (!line) break;
        char *stmt = collect_statement(line);
        run_statement(stmt);
        free(stmt);
        run_pending_traps();  /* signals that arrived during read_line fire here */
        if (g_returning) g_returning = 0;  /* stray return outside a function */
    }
}

int main(int argc, char **argv) {
    /* -c CMD: run one command string, exit with its status (one-shot embed use).
     * FILE:   run the script from that file on stdin.
     * neither: interactive/served-from-stdin loop (PTY mode). */
    if (argc >= 3 && strcmp(argv[1], "-c") == 0) {
        signal(SIGINT, SIG_IGN);
        int rc = run_statement(argv[2]);
        run_pending_traps();
        run_exit_trap();
        return rc;
    }
    if (argc >= 2) {
        FILE *f = fopen(argv[1], "r");
        if (!f) {
            fprintf(stderr, "pureshell: %s: %s\n", argv[1], strerror(errno));
            return 127;
        }
        if (dup2(fileno(f), STDIN_FILENO) < 0) return 127;
        fclose(f);
    }
    shell_loop();
    run_pending_traps();
    run_exit_trap();
    return g_last_status;
}
