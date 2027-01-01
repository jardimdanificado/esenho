/* Auto-generated wrapper for splatter_brush */
#define w_brush_get_info trajectory_brush_splatter_brush_get_info
#define w_brush_get_inputs trajectory_brush_splatter_brush_get_inputs
#define w_brush_init trajectory_brush_splatter_brush_init
#define w_brush_set_param trajectory_brush_splatter_brush_set_param
#define w_brush_stroke_begin trajectory_brush_splatter_brush_stroke_begin
#define w_brush_stroke_end trajectory_brush_splatter_brush_stroke_end
#define w_brush_render_dab trajectory_brush_splatter_brush_render_dab
#define w_brush_set_context trajectory_brush_splatter_brush_set_context

#define MEDIA_TOOL STUDIO_SPLATTER_BRUSH
#define STUDIO_BUNDLES 0
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {85, 40, 88, 70};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"splatter_brush\",\"title\":\"Escova de respingos\",\"category\":\"Paint\",\"spacing\":0.24,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":85,\"unit\":\"%\"},{\"name\":\"Viscosidade\",\"min\":0,\"max\":100,\"default\":40,\"unit\":\"%\"},{\"name\":\"Dispersão\",\"min\":0,\"max\":100,\"default\":88,\"unit\":\"%\"},{\"name\":\"Impulso\",\"min\":0,\"max\":100,\"default\":70,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_splatter_brush_seed(uint32_t seed) { w_brush_srand(seed); }
