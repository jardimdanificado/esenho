/* Auto-generated wrapper for wax_crayon */
#define w_brush_get_info trajectory_brush_wax_crayon_get_info
#define w_brush_get_inputs trajectory_brush_wax_crayon_get_inputs
#define w_brush_init trajectory_brush_wax_crayon_init
#define w_brush_set_param trajectory_brush_wax_crayon_set_param
#define w_brush_stroke_begin trajectory_brush_wax_crayon_stroke_begin
#define w_brush_stroke_end trajectory_brush_wax_crayon_stroke_end
#define w_brush_render_dab trajectory_brush_wax_crayon_render_dab

#include "wax_crayon.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_wax_crayon_seed(uint32_t seed) { w_brush_srand(seed); }
