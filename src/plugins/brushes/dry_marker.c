static int marker_params[] = {90, 160, 21, 16, 88, 78};
#include "quadro_marker_brush.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"dry_marker\",\"title\":\"Marcador de feltro seco\",\"category\":\"Paint\",\"spacing\":0.06,\"minRadius\":1,\"maxRadius\":150,"
           "\"inputs\":[\"size\",\"pressure\",\"speed\",\"color\",\"opacity\",\"spacing\",\"params\"],\"params\":["
           "{\"name\":\"Fluxo de tinta\",\"min\":0,\"max\":100,\"default\":90,\"unit\":\"%\"},"
           "{\"name\":\"Ângulo da ponta\",\"min\":0,\"max\":180,\"default\":160,\"unit\":\"°\"},"
           "{\"name\":\"Espessura da ponta\",\"min\":8,\"max\":60,\"default\":21,\"unit\":\"%\"},"
           "{\"name\":\"Absorção do papel\",\"min\":0,\"max\":100,\"default\":16,\"unit\":\"%\"},"
           "{\"name\":\"Fibras do feltro\",\"min\":0,\"max\":100,\"default\":88,\"unit\":\"%\"},"
           "{\"name\":\"Desgaste da carga\",\"min\":0,\"max\":100,\"default\":78,\"unit\":\"%\"}]}";
}
