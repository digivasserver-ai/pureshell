#ifndef PS_PE_LOADER_H
#define PS_PE_LOADER_H
#include <stddef.h>
/* Runs a no-import PE32+ ARM64 image natively (aarch64 only). 0=ok. */
int pureshell_pe_run_file(const char *path, int *out_rc, char *err, size_t errlen);
#endif
