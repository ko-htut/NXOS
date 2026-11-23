#include <stdint.h>
#include <stddef.h>
/* Offline BSDIFF byte addition; no file/device/network access. */
void nx_add_bytes(uint8_t *dst, const uint8_t *source, size_t count) {
  for (size_t i = 0; i < count; ++i) dst[i] += source[i];
}
