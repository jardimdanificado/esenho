#define MEDIA_TOOL STUMP
#define MEDIA_EXTRA_INPUTS (0)
static int media_params[] = {69, 76, 71};
static const int media_lo[] = {0, 0, 0};
static const int media_hi[] = {100, 100, 100};
#include "quadro_drawing_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"blending_stump\",\"title\":\"Esfuminho\",\"category\":\"Sketch\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"previewInk\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\"],\"params\":["
           "{\"name\":\"Intensidade\",\"min\":0,\"max\":100,\"default\":69,\"unit\":\"%\"},"
           "{\"name\":\"Coleta\",\"min\":0,\"max\":100,\"default\":76,\"unit\":\"%\"},"
           "{\"name\":\"Retenção\",\"min\":0,\"max\":100,\"default\":71,\"unit\":\"%\"}]}";
}
