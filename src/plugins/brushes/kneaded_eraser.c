#define MEDIA_TOOL KNEADED
#define MEDIA_EXTRA_INPUTS (0)
static int media_params[] = {56, 74, 38};
static const int media_lo[] = {0, 0, 0};
static const int media_hi[] = {100, 100, 100};
#include "quadro_drawing_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"kneaded_eraser\",\"title\":\"Borracha limpa-tipos\",\"category\":\"Sketch\",\"spacing\":0.08,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"previewInk\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\"],\"params\":["
           "{\"name\":\"Remoção\",\"min\":0,\"max\":100,\"default\":56,\"unit\":\"%\"},"
           "{\"name\":\"Textura do papel\",\"min\":0,\"max\":100,\"default\":74,\"unit\":\"%\"},"
           "{\"name\":\"Aderência\",\"min\":0,\"max\":100,\"default\":38,\"unit\":\"%\"}]}";
}
