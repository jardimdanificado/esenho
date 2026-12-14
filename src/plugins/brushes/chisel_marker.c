static int marker_params[] = {79, 145, 25, 62, 20, 12};
#define MARKER_TRANSPARENT_DYE
#include "quadro_marker_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"chisel_marker\",\"title\":\"Marcador chanfrado a álcool\",\"category\":\"Paint\",\"spacing\":0.06,\"minRadius\":1,\"maxRadius\":150,"
           "\"inputs\":[\"size\",\"pressure\",\"speed\",\"color\",\"opacity\",\"spacing\",\"params\"],\"params\":["
           "{\"name\":\"Fluxo de tinta\",\"min\":0,\"max\":100,\"default\":79,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo da ponta\",\"min\":0,\"max\":180,\"default\":145,\"unit\":\"°\"},"
           "{\"name\":\"Espessura da ponta\",\"min\":8,\"max\":60,\"default\":25,\"unit\":\"%\"},"
           "{\"name\":\"Absorção do papel\",\"min\":0,\"max\":100,\"default\":62,\"unit\":\"%\"},"
           "{\"name\":\"Fibras do feltro\",\"min\":0,\"max\":100,\"default\":20,\"unit\":\"%\"},"
           "{\"name\":\"Desgaste da carga\",\"min\":0,\"max\":100,\"default\":12,\"unit\":\"%\"}]}";
}
