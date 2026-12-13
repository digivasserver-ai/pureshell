// PATENT APPLICATION IN PREPARATION (NOT YET FILED): Evidence-gated PTY/JNI shell embedding architecture
// Patent owner: Digivas Connect
// No application number yet - provisionals in preparation

/*
 * PureShell - tiny shell for Android
 * Apache License 2.0
 * 
 * A minimal shell built for the Digivas Connect project.
 * Reads commands from stdin, executes built-ins or external programs via fork/execvp/waitpid.
 */

#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/wait.h>
#include <signal.h>
#include <errno.h>
#include <libgen.h>
#include <poll.h>

#define MAX_LINE 4096
#define MAX_ARGS 64

/* ---- Built-in commands ------------------------------------------------- */

static int sh_cd(char **args) {
    if (args[1] == NULL) {
        const char *home = getenv("HOME");
        if (home == NULL) home = getenv("PWD");
        if (home == NULL) home = "/";
        if (chdir(home) != 0) {
            perror("cd");
            return 1;
        }
        return 0;
    }
    if (chdir(args[1]) != 0) {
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
    } else {
        perror("pwd");
        return 1;
    }
    return 0;
}

static int sh_exit(char **args) {
    (void)args;
    exit(0);
}

static const char *builtin_str[] = {
    "cd",
    "pwd",
    "exit",
};

static int (*builtin_func[])(char **) = {
    &sh_cd,
    &sh_pwd,
    &sh_exit,
};

static int num_builtins(void) {
    return (int)(sizeof(builtin_str) / sizeof(builtin_str[0]));
}

/* ---- Command execution ------------------------------------------------- */

static int launch_process(char **args) {
    pid_t pid = fork();
    if (pid == 0) {
        /* Child process. Ignored dispositions survive execve, and the
         * shell ignores SIGINT (shell_loop) — without this reset every
         * external command would inherit SIGINT-ignore and Ctrl-C could
         * never interrupt it via the PTY line discipline. */
        signal(SIGINT, SIG_DFL);
        signal(SIGQUIT, SIG_DFL);
        execvp(args[0], args);
        fprintf(stderr, "%s: %s\n", args[0], strerror(errno));
        _exit(127);
    } else if (pid < 0) {
        perror("fork");
        return 1;
    } else {
        int status = 0;
        do {
            waitpid(pid, &status, WUNTRACED);
        } while (!WIFEXITED(status) && !WIFSIGNALED(status));
        return WIFEXITED(status) ? WEXITSTATUS(status) : 1;
    }
    return 1;
}

static int launch_command(char **args) {
    if (args[0] == NULL || args[0][0] == '\0') {
        return 1;
    }

    for (int i = 0; i < num_builtins(); i++) {
        if (strcmp(args[0], builtin_str[i]) == 0) {
            return builtin_func[i](args);
        }
    }

    return launch_process(args);
}

/* ---- Line splitting --------------------------------------------------- */

#define TOK_DELIM " \t\r\n\a"

static char **split_line(char *line) {
    int bufsize = MAX_ARGS;
    int position = 0;
    char **tokens = malloc(bufsize * sizeof(char *));
    if (!tokens) {
        fprintf(stderr, "allocation error\n");
        exit(EXIT_FAILURE);
    }

    char *token = strtok(line, TOK_DELIM);
    while (token != NULL) {
        tokens[position++] = token;
        if (position >= bufsize) {
            bufsize += MAX_ARGS;
            tokens = realloc(tokens, bufsize * sizeof(char *));
            if (!tokens) {
                fprintf(stderr, "allocation error\n");
                exit(EXIT_FAILURE);
            }
        }
        token = strtok(NULL, TOK_DELIM);
    }
    tokens[position] = NULL;
    return tokens;
}

/* ---- Line reading ----------------------------------------------------- */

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

/* ---- Signal handling -------------------------------------------------- */

static volatile sig_atomic_t g_interrupted = 0;

static void sigint_handler(int sig) {
    (void)sig;
    g_interrupted = 1;
    write(STDOUT_FILENO, "\n", 1);
}

/* ---- Main loop -------------------------------------------------------- */

static void shell_loop(void) {
    char *line;
    char **args;
    int status;

    signal(SIGINT, SIG_IGN);  /* Shell ignores Ctrl-C */

    do {
        printf("$ ");
        fflush(stdout);
        line = read_line();
        if (!line) break;

        char **args = split_line(line);
        if (args[0] != NULL) {
            int status = launch_command(args);
        }
        free(line);
        free(args);
    } while (1);
}

int main(int argc, char **argv) {
    (void)argc;
    (void)argv;
    shell_loop();
    return EXIT_SUCCESS;
}
