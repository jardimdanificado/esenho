#ifndef ESENHO_PORTABLE_IO_H
#define ESENHO_PORTABLE_IO_H
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
/* Explicit little-endian integers and IEEE-754 binary32; never struct dumps.
 * A failed reader/writer stays failed. All lengths are bounded before allocation. */
typedef struct { uint8_t *data; size_t size, pos, capacity; int reading, failed; } ep_io;
static void ep_data(ep_io *io, void *data, size_t n) {
    if (io->failed) return;
    if (io->reading) {
        if (n > io->size - io->pos) { io->failed=1; return; }
        memcpy(data, io->data+io->pos, n);
    } else {
        if (n > 512u*1024u*1024u-io->pos) { io->failed=1; return; }
        if (io->pos+n > io->capacity) {
            size_t cap = (io->pos+n)*2;
            void *p = realloc(io->data, cap);
            if (!p) { io->failed=1; return; }
            io->data=p; io->capacity=cap;
        }
        memcpy(io->data+io->pos, data, n);
    }
    io->pos+=n;
}
static uint32_t ep_u32(ep_io *io, uint32_t value) {
    uint8_t b[4] = {value, value>>8, value>>16, value>>24};
    ep_data(io,b,4);
    return (uint32_t)b[0]|(uint32_t)b[1]<<8|(uint32_t)b[2]<<16|(uint32_t)b[3]<<24;
}
static int32_t ep_i32(ep_io *io, int32_t v) { return (int32_t)ep_u32(io,(uint32_t)v); }
static int64_t ep_i64(ep_io *io, int64_t v) {
    uint64_t lo=ep_u32(io,(uint32_t)v), hi=ep_u32(io,(uint64_t)v>>32);
    return (int64_t)(lo|(hi<<32));
}
static float ep_float(ep_io *io, float v) {
    uint32_t bits; memcpy(&bits,&v,4); bits=ep_u32(io,bits); memcpy(&v,&bits,4);
    if (!isfinite(v)) io->failed=1;
    return v;
}
static void ep_string(ep_io *io, char *s, size_t cap) {
    uint32_t n=ep_u32(io,io->reading?0:(uint32_t)strlen(s));
    if (n>=cap) { io->failed=1; return; }
    ep_data(io,s,n);
    if(io->reading) {
        if(!io->failed && memchr(s,0,n)) io->failed=1;
        s[n]=0;
    }
}
#endif
