/* Auto-generated wrapper for worn_flat */
#define w_brush_get_info trajectory_brush_worn_flat_get_info
#define w_brush_get_inputs trajectory_brush_worn_flat_get_inputs
#define w_brush_init trajectory_brush_worn_flat_init
#define w_brush_set_param trajectory_brush_worn_flat_set_param
#define w_brush_stroke_begin trajectory_brush_worn_flat_stroke_begin
#define w_brush_stroke_end trajectory_brush_worn_flat_stroke_end
#define w_brush_render_dab trajectory_brush_worn_flat_render_dab
#define w_brush_set_context trajectory_brush_worn_flat_set_context

#define MEDIA_TOOL STUDIO_WORN_FLAT
#define STUDIO_BUNDLES 1
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_TILT)
static int media_params[] = {63, 32, 94, 26, 38, 38};
static const int media_lo[] = {0, 0, 0, 0, 2, 0};
static const int media_hi[] = {100, 100, 100, 100, 48, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"worn_flat\",\"title\":\"Trincha desgastada\",\"category\":\"Paint\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\",\"tilt\",\"bristles\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":63,\"unit\":\"%\"},{\"name\":\"Flexibilidade\",\"min\":0,\"max\":100,\"default\":32,\"unit\":\"%\"},{\"name\":\"Abertura\",\"min\":0,\"max\":100,\"default\":94,\"unit\":\"%\"},{\"name\":\"Coesão capilar\",\"min\":0,\"max\":100,\"default\":26,\"unit\":\"%\"},{\"name\":\"Feixes de cerdas\",\"min\":2,\"max\":48,\"default\":38,\"unit\":\"\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":38,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_worn_flat_seed(uint32_t seed) { w_brush_srand(seed); }
