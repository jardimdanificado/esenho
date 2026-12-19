/**
 * Standalone zero-Java CLI script runner for Esenho Wagnostic Core.
 * Usage: esenho-cli <script.js> [bootstrap-api.js]
 */

#include "esenho_core.h"

#include <stdio.h>
#include <stdlib.h>

static char *read_file(const char *path, size_t *out_len) {
    FILE *f = fopen(path, "rb");
    if (!f) return NULL;
    fseek(f, 0, SEEK_END);
    long sz = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (sz < 0) { fclose(f); return NULL; }
    char *buf = (char *)malloc((size_t)sz + 1);
    if (!buf) { fclose(f); return NULL; }
    size_t n = fread(buf, 1, (size_t)sz, f);
    buf[n] = '\0';
    fclose(f);
    if (out_len) *out_len = n;
    return buf;
}

int main(int argc, char **argv) {
    if (argc < 2) {
        fprintf(stderr, "Usage: %s <script.js> [bootstrap.js]\n", argv[0]);
        return 1;
    }
    size_t src_len = 0, boot_len = 0;
    char *src = read_file(argv[1], &src_len);
    if (!src) {
        fprintf(stderr, "Failed to read script: %s\n", argv[1]);
        return 1;
    }
    char *boot = (argc >= 3) ? read_file(argv[2], &boot_len) : NULL;
    ec_init(512, 512);
    char *err = ec_script_exec_core(boot, boot_len, src, src_len);
    free(boot);
    free(src);
    if (err) {
        fprintf(stderr, "Script error: %s\n", err);
        ec_script_free(err);
        return 1;
    }
    return 0;
}
