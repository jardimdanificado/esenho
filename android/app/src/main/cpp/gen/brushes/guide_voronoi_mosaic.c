/* Auto-generated wrapper for voronoi_mosaic */
#define w_brush_get_info guide_brush_voronoi_mosaic_get_info
#define w_brush_get_inputs guide_brush_voronoi_mosaic_get_inputs
#define w_brush_init guide_brush_voronoi_mosaic_init
#define w_brush_set_param guide_brush_voronoi_mosaic_set_param
#define w_brush_stroke_begin guide_brush_voronoi_mosaic_stroke_begin
#define w_brush_stroke_end guide_brush_voronoi_mosaic_stroke_end
#define w_brush_render_dab guide_brush_voronoi_mosaic_render_dab

#include "voronoi_mosaic.c"

#include "quadro_brush_plugin.h"
void guide_brush_voronoi_mosaic_seed(uint32_t seed) { w_brush_srand(seed); }
