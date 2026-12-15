#define MEDIA_TOOL DOUBLE_LOAD
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {96, 42, 32, 110, 255, 181, 49, 46};
static const int media_lo[] = {0, 0, 0, 0, 0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 180, 255, 255, 255, 100};
#include "quadro_paint_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"double_load\",\"title\":\"Pincel de carga dupla\",\"category\":\"Paint\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Carga de tinta\",\"min\":0,\"max\":100,\"default\":96,\"unit\":\"%\"},"
           "{\"name\":\"Flexibilidade\",\"min\":0,\"max\":100,\"default\":42,\"unit\":\"%\"},"
           "{\"name\":\"Separação das cerdas\",\"min\":0,\"max\":100,\"default\":32,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":110,\"unit\":\"°\"},"
           "{\"name\":\"Segunda cor · R\",\"min\":0,\"max\":255,\"default\":255,\"unit\":\"\"},"
           "{\"name\":\"Segunda cor · G\",\"min\":0,\"max\":255,\"default\":181,\"unit\":\"\"},"
           "{\"name\":\"Segunda cor · B\",\"min\":0,\"max\":255,\"default\":49,\"unit\":\"\"},"
           "{\"name\":\"Transição\",\"min\":0,\"max\":100,\"default\":46,\"unit\":\"%\"}]}";
}
