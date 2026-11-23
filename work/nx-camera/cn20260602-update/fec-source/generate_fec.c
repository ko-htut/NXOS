/* Offline Android FEC parity writer.
 * Layout follows AOSP update_engine IncrementalEncodeFEC::Compute and
 * system/extras/libfec/include/fec/ecc.h, using Phil Karn's libfec RS encoder.
 * Source files are read-only. Output must not already exist.
 */
#include <errno.h>
#include <fcntl.h>
#include <inttypes.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#include "fec.h"

#define FEC_RSM 255
#define FEC_BLOCKSIZE 4096

static void fail(const char *message) {
    fprintf(stderr, "%s\n", message);
    exit(1);
}

static uint64_t parse_uint(const char *value) {
    char *end = NULL;
    errno = 0;
    if (value[0] == '-' || value[0] == '\0') fail("Invalid unsigned integer");
    uint64_t n = strtoull(value, &end, 10);
    if (errno || !end || *end) fail("Invalid unsigned integer");
    return n;
}

static void write_all(int fd, const unsigned char *bytes, size_t length) {
    while (length) {
        ssize_t written = write(fd, bytes, length);
        if (written < 0 && errno == EINTR) continue;
        if (written <= 0) fail("Unable to write FEC output");
        bytes += written;
        length -= (size_t)written;
    }
}

int main(int argc, char **argv) {
    if (argc != 7) {
        fprintf(stderr, "Usage: %s input_image data_offset data_size block_size roots output_fec\n", argv[0]);
        return 2;
    }
    uint64_t data_offset = parse_uint(argv[2]);
    uint64_t data_size = parse_uint(argv[3]);
    uint64_t block_size = parse_uint(argv[4]);
    uint64_t roots = parse_uint(argv[5]);
    if (block_size != FEC_BLOCKSIZE || data_size == 0 ||
        data_size % block_size || roots < 1 || roots >= FEC_RSM) {
        fail("Requires aligned nonempty input, 4096-byte blocks, and 1..254 roots");
    }
    int in = open(argv[1], O_RDONLY);
    if (in < 0) fail("Unable to open source image read-only");
    struct stat info;
    if (fstat(in, &info) || !S_ISREG(info.st_mode) || info.st_size <= 0 ||
        data_offset > (uint64_t)info.st_size ||
        data_size > (uint64_t)info.st_size - data_offset) {
        fail("Source image range is invalid");
    }
    unsigned char *mapped = mmap(NULL, (size_t)info.st_size, PROT_READ, MAP_PRIVATE, in, 0);
    if (mapped == MAP_FAILED) fail("Unable to map source image read-only");
    uint64_t rs_n = FEC_RSM - roots;
    uint64_t blocks = data_size / block_size;
    uint64_t rounds = blocks / rs_n + (blocks % rs_n != 0);
    void *rs = init_rs_char(8, 0x11d, 0, 1, (int)roots, 0);
    if (!rs) fail("Unable to initialize Reed-Solomon encoder");
    unsigned char *rs_blocks = calloc((size_t)(block_size * rs_n), 1);
    unsigned char *fec = calloc((size_t)(block_size * roots), 1);
    if (!rs_blocks || !fec) fail("Allocation failed");
    int out = open(argv[6], O_WRONLY | O_CREAT | O_EXCL, 0600);
    if (out < 0) fail("Output must not already exist and must be writable");
    for (uint64_t round = 0; round < rounds; ++round) {
        for (uint64_t j = 0; j < rs_n; ++j) {
            /* fec_ecc_interleave(round * rs_n * block_size + j, rs_n, rounds). */
            uint64_t offset = round * block_size + j * rounds * FEC_BLOCKSIZE;
            if (offset >= data_size) {
                for (uint64_t k = 0; k < block_size; ++k) rs_blocks[k * rs_n + j] = 0;
            } else {
                const unsigned char *block = mapped + data_offset + offset;
                for (uint64_t k = 0; k < block_size; ++k) rs_blocks[k * rs_n + j] = block[k];
            }
        }
        for (uint64_t j = 0; j < block_size; ++j) {
            encode_rs_char(rs, rs_blocks + j * rs_n, fec + j * roots);
        }
        write_all(out, fec, (size_t)(block_size * roots));
    }
    if (fsync(out) || close(out)) fail("Unable to sync FEC output");
    printf("{\"rounds\":%" PRIu64 ",\"fec_bytes\":%" PRIu64 "}\n",
           rounds, rounds * block_size * roots);
    free_rs_char(rs);
    free(rs_blocks);
    free(fec);
    munmap(mapped, (size_t)info.st_size);
    close(in);
    return 0;
}
