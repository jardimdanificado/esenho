/* Auto-generated wrapper for sumi_ink */
#define w_brush_get_info trajectory_brush_sumi_ink_get_info
#define w_brush_get_inputs trajectory_brush_sumi_ink_get_inputs
#define w_brush_init trajectory_brush_sumi_ink_init
#define w_brush_set_param trajectory_brush_sumi_ink_set_param
#define w_brush_stroke_begin trajectory_brush_sumi_ink_stroke_begin
#define w_brush_stroke_end trajectory_brush_sumi_ink_stroke_end
#define w_brush_render_dab trajectory_brush_sumi_ink_render_dab
#define w_brush_set_context trajectory_brush_sumi_ink_set_context

#include "sumi_ink.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_sumi_ink_seed(uint32_t seed) { w_brush_srand(seed); }
