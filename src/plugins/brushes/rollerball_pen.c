#define MEDIA_TOOL ROLLERBALL
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {88, 70, 18, 72};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "quadro_pen_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"rollerball_pen\",\"title\":\"Caneta rollerball\",\"category\":\"Inking\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Fluxo\",\"min\":0,\"max\":100,\"default\":88,\"unit\":\"%\"},"
           "{\"name\":\"Absorção\",\"min\":0,\"max\":100,\"default\":70,\"unit\":\"%\"},"
           "{\"name\":\"Textura do papel\",\"min\":0,\"max\":100,\"default\":18,\"unit\":\"%\"},"
           "{\"name\":\"Acúmulo\",\"min\":0,\"max\":100,\"default\":72,\"unit\":\"%\"}]}";
}
