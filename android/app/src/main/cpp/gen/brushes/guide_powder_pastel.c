/* Auto-generated wrapper for powder_pastel */
#define w_brush_get_info guide_brush_powder_pastel_get_info
#define w_brush_get_inputs guide_brush_powder_pastel_get_inputs
#define w_brush_init guide_brush_powder_pastel_init
#define w_brush_set_param guide_brush_powder_pastel_set_param
#define w_brush_stroke_begin guide_brush_powder_pastel_stroke_begin
#define w_brush_stroke_end guide_brush_powder_pastel_stroke_end
#define w_brush_render_dab guide_brush_powder_pastel_render_dab
#define w_brush_set_context guide_brush_powder_pastel_set_context

#include "powder_pastel.c"

#include "quadro_brush_plugin.h"
void guide_brush_powder_pastel_seed(uint32_t seed) { w_brush_srand(seed); }
