/* Auto-generated wrapper for impasto_knife */
#define w_brush_get_info stroke_brush_impasto_knife_get_info
#define w_brush_get_inputs stroke_brush_impasto_knife_get_inputs
#define w_brush_init stroke_brush_impasto_knife_init
#define w_brush_set_param stroke_brush_impasto_knife_set_param
#define w_brush_stroke_begin stroke_brush_impasto_knife_stroke_begin
#define w_brush_stroke_end stroke_brush_impasto_knife_stroke_end
#define w_brush_render_dab stroke_brush_impasto_knife_render_dab
#define w_brush_set_context stroke_brush_impasto_knife_set_context

#include "impasto_knife.c"

#include "quadro_brush_plugin.h"
void stroke_brush_impasto_knife_seed(uint32_t seed) { w_brush_srand(seed); }
