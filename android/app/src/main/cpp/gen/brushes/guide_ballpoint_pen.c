/* Auto-generated wrapper for ballpoint_pen */
#define w_brush_get_info guide_brush_ballpoint_pen_get_info
#define w_brush_get_inputs guide_brush_ballpoint_pen_get_inputs
#define w_brush_init guide_brush_ballpoint_pen_init
#define w_brush_set_param guide_brush_ballpoint_pen_set_param
#define w_brush_stroke_begin guide_brush_ballpoint_pen_stroke_begin
#define w_brush_stroke_end guide_brush_ballpoint_pen_stroke_end
#define w_brush_render_dab guide_brush_ballpoint_pen_render_dab
#define w_brush_set_context guide_brush_ballpoint_pen_set_context

#include "ballpoint_pen.c"

#include "quadro_brush_plugin.h"
void guide_brush_ballpoint_pen_seed(uint32_t seed) { w_brush_srand(seed); }
