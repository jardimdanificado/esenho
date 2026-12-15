#define MEDIA_TOOL KNIFE
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {72, 65, 86, 125};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 180};
#include "quadro_paint_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"impasto_knife\",\"title\":\"Espátula de pintura\",\"category\":\"Paint\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"heightMap\"],\"params\":["
           "{\"name\":\"Carga de tinta\",\"min\":0,\"max\":100,\"default\":72,\"unit\":\"%\"},"
           "{\"name\":\"Raspagem\",\"min\":0,\"max\":100,\"default\":65,\"unit\":\"%\"},"
           "{\"name\":\"Relevo\",\"min\":0,\"max\":100,\"default\":86,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":125,\"unit\":\"°\"}]}";
}
