#define MEDIA_TOOL SUMI
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {88, 85, 52, 72, 68};
static const int media_lo[] = {0, 0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100, 100};
#include "quadro_paint_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"sumi_ink\",\"title\":\"Sumi-e de cerdas\",\"category\":\"Inking\",\"spacing\":0.04,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Carga de tinta\",\"min\":0,\"max\":100,\"default\":88,\"unit\":\"%\"},"
           "{\"name\":\"Flexibilidade\",\"min\":0,\"max\":100,\"default\":85,\"unit\":\"%\"},"
           "{\"name\":\"Separação das cerdas\",\"min\":0,\"max\":100,\"default\":52,\"unit\":\"%\"},"
           "{\"name\":\"Desgaste da carga\",\"min\":0,\"max\":100,\"default\":72,\"unit\":\"%\"},"
           "{\"name\":\"Dispersão\",\"min\":0,\"max\":100,\"default\":68,\"unit\":\"%\"}]}";
}
