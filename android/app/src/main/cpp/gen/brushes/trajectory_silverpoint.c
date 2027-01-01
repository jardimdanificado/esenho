/* Auto-generated wrapper for silverpoint */
#define w_brush_get_info trajectory_brush_silverpoint_get_info
#define w_brush_get_inputs trajectory_brush_silverpoint_get_inputs
#define w_brush_init trajectory_brush_silverpoint_init
#define w_brush_set_param trajectory_brush_silverpoint_set_param
#define w_brush_stroke_begin trajectory_brush_silverpoint_stroke_begin
#define w_brush_stroke_end trajectory_brush_silverpoint_stroke_end
#define w_brush_render_dab trajectory_brush_silverpoint_render_dab
#define w_brush_set_context trajectory_brush_silverpoint_set_context

#define MEDIA_TOOL STUDIO_SILVERPOINT
#define STUDIO_BUNDLES 0
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {72, 61, 76, 85};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"silverpoint\",\"title\":\"Ponta de prata\",\"category\":\"Paint\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\"],\"params\":[{\"name\":\"Depósito de metal\",\"min\":0,\"max\":100,\"default\":72,\"unit\":\"%\"},{\"name\":\"Abrasividade\",\"min\":0,\"max\":100,\"default\":61,\"unit\":\"%\"},{\"name\":\"Polimento\",\"min\":0,\"max\":100,\"default\":76,\"unit\":\"%\"},{\"name\":\"Tom metálico\",\"min\":0,\"max\":100,\"default\":85,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_silverpoint_seed(uint32_t seed) { w_brush_srand(seed); }
