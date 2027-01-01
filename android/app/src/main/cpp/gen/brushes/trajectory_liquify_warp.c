/* Auto-generated wrapper for liquify_warp */
#define w_brush_get_info trajectory_brush_liquify_warp_get_info
#define w_brush_get_inputs trajectory_brush_liquify_warp_get_inputs
#define w_brush_init trajectory_brush_liquify_warp_init
#define w_brush_set_param trajectory_brush_liquify_warp_set_param
#define w_brush_stroke_begin trajectory_brush_liquify_warp_stroke_begin
#define w_brush_stroke_end trajectory_brush_liquify_warp_stroke_end
#define w_brush_render_dab trajectory_brush_liquify_warp_render_dab

#include "liquify_warp.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_liquify_warp_seed(uint32_t seed) { w_brush_srand(seed); }
