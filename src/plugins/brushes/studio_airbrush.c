#define MEDIA_TOOL AIR
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {62, 90, 38, 14};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "quadro_spray_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"studio_airbrush\",\"title\":\"Aerógrafo profissional\",\"category\":\"Airbrush\",\"spacing\":0.04,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Vazão\",\"min\":0,\"max\":100,\"default\":62,\"unit\":\"%\"},"
           "{\"name\":\"Distância\",\"min\":0,\"max\":100,\"default\":90,\"unit\":\"%\"},"
           "{\"name\":\"Névoa\",\"min\":0,\"max\":100,\"default\":38,\"unit\":\"%\"},"
           "{\"name\":\"Gotículas\",\"min\":0,\"max\":100,\"default\":14,\"unit\":\"%\"}]}";
}
