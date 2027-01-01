/* Auto-generated wrapper for skinny_cap */
#define w_brush_get_info trajectory_brush_skinny_cap_get_info
#define w_brush_get_inputs trajectory_brush_skinny_cap_get_inputs
#define w_brush_init trajectory_brush_skinny_cap_init
#define w_brush_set_param trajectory_brush_skinny_cap_set_param
#define w_brush_stroke_begin trajectory_brush_skinny_cap_stroke_begin
#define w_brush_stroke_end trajectory_brush_skinny_cap_stroke_end
#define w_brush_render_dab trajectory_brush_skinny_cap_render_dab
#define w_brush_set_context trajectory_brush_skinny_cap_set_context

#include "skinny_cap.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_skinny_cap_seed(uint32_t seed) { w_brush_srand(seed); }
