#define MEDIA_TOOL SKINNY
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {96, 49, 38, 44};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "quadro_spray_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"skinny_cap\",\"title\":\"Spray Skinny Cap\",\"category\":\"Airbrush\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Vazão\",\"min\":0,\"max\":100,\"default\":96,\"unit\":\"%\"},"
           "{\"name\":\"Distância\",\"min\":0,\"max\":100,\"default\":49,\"unit\":\"%\"},"
           "{\"name\":\"Névoa\",\"min\":0,\"max\":100,\"default\":38,\"unit\":\"%\"},"
           "{\"name\":\"Gotículas\",\"min\":0,\"max\":100,\"default\":44,\"unit\":\"%\"}]}";
}
