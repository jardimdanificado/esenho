/* Auto-generated wrapper for technical_pen */
#define w_brush_get_info trajectory_brush_technical_pen_get_info
#define w_brush_get_inputs trajectory_brush_technical_pen_get_inputs
#define w_brush_init trajectory_brush_technical_pen_init
#define w_brush_set_param trajectory_brush_technical_pen_set_param
#define w_brush_stroke_begin trajectory_brush_technical_pen_stroke_begin
#define w_brush_stroke_end trajectory_brush_technical_pen_stroke_end
#define w_brush_render_dab trajectory_brush_technical_pen_render_dab
#define w_brush_set_context trajectory_brush_technical_pen_set_context

#define MEDIA_TOOL STUDIO_TECHNICAL_PEN
#define STUDIO_BUNDLES 0
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {94, 65, 45, 7};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"technical_pen\",\"title\":\"Caneta técnica capilar\",\"category\":\"Paint\",\"spacing\":0.07,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":94,\"unit\":\"%\"},{\"name\":\"Capilaridade\",\"min\":0,\"max\":100,\"default\":65,\"unit\":\"%\"},{\"name\":\"Absorção\",\"min\":0,\"max\":100,\"default\":45,\"unit\":\"%\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":7,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_technical_pen_seed(uint32_t seed) { w_brush_srand(seed); }
