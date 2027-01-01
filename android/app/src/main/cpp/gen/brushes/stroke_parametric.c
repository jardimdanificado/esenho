/* Auto-generated wrapper for parametric */
#define w_brush_get_info stroke_brush_parametric_get_info
#define w_brush_get_inputs stroke_brush_parametric_get_inputs
#define w_brush_init stroke_brush_parametric_init
#define w_brush_set_param stroke_brush_parametric_set_param
#define w_brush_stroke_begin stroke_brush_parametric_stroke_begin
#define w_brush_stroke_end stroke_brush_parametric_stroke_end
#define w_brush_render_dab stroke_brush_parametric_render_dab
#define w_brush_render_segment stroke_brush_parametric_render_segment

#include "parametric.c"

#include "quadro_brush_plugin.h"
void stroke_brush_parametric_seed(uint32_t seed) { w_brush_srand(seed); }
