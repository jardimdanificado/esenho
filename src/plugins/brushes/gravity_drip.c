#include "quadro_brush_plugin.h"

static int _length = 36, _gravity = 85, _load = 72, _spread = 35;
const char* w_brush_get_info(void) {
  return "{\"name\":\"gravity_drip\",\"title\":\"Gravity Drip Paint\",\"category\":\"Paint Physics\",\"spacing\":0.08,\"minRadius\":3,\"maxRadius\":100,\"params\":[{\"name\":\"Drip Length\",\"min\":4,\"max\":100,\"default\":36,\"unit\":\"px\"},{\"name\":\"Gravity\",\"min\":0,\"max\":100,\"default\":85,\"unit\":\"%\"},{\"name\":\"Paint Load\",\"min\":10,\"max\":100,\"default\":72,\"unit\":\"%\"},{\"name\":\"Drip Spread\",\"min\":0,\"max\":100,\"default\":35,\"unit\":\"%\"}]}";
}
void w_brush_init(int w,int h) {}
void w_brush_set_param(int i,int v) { if(i==0)_length=v; else if(i==1)_gravity=v; else if(i==2)_load=v; else if(i==3)_spread=v; }
void w_brush_stroke_begin(float x,float y,float p,float tx,float ty,uint32_t c,int e) { w_brush_srand((uint32_t)(x*173+y*313+0x93471)); }
void w_brush_stroke_end(void) {}
static float drip_hash(int a, int b) {
 uint32_t h=(uint32_t)a*374761393u^(uint32_t)b*668265263u^0x9e3779b9u;
 h=(h^(h>>13))*1274126177u;
 return (float)((h^(h>>16))&65535u)/65535.0f;
}
void w_brush_render_dab(uint32_t *px,int w,int h,float cx,float cy,float r,float pressure,float angle,float speed,uint32_t color,int erase) {
 if(!px||w<1||h<1||!(r>0))return;
 float grav=_gravity/100.0f, load=_load/100.0f, spread=_spread/100.0f;
 float max_len=(r>=3.0f)?_length*(0.30f+0.90f*pressure)*grav:0.0f;
 int x0=(int)(cx-r-2),x1=(int)(cx+r+2),y0=(int)(cy-r-2),y1=(int)(cy+r+max_len+4);
 if(x0<0)x0=0;if(y0<0)y0=0;if(x1>=w)x1=w-1;if(y1>=h)y1=h-1;
 int cell=r>=10.0f?7:(r>=5.0f?5:4);
 float prob=0.18f+0.34f*load*pressure;
 for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
  float dx=x-cx,dy=y-cy,d2=dx*dx+dy*dy;
  float seed=0.0f;
  if(r<3.0f){
   if(dy>r+2.0f||dy<-r-2.0f)continue;
   seed=w_brush_fine_falloff(dx,dy,r)*load*pressure;
  } else if(d2<=r*r){
   float edge=1.0f-d2/(r*r);
   seed=edge*edge*(3.0f-2.0f*edge)*load*pressure;
  }
  float drip=0.0f;
  if(r>=3.0f&&max_len>1.5f&&dx>=-r*0.85f&&dx<=r*0.85f){
   int col_id=(int)w_floorf((float)x/(float)cell);
   float gate=drip_hash(col_id, 17);
   if(gate<prob){
    float col_cx=(col_id+0.25f+0.50f*drip_hash(col_id,41))*(float)cell;
    float col_dx=col_cx-cx;
    if(col_dx>=-r*0.82f&&col_dx<=r*0.82f){
     float start=cy+w_sqrtf((r*r-col_dx*col_dx)>0.0f?(r*r-col_dx*col_dx):0.0f)*0.55f;
     float dlen=max_len*(0.30f+0.70f*drip_hash(col_id,73));
     float down=(float)y-start;
     if(down>=0.0f&&down<=dlen+2.5f){
      float t=down/(dlen+0.01f);
      float wobble=w_sinf(down*0.18f+col_id*1.7f)*spread*1.4f;
      float width=(0.85f+1.15f*load)*(1.0f-0.55f*t);
      if(t>0.78f&&t<=1.12f)width+=0.75f*w_sinf((t-0.78f)/0.34f*3.14159f);
      float lateral=w_fabsf((float)x-(col_cx+wobble));
      if(lateral<width){
       float prof=1.0f-lateral/(width+0.01f);
       float tip=(t>1.0f)?(1.0f-(t-1.0f)/0.14f):1.0f;
       if(tip>0.0f)drip=prof*tip*(0.72f+0.28f*t)*load*pressure;
      }
     }
    }
   }
  }
  float a=seed>drip?seed:drip; if(a<0.015f)continue;
  if(a>1.0f)a=1.0f;
  uint32_t alpha=(uint32_t)(a*255.0f); if(alpha>255)alpha=255;
  uint32_t src=(color&0x00ffffffu)|(alpha<<24); uint32_t *p=&px[y*w+x];
  if(erase)*p=w_brush_erase(*p,src,255);else *p=w_brush_blend_over(src,*p,255);
 }
}
