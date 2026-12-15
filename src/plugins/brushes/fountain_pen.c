#define MEDIA_TOOL FOUNTAIN
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {92, 85, 40, 75, 147};
static const int media_lo[] = {0, 0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100, 180};
#include "quadro_pen_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"fountain_pen\",\"title\":\"Caneta-tinteiro\",\"category\":\"Inking\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Fluxo\",\"min\":0,\"max\":100,\"default\":92,\"unit\":\"%\"},"
           "{\"name\":\"Flexão da pena\",\"min\":0,\"max\":100,\"default\":85,\"unit\":\"%\"},"
           "{\"name\":\"Absorção\",\"min\":0,\"max\":100,\"default\":40,\"unit\":\"%\"},"
           "{\"name\":\"Alimentação capilar\",\"min\":0,\"max\":100,\"default\":75,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":147,\"unit\":\"°\"}]}";
}
