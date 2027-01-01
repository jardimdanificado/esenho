/* Auto-generated wrapper for felt_marker */
#define w_brush_get_info stroke_brush_felt_marker_get_info
#define w_brush_get_inputs stroke_brush_felt_marker_get_inputs
#define w_brush_init stroke_brush_felt_marker_init
#define w_brush_set_param stroke_brush_felt_marker_set_param
#define w_brush_stroke_begin stroke_brush_felt_marker_stroke_begin
#define w_brush_stroke_end stroke_brush_felt_marker_stroke_end
#define w_brush_render_dab stroke_brush_felt_marker_render_dab

#include "felt_marker.c"

#include "quadro_brush_plugin.h"
void stroke_brush_felt_marker_seed(uint32_t seed) { w_brush_srand(seed); }
