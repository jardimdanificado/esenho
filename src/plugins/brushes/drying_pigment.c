#include "quadro_brush_plugin.h"
static int _dry=65,_edge=72,_grain=42,_load=78;
const char* w_brush_get_info(void){return "{\"name\":\"drying_pigment\",\"title\":\"Drying Pigment\",\"category\":\"Paint Physics\",\"spacing\":0.10,\"minRadius\":2,\"maxRadius\":120,\"params\":[{\"name\":\"Drying Texture\",\"min\":0,\"max\":100,\"default\":65,\"unit\":\"%\"},{\"name\":\"Edge Deposit\",\"min\":0,\"max\":100,\"default\":72,\"unit\":\"%\"},{\"name\":\"Paper Grain\",\"min\":0,\"max\":100,\"default\":42,\"unit\":\"%\"},{\"name\":\"Pigment Load\",\"min\":10,\"max\":100,\"default\":78,\"unit\":\"%\"}]}";}
void w_brush_init(int w,int h){}
void w_brush_set_param(int i,int v){if(i==0)_dry=v;else if(i==1)_edge=v;else if(i==2)_grain=v;else if(i==3)_load=v;}
void w_brush_stroke_begin(float x,float y,float p,float tx,float ty,uint32_t c,int e){w_brush_srand((uint32_t)(x*197+y*331+0xD12A));}
void w_brush_stroke_end(void){}
void w_brush_render_dab(uint32_t*px,int w,int h,float cx,float cy,float r,float pressure,float angle,float speed,uint32_t color,int erase){
 if(!px||w<1||h<1||!(r>0))return;int x0=(int)(cx-r-1),x1=(int)(cx+r+1),y0=(int)(cy-r-1),y1=(int)(cy+r+1);if(x0<0)x0=0;if(y0<0)y0=0;if(x1>=w)x1=w-1;if(y1>=h)y1=h-1;
 float inv=1.0f/(r*r),dry=_dry*.01f,edge=_edge*.01f,grain=_grain*.01f,load=_load*.01f;
 uint32_t cr=w_color_get_r(color),cg=w_color_get_g(color),cb=w_color_get_b(color);
 for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
  float dx=x-cx,dy=y-cy,d2=dx*dx+dy*dy;if(r>=3&&d2>r*r)continue;
  if(r<3){float f=w_brush_fine_falloff(dx,dy,r)*load*pressure;if(f<0.02f)continue;uint32_t a=(uint32_t)(f*255);uint32_t src=(color&0x00ffffffu)|(a<<24);uint32_t*p=&px[y*w+x];if(erase)*p=w_brush_erase(*p,src,255);else *p=w_brush_blend_over(src,*p,255);continue;}
  float t=1.0f-d2*inv;
  /* Evaporation pools darker pigment along the wet boundary while world-anchored paper tooth persists across overdraw. */
  float tooth=w_brush_paper((float)x,(float)y,5.5f);
  float rim=edge/(1.0f+((t-0.14f)*(t-0.14f))*95.0f)*(0.45f+0.75f*tooth);
  float gran=1.0f-grain*dry*(tooth-0.36f)*2.1f;
  if(gran<0.08f)gran=0.08f;if(gran>1.25f)gran=1.25f;
  float coverage=(0.06f+t*0.18f+rim*0.36f)*gran*load*pressure;
  if(coverage<0.02f)continue;if(coverage>0.92f)coverage=0.92f;
  float shade=1.0f-rim*0.38f-(1.0f-tooth)*0.12f;if(shade<0.48f)shade=0.48f;
  uint32_t sr=(uint32_t)(cr*shade),sg=(uint32_t)(cg*shade),sb=(uint32_t)(cb*shade);
  uint32_t a=(uint32_t)(coverage*255.0f);
  uint32_t src=w_color_pack(sr,sg,sb,a);
  uint32_t*p=&px[y*w+x];if(erase)*p=w_brush_erase(*p,src,255);else *p=w_brush_blend_over(src,*p,255);
 }
}
