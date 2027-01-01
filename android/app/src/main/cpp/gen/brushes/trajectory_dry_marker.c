/* Auto-generated wrapper for dry_marker */
#define w_brush_get_info trajectory_brush_dry_marker_get_info
#define w_brush_get_inputs trajectory_brush_dry_marker_get_inputs
#define w_brush_init trajectory_brush_dry_marker_init
#define w_brush_set_param trajectory_brush_dry_marker_set_param
#define w_brush_stroke_begin trajectory_brush_dry_marker_stroke_begin
#define w_brush_stroke_end trajectory_brush_dry_marker_stroke_end
#define w_brush_render_dab trajectory_brush_dry_marker_render_dab

#include "dry_marker.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_dry_marker_seed(uint32_t seed) { w_brush_srand(seed); }
