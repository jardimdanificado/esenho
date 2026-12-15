#define MEDIA_TOOL OIL
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {92, 61, 59, 55, 82, 29};
static const int media_lo[] = {0, 0, 0, 0, 0, 4};
static const int media_hi[] = {100, 100, 100, 100, 100, 48};
#include "quadro_paint_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"impasto_oil\",\"title\":\"Óleo com cerdas e relevo\",\"category\":\"Paint\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"heightMap\"],\"params\":["
           "{\"name\":\"Carga de tinta\",\"min\":0,\"max\":100,\"default\":92,\"unit\":\"%\"},"
           "{\"name\":\"Flexibilidade\",\"min\":0,\"max\":100,\"default\":61,\"unit\":\"%\"},"
           "{\"name\":\"Separação das cerdas\",\"min\":0,\"max\":100,\"default\":59,\"unit\":\"%\"},"
           "{\"name\":\"Mistura\",\"min\":0,\"max\":100,\"default\":55,\"unit\":\"%\"},"
           "{\"name\":\"Relevo\",\"min\":0,\"max\":100,\"default\":82,\"unit\":\"%\"},"
           "{\"name\":\"Cerdas\",\"min\":4,\"max\":48,\"default\":29,\"unit\":\"\"}]}";
}
