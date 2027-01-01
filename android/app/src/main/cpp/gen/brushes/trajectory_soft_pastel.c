/* Auto-generated wrapper for soft_pastel */
#define w_brush_get_info trajectory_brush_soft_pastel_get_info
#define w_brush_get_inputs trajectory_brush_soft_pastel_get_inputs
#define w_brush_init trajectory_brush_soft_pastel_init
#define w_brush_set_param trajectory_brush_soft_pastel_set_param
#define w_brush_stroke_begin trajectory_brush_soft_pastel_stroke_begin
#define w_brush_stroke_end trajectory_brush_soft_pastel_stroke_end
#define w_brush_render_dab trajectory_brush_soft_pastel_render_dab

#include "soft_pastel.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_soft_pastel_seed(uint32_t seed) { w_brush_srand(seed); }
