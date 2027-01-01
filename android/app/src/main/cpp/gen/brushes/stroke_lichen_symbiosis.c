/* Auto-generated wrapper for lichen_symbiosis */
#define w_brush_get_info stroke_brush_lichen_symbiosis_get_info
#define w_brush_get_inputs stroke_brush_lichen_symbiosis_get_inputs
#define w_brush_init stroke_brush_lichen_symbiosis_init
#define w_brush_set_param stroke_brush_lichen_symbiosis_set_param
#define w_brush_stroke_begin stroke_brush_lichen_symbiosis_stroke_begin
#define w_brush_stroke_end stroke_brush_lichen_symbiosis_stroke_end
#define w_brush_render_dab stroke_brush_lichen_symbiosis_render_dab

#include "lichen_symbiosis.c"

#include "quadro_brush_plugin.h"
void stroke_brush_lichen_symbiosis_seed(uint32_t seed) { w_brush_srand(seed); }
