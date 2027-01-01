/* Auto-generated wrapper for ballpoint_pen */
#define w_brush_get_info stroke_brush_ballpoint_pen_get_info
#define w_brush_get_inputs stroke_brush_ballpoint_pen_get_inputs
#define w_brush_init stroke_brush_ballpoint_pen_init
#define w_brush_set_param stroke_brush_ballpoint_pen_set_param
#define w_brush_stroke_begin stroke_brush_ballpoint_pen_stroke_begin
#define w_brush_stroke_end stroke_brush_ballpoint_pen_stroke_end
#define w_brush_render_dab stroke_brush_ballpoint_pen_render_dab
#define w_brush_set_context stroke_brush_ballpoint_pen_set_context

#include "ballpoint_pen.c"

#include "quadro_brush_plugin.h"
void stroke_brush_ballpoint_pen_seed(uint32_t seed) { w_brush_srand(seed); }
