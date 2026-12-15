#define MEDIA_TOOL FAT
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {100, 97, 58, 74};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "quadro_spray_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"fat_cap\",\"title\":\"Spray Fat Cap\",\"category\":\"Airbrush\",\"spacing\":0.07,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Vazão\",\"min\":0,\"max\":100,\"default\":100,\"unit\":\"%\"},"
           "{\"name\":\"Distância\",\"min\":0,\"max\":100,\"default\":97,\"unit\":\"%\"},"
           "{\"name\":\"Névoa\",\"min\":0,\"max\":100,\"default\":58,\"unit\":\"%\"},"
           "{\"name\":\"Gotículas\",\"min\":0,\"max\":100,\"default\":74,\"unit\":\"%\"}]}";
}
