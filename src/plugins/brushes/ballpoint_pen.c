#define MEDIA_TOOL BALLPOINT
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {80, 46, 72, 39};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "quadro_pen_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"ballpoint_pen\",\"title\":\"Caneta esferográfica\",\"category\":\"Inking\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Fluxo\",\"min\":0,\"max\":100,\"default\":80,\"unit\":\"%\"},"
           "{\"name\":\"Falhas da esfera\",\"min\":0,\"max\":100,\"default\":46,\"unit\":\"%\"},"
           "{\"name\":\"Estrias\",\"min\":0,\"max\":100,\"default\":72,\"unit\":\"%\"},"
           "{\"name\":\"Acúmulo\",\"min\":0,\"max\":100,\"default\":39,\"unit\":\"%\"}]}";
}
