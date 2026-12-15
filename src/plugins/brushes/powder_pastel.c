#define MEDIA_TOOL PASTEL
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {83, 78, 44, 119};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 180};
#include "quadro_drawing_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"powder_pastel\",\"title\":\"Pastel seco em pó\",\"category\":\"Sketch\",\"spacing\":0.07,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Carga de pó\",\"min\":0,\"max\":100,\"default\":83,\"unit\":\"%\"},"
           "{\"name\":\"Granulação\",\"min\":0,\"max\":100,\"default\":78,\"unit\":\"%\"},"
           "{\"name\":\"Mistura\",\"min\":0,\"max\":100,\"default\":44,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":119,\"unit\":\"°\"}]}";
}
