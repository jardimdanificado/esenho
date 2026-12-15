#define MEDIA_TOOL LETTERING
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {96, 67, 22, 163};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 180};
#include "quadro_paint_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"sign_painter\",\"title\":\"Pincel de letrista\",\"category\":\"Paint\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Carga de tinta\",\"min\":0,\"max\":100,\"default\":96,\"unit\":\"%\"},"
           "{\"name\":\"Flexibilidade\",\"min\":0,\"max\":100,\"default\":67,\"unit\":\"%\"},"
           "{\"name\":\"Separação das cerdas\",\"min\":0,\"max\":100,\"default\":22,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":163,\"unit\":\"°\"}]}";
}
