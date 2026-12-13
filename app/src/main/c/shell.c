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

static char *read_line(void) {
    char *line = NULL;
    size_t bufsize = 0;
    ssize_t n = getline(&line, &bufsize, stdin);
    if (n == -1) {
        free(line);
        _exit(EXIT_SUCCESS);
    }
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
