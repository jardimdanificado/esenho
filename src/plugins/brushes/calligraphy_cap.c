#define MEDIA_TOOL FAN
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {94, 86, 45, 59, 130, 25};
static const int media_lo[] = {0, 0, 0, 0, 0, 8};
static const int media_hi[] = {100, 100, 100, 100, 180, 80};
#include "quadro_spray_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"calligraphy_cap\",\"title\":\"Spray caligráfico\",\"category\":\"Airbrush\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Vazão\",\"min\":0,\"max\":100,\"default\":94,\"unit\":\"%\"},"
           "{\"name\":\"Distância\",\"min\":0,\"max\":100,\"default\":86,\"unit\":\"%\"},"
           "{\"name\":\"Névoa\",\"min\":0,\"max\":100,\"default\":45,\"unit\":\"%\"},"
           "{\"name\":\"Gotículas\",\"min\":0,\"max\":100,\"default\":59,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":130,\"unit\":\"°\"},"
           "{\"name\":\"Abertura do leque\",\"min\":8,\"max\":80,\"default\":25,\"unit\":\"%\"}]}";
}
