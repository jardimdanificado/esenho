static int marker_params[] = {100, 168, 15, 24, 10, 6};
#include "quadro_marker_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"poster_marker\",\"title\":\"Marcador de cartazismo\",\"category\":\"Paint\",\"spacing\":0.06,\"minRadius\":1,\"maxRadius\":150,"
           "\"inputs\":[\"size\",\"pressure\",\"speed\",\"color\",\"opacity\",\"spacing\",\"params\"],\"params\":["
           "{\"name\":\"Fluxo de tinta\",\"min\":0,\"max\":100,\"default\":100,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo da ponta\",\"min\":0,\"max\":180,\"default\":168,\"unit\":\"°\"},"
           "{\"name\":\"Espessura da ponta\",\"min\":8,\"max\":60,\"default\":15,\"unit\":\"%\"},"
           "{\"name\":\"Absorção do papel\",\"min\":0,\"max\":100,\"default\":24,\"unit\":\"%\"},"
           "{\"name\":\"Fibras do feltro\",\"min\":0,\"max\":100,\"default\":10,\"unit\":\"%\"},"
           "{\"name\":\"Desgaste da carga\",\"min\":0,\"max\":100,\"default\":6,\"unit\":\"%\"}]}";
}
