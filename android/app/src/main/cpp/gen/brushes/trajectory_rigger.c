/* Auto-generated wrapper for rigger */
#define w_brush_get_info trajectory_brush_rigger_get_info
#define w_brush_get_inputs trajectory_brush_rigger_get_inputs
#define w_brush_init trajectory_brush_rigger_init
#define w_brush_set_param trajectory_brush_rigger_set_param
#define w_brush_stroke_begin trajectory_brush_rigger_stroke_begin
#define w_brush_stroke_end trajectory_brush_rigger_stroke_end
#define w_brush_render_dab trajectory_brush_rigger_render_dab
#define w_brush_set_context trajectory_brush_rigger_set_context

#define MEDIA_TOOL STUDIO_RIGGER
#define STUDIO_BUNDLES 1
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_TILT)
static int media_params[] = {92, 86, 34, 84, 12, 25};
static const int media_lo[] = {0, 0, 0, 0, 2, 0};
static const int media_hi[] = {100, 100, 100, 100, 48, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"rigger\",\"title\":\"Rigger · filete longo\",\"category\":\"Paint\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\",\"tilt\",\"bristles\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":92,\"unit\":\"%\"},{\"name\":\"Flexibilidade\",\"min\":0,\"max\":100,\"default\":86,\"unit\":\"%\"},{\"name\":\"Abertura\",\"min\":0,\"max\":100,\"default\":34,\"unit\":\"%\"},{\"name\":\"Coesão capilar\",\"min\":0,\"max\":100,\"default\":84,\"unit\":\"%\"},{\"name\":\"Feixes de cerdas\",\"min\":2,\"max\":48,\"default\":12,\"unit\":\"\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":25,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_rigger_seed(uint32_t seed) { w_brush_srand(seed); }
