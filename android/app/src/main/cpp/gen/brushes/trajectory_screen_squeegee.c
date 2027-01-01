/* Auto-generated wrapper for screen_squeegee */
#define w_brush_get_info trajectory_brush_screen_squeegee_get_info
#define w_brush_get_inputs trajectory_brush_screen_squeegee_get_inputs
#define w_brush_init trajectory_brush_screen_squeegee_init
#define w_brush_set_param trajectory_brush_screen_squeegee_set_param
#define w_brush_stroke_begin trajectory_brush_screen_squeegee_stroke_begin
#define w_brush_stroke_end trajectory_brush_screen_squeegee_stroke_end
#define w_brush_render_dab trajectory_brush_screen_squeegee_render_dab
#define w_brush_set_context trajectory_brush_screen_squeegee_set_context

#define MEDIA_TOOL STUDIO_SCREEN_SQUEEGEE
#define STUDIO_BUNDLES 0
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR)
static int media_params[] = {95, 4, 49, 23, 73};
static const int media_lo[] = {0, 2, 0, 0, 0};
static const int media_hi[] = {100, 14, 100, 100, 180};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"screen_squeegee\",\"title\":\"Rodo de serigrafia\",\"category\":\"Paint\",\"spacing\":0.06,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":95,\"unit\":\"%\"},{\"name\":\"Passo da malha (px)\",\"min\":2,\"max\":14,\"default\":4,\"unit\":\"\"},{\"name\":\"Filamentos\",\"min\":0,\"max\":100,\"default\":49,\"unit\":\"%\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":23,\"unit\":\"%\"},{\"name\":\"Ângulo do rodo\",\"min\":0,\"max\":180,\"default\":73,\"unit\":\"°\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_screen_squeegee_seed(uint32_t seed) { w_brush_srand(seed); }
