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
 * uname, ps (via /proc), kill, sysctl. Not a full POSIX shell.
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
#include <sys/utsname.h>

#define MAX_LINE 4096
#define MAX_ARGS 128

static int g_last_status = 0;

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
static char *capture_command(const char *cmd);

/* ---- arithmetic expansion ---------------------------------------------- */

static const char *g_arith_s;
static int g_arith_i;

static void arith_skip_spaces(void) {
    while (g_arith_s[g_arith_i] && isspace((unsigned char)g_arith_s[g_arith_i])) g_arith_i++;
}

static int arith_expr(void);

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
    if (c == '-') { g_arith_i++; return -arith_factor(); }
    if (c == '+') { g_arith_i++; return arith_factor(); }
    if (isdigit((unsigned char)c)) {
        int v = 0;
        while (isdigit((unsigned char)g_arith_s[g_arith_i])) {
            v = v * 10 + (g_arith_s[g_arith_i++] - '0');
        }
        return v;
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
    if (c) g_arith_i++;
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

static int arith_expr(void) {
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
static int find_matching_paren(const char *s, int i, int mode) {
    int depth = (mode == 2) ? 2 : 1;
    int j = i + (mode == 2 ? 3 : 2);
    while (s[j]) {
        char c = s[j];
        if (c == '\\' && s[j + 1]) { j += 2; continue; }
        if (c == '\'') {
            j++;
            while (s[j] && s[j] != '\'') j++;
            if (s[j]) j++;
            continue;
        }
        if (c == '"') {
            j++;
            while (s[j] && s[j] != '"') {
                if (s[j] == '\\' && s[j + 1]) j++;
                j++;
            }
            if (s[j]) j++;
            continue;
        }
        if (c == '`') {
            j++;
            while (s[j] && s[j] != '`') {
                if (s[j] == '\\' && s[j + 1]) j++;
                j++;
            }
            if (s[j]) j++;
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

static void append_dollar(StrBuf *out, const char *s, int *pi) {
    int i = *pi;
    char next = s[i + 1];
    if (next == '(' && s[i + 2] == '(') {
        int close = find_matching_paren(s, i, 2);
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
        int close = find_matching_paren(s, i, 1);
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
        char *name = xstrdup_range(s + i + 2, (size_t)(j - (i + 2)));
        const char *val = getenv(name);
        if (val) sb_puts(out, val);
        free(name);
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
    if (isdigit((unsigned char)next)) { *pi = i + 2; return; }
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

enum TokType { T_WORD, T_SEMI, T_AND, T_OR, T_PIPE, T_GT, T_GTGT, T_LT, T_EGT, T_EGTGT };

typedef struct { int type; char *text; } Token;

typedef struct { Token *v; int n; int cap; } TokenVec;

static void tok_push(TokenVec *tv, int type, char *text) {
    if (tv->n >= tv->cap) {
        tv->cap = tv->cap ? tv->cap * 2 : 16;
        tv->v = realloc(tv->v, sizeof(Token) * (size_t)tv->cap);
        if (!tv->v) _exit(EXIT_FAILURE);
    }
    tv->v[tv->n++] = (Token){type, text};
}

static TokenVec tokenize(const char *s) {
    TokenVec tv = {0};
    int i = 0;
    while (s[i]) {
        char c = s[i];
        if (c == ' ' || c == '\t' || c == '\r' || c == '\n') { i++; continue; }
        if (c == ';') { tok_push(&tv, T_SEMI, NULL); i++; continue; }
        if (c == '|') {
            if (s[i + 1] == '|') { tok_push(&tv, T_OR, NULL); i += 2; }
            else { tok_push(&tv, T_PIPE, NULL); i++; }
            continue;
        }
        if (c == '&' && s[i + 1] == '&') { tok_push(&tv, T_AND, NULL); i += 2; continue; }
        if (c == '>') {
            if (s[i + 1] == '>') { tok_push(&tv, T_GTGT, NULL); i += 2; }
            else { tok_push(&tv, T_GT, NULL); i++; }
            continue;
        }
        if (c == '<') { tok_push(&tv, T_LT, NULL); i++; continue; }
        if (c == '2' && s[i + 1] == '>') {
            if (s[i + 2] == '>') { tok_push(&tv, T_EGTGT, NULL); i += 3; }
            else { tok_push(&tv, T_EGT, NULL); i += 2; }
            continue;
        }

        /* word: collect RAW text (quotes/$ constructs preserved) so
         * expansion happens at execution time in expand_word(). Only the
         * scanning skips over quoted/substituted spans to find boundaries. */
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
                continue;
            }
            if (ch == '"') {
                sb_putc(&word, s[i++]);
                while (s[i] && s[i] != '"') {
                    if (s[i] == '\\' && s[i + 1]) { sb_putc(&word, s[i++]); sb_putc(&word, s[i++]); continue; }
                    sb_putc(&word, s[i++]);
                }
                if (s[i] == '"') sb_putc(&word, s[i++]);
                continue;
            }
            if (ch == '`') {
                sb_putc(&word, s[i++]);
                while (s[i] && s[i] != '`') {
                    if (s[i] == '\\' && s[i + 1]) { sb_putc(&word, s[i++]); sb_putc(&word, s[i++]); continue; }
                    sb_putc(&word, s[i++]);
                }
                if (s[i] == '`') sb_putc(&word, s[i++]);
                continue;
            }
            if (ch == '$' && s[i + 1] == '(') {
                int mode = (s[i + 2] == '(') ? 2 : 1;
                int close = find_matching_paren(s, i, mode);
                int stop = (close < 0) ? (int)strlen(s) : close + 1;
                while (i < stop) sb_putc(&word, s[i++]);
                continue;
            }
            if (ch == '\\' && s[i + 1]) { sb_putc(&word, s[i++]); sb_putc(&word, s[i++]); continue; }
            sb_putc(&word, ch);
            i++;
        }
        tok_push(&tv, T_WORD, sb_finish(&word));
    }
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

static int sh_exit(char **args) {
    int code = (args[1] != NULL) ? atoi(args[1]) : g_last_status;
    /* In a pipeline child, exit() flushes stdio then ends the child;
     * in-process it ends the shell, which is the builtin's job. */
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

static const char *builtin_str[] = {"cd", "pwd", "exit", "uname", "ps", "kill", "sysctl"};

static int (*builtin_func[])(char **) = {
    &sh_cd, &sh_pwd, &sh_exit, &sh_uname, &sh_ps, &sh_kill, &sh_sysctl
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

static Seq parse_tokens(TokenVec *tv) {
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

static void expand_simple_words(SimpleCmd *cmd) {
    for (int i = 0; i < cmd->argc; i++) {
        char *expanded = expand_word(cmd->argv[i]);
        free(cmd->argv[i]);
        cmd->argv[i] = expanded;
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

static int exec_simple_forked(SimpleCmd *cmd) {
    pid_t pid = fork();
    if (pid == 0) {
        reset_child_signals();
        apply_assignments(cmd);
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

static int exec_simple_single(SimpleCmd *cmd) {
    expand_simple_words(cmd);
    if (cmd->argc == 0) {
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
    int rc = builtin_func[bi](cmd->argv);
    fflush(stdout);
    for (int fd = 0; fd < 3; fd++) {
        if (saved[fd] >= 0) { dup2(saved[fd], fd); close(saved[fd]); }
    }
    return rc;
}

static int exec_pipeline(Pipeline *p) {
    if (p->n == 0) return 0;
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

static int execute_line(const char *line) {
    TokenVec tv = tokenize(line);
    if (tv.n == 0) {
        free_tokens(&tv);
        return g_last_status;
    }
    Seq seq = parse_tokens(&tv);
    free_tokens(&tv);

    for (int i = 0; i < seq.n; i++) {
        int op = seq.v[i].op_before;
        int run = (op == OP_NONE || op == OP_SEMI) ||
                  (op == OP_AND && g_last_status == 0) ||
                  (op == OP_OR && g_last_status != 0);
        if (run) {
            g_last_status = exec_pipeline(&seq.v[i].pipe);
        }
    }
    int rc = g_last_status;
    free_seq(&seq);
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
        execute_line(line);
        free(line);
    }
}

int main(int argc, char **argv) {
    (void)argc;
    (void)argv;
    shell_loop();
    return EXIT_SUCCESS;
}
