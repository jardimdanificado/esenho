/* Auto-generated wrapper for watercolor_bleed */
#define w_brush_get_info stroke_brush_watercolor_bleed_get_info
#define w_brush_get_inputs stroke_brush_watercolor_bleed_get_inputs
#define w_brush_init stroke_brush_watercolor_bleed_init
#define w_brush_set_param stroke_brush_watercolor_bleed_set_param
#define w_brush_stroke_begin stroke_brush_watercolor_bleed_stroke_begin
#define w_brush_stroke_end stroke_brush_watercolor_bleed_stroke_end
#define w_brush_render_dab stroke_brush_watercolor_bleed_render_dab

#include "watercolor_bleed.c"

#include "quadro_brush_plugin.h"
void stroke_brush_watercolor_bleed_seed(uint32_t seed) { w_brush_srand(seed); }
