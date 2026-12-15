#define MEDIA_TOOL WAX
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {94, 82, 84, 136, 28};
static const int media_lo[] = {0, 0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 180, 100};
#include "quadro_drawing_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"worn_crayon\",\"title\":\"Giz de cera com desgaste\",\"category\":\"Sketch\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\"],\"params\":["
           "{\"name\":\"Carga de cera\",\"min\":0,\"max\":100,\"default\":94,\"unit\":\"%\"},"
           "{\"name\":\"Atrito\",\"min\":0,\"max\":100,\"default\":82,\"unit\":\"%\"},"
           "{\"name\":\"Desgaste\",\"min\":0,\"max\":100,\"default\":84,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo\",\"min\":0,\"max\":180,\"default\":136,\"unit\":\"°\"},"
           "{\"name\":\"Arraste de cor\",\"min\":0,\"max\":100,\"default\":28,\"unit\":\"%\"}]}";
}
