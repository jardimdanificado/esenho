#define MEDIA_TOOL GRAPHITE
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_TILT)
static int media_params[] = {2, 78, 58, 115};
static const int media_lo[] = {-4, 0, 0, 0};
static const int media_hi[] = {8, 100, 100, 180};
#include "quadro_drawing_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"graphite_grade\",\"title\":\"Grafite 4H a 8B\",\"category\":\"Sketch\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"tilt\"],\"params\":["
           "{\"name\":\"Grafite 4H (-4) a 8B (+8)\",\"min\":-4,\"max\":8,\"default\":2,\"unit\":\"\"},"
           "{\"name\":\"Textura do papel\",\"min\":0,\"max\":100,\"default\":78,\"unit\":\"%\"},"
           "{\"name\":\"Desgaste da ponta\",\"min\":0,\"max\":100,\"default\":58,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":115,\"unit\":\"°\"}]}";
}
