#include <assert.h>
#include <stdio.h>
#include <string.h>
#include "esenho_plugins_registry.h"
#include "esenho_surface.h"
#include "esenho_pigment.h"

enum { WIDTH = 103, HEIGHT = 45, PIXELS = WIDTH * HEIGHT };
static const uint32_t color = 0xffc17822u;
static uint32_t pixels[PIXELS];
static uint8_t relief[PIXELS];

static unsigned stroke(const native_brush_t *brush, float pressure, int erase, int copy, float coverage) {
    brush->stroke_begin(8, 20, pressure, 18, -7, color, erase);
    brush->set_context(copy, 18, -7, relief, coverage);
    for (int step = 0; step < 46; ++step) {
        brush->render_dab(pixels, WIDTH, HEIGHT, 8 + 2 * step, 20 + 7 * w_sinf(step * 0.14f),
                          10, pressure, 0, step < 18 ? 220 : 950, color, erase);
    }
    brush->stroke_end();
    unsigned alpha = 0;
    for (int index = 0; index < PIXELS; ++index) alpha += pixels[index] >> 24;
    return alpha;
}

static void reset(void) {
    memset(pixels, 0, sizeof pixels);
    memset(relief, 0, sizeof relief);
}

static void check_brush(const native_brush_t *brush) {
    uint32_t reference[PIXELS];
    brush->init(WIDTH, HEIGHT);
    esenho_surface = ORIGINAL;
    reset();
    assert(!stroke(brush, 0, 0, 0, 1));
    assert(!stroke(brush, 1, 0, 0, 0));
    unsigned faint = stroke(brush, 0.2f, 0, 0, 1);
    reset();
    unsigned full = stroke(brush, 0.9f, 0, 0, 1);
    assert(full > faint);
    memcpy(reference, pixels, sizeof pixels);
    int raised = 0;
    for (int index = 0; index < PIXELS; ++index) raised |= relief[index];
    assert(!!raised == !!strstr(brush->get_info(), "heightMap"));
    assert(stroke(brush, 0.9f, 1, 0, 1) < full);
    reset();
    assert(stroke(brush, 0.9f, 0, 7, 1) == full);
    assert(!memcmp(reference, pixels, sizeof pixels));
    if (strstr(brush->get_info(), "Mistura na ponta")) {
        reset();
        for (int row = 0; row < HEIGHT; ++row)
            for (int column = 30; column < 49; ++column) pixels[row * WIDTH + column] = 0xff00ffff;
        stroke(brush, 0.9f, 0, 0, 1);
        int transferred = 0;
        for (int row = 0; row < HEIGHT; ++row) {
            for (int column = 50; column < 62; ++column) {
                int index = row * WIDTH + column;
                if ((pixels[index] >> 24) && (reference[index] >> 24) &&
                    ((pixels[index] ^ reference[index]) & 0xffffff)) transferred = 1;
            }
        }
        assert(transferred);
    }
    for (int surface = BRISTOL; surface <= WOOD; ++surface) {
        esenho_surface = surface;
        reset();
        assert(stroke(brush, 0.9f, 0, 0, 1));
        assert(memcmp(reference, pixels, sizeof pixels));
    }
    uint32_t pixel = 0;
    uint8_t height = 0;
    brush->init(1, 1);
    brush->set_context(0, 0, 0, &height, 1);
    brush->render_dab(&pixel, 1, 1, 0.5f, 0.5f, 0.5f, 1, 0, 0, color, 0);
    assert(pixel >> 24);
    for (int limit = -1; limit <= 1; limit += 2) {
        for (int index = -1; index < 9; ++index) brush->set_param(index, 999 * limit);
        for (int position = -3; position < 4; ++position)
            brush->render_dab(&pixel, 1, 1, position, -position, 150, 1, 90, 5000, color, 0);
    }
    brush->stroke_end();
}

int main(void) {
    uint32_t yellow = 0xff00ffff, blue = 0xffff0000;
    uint32_t mixed = pigment_mix(yellow, blue, 0.5f);
    assert(mixed == pigment_mix(blue, yellow, 0.5f));
    assert(((mixed >> 8) & 255) > (mixed & 255) && ((mixed >> 8) & 255) > ((mixed >> 16) & 255));
    assert(pigment_mix(yellow, blue, 0) == yellow && pigment_mix(yellow, blue, 1) == blue);
    int checked = 0;
    for (int index = 0; index < native_get_brush_count(); ++index) {
        const native_brush_t *brush = native_get_brush(index);
        if (!brush->render_dab || !strstr(brush->get_info(), "\"surface\"")) continue;
        printf("%s\n", brush->id);
        check_brush(brush);
        ++checked;
    }
    assert(checked == 14);
    puts("14 brushes, 9 surfaces, pressure, copies, opacity, relief, erasing and bounds passed");
}
