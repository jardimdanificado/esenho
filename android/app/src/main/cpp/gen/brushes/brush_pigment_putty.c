/* Auto-generated wrapper for pigment_putty */
#define w_brush_get_info brush_pigment_putty_get_info
#define w_brush_get_inputs brush_pigment_putty_get_inputs
#define w_brush_init brush_pigment_putty_init
#define w_brush_set_param brush_pigment_putty_set_param
#define w_brush_stroke_begin brush_pigment_putty_stroke_begin
#define w_brush_stroke_end brush_pigment_putty_stroke_end
#define w_brush_render_dab brush_pigment_putty_render_dab
#define w_brush_set_context brush_pigment_putty_set_context

#define MEDIA_TOOL STUDIO_PIGMENT_PUTTY
#define STUDIO_BUNDLES 0
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_TILT)
static int media_params[] = {92, 78, 86, 68};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"pigment_putty\",\"title\":\"Massa pigmentada\",\"category\":\"Paint\",\"spacing\":0.08,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\",\"tilt\",\"heightMap\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":92,\"unit\":\"%\"},{\"name\":\"Plasticidade\",\"min\":0,\"max\":100,\"default\":78,\"unit\":\"%\"},{\"name\":\"Espessura\",\"min\":0,\"max\":100,\"default\":86,\"unit\":\"%\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":68,\"unit\":\"%\"}]}";
}
