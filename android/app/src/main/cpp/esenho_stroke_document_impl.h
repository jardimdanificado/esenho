/* Included by recorder_impl after the replay dispatcher. Drawing thread only. */
#include "esenho_portable_io.h"
typedef struct stroke_layer_state {
    int layer, width, height;
    uint32_t flags;
    uint64_t reference;
    uint32_t *base;
    uint8_t *base_water, *base_height, *water, *height_map;
    struct stroke_layer_state *next;
} stroke_layer_state;
static stroke_layer_state *stroke_layers;
static int stroke_map_owner=-1;
static size_t stroke_checkpoint_bytes;
static double stroke_last_replay_ms;
static int stroke_last_replay_count;
static void stroke_recount(void) {
    stroke_bytes=stroke_count*sizeof(*stroke_objects);
    for(size_t i=0;i<stroke_count;i++) stroke_bytes+=stroke_objects[i].sample_count*
        (sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size());
}
static size_t stroke_layer_pixels(const stroke_layer_state *b) { return (size_t)b->width*b->height; }
static void stroke_layer_validate(stroke_layer_state *b);
static uint64_t stroke_pixel_hash(int layer) {
    uint32_t *p=w_layer_get_pixels(layer); uint64_t h=14695981039346656037ULL;
    size_t n=(size_t)w_layer_get_width(layer)*w_layer_get_height(layer);
    if(!p) return 0;
    for(size_t i=0;i<n;i++) h=(h^p[i])*1099511628211ULL;
    return h;
}
static stroke_layer_state *stroke_layer_find(int layer) {
    for(stroke_layer_state *b=stroke_layers;b;b=b->next) if(b->layer==layer) return b;
    return NULL;
}
static void stroke_layer_free(stroke_layer_state *b) {
    stroke_checkpoint_bytes-=stroke_layer_pixels(b)*8;
    free(b->base); free(b);
}
static void stroke_layers_clear(void) {
    while(stroke_layers) { stroke_layer_state *b=stroke_layers; stroke_layers=b->next; stroke_layer_free(b); }
    stroke_map_owner=-1;
}
static void stroke_layer_drop(int layer) {
    stroke_layer_state **at=&stroke_layers;
    while(*at) { stroke_layer_state *b=*at; if(b->layer==layer) { *at=b->next; stroke_layer_free(b); break; } at=&b->next; }
    for(size_t i=0;i<stroke_count;) {
        if(stroke_objects[i].layer==layer) {
            stroke_free(&stroke_objects[i]); memmove(stroke_objects+i,stroke_objects+i+1,(--stroke_count-i)*sizeof(*stroke_objects));
        } else i++;
    }
    stroke_recount();
}
void esenho_stroke_layer_forget(int layer) { stroke_layer_drop(layer); if(stroke_map_owner==layer) stroke_map_owner=-1; }
int esenho_stroke_recording_enabled(void) { return stroke_enabled; }
static stroke_layer_state *stroke_layer_new(int layer) {
    int w=w_layer_get_width(layer), h=w_layer_get_height(layer);
    size_t n=(size_t)w*h;
    if(w<=0 || h<=0 || w!=get_width() || h!=get_height() ||
       n>128u*1024u*1024u/8 || stroke_checkpoint_bytes+n*8>128u*1024u*1024u) return NULL;
    stroke_layer_state *b=calloc(1,sizeof(*b));
    if(!b) return NULL;
    b->base=calloc(n,8);
    if(!b->base) { free(b); return NULL; }
    b->layer=layer; b->width=w; b->height=h;
    b->base_water=(uint8_t*)(b->base+n); b->base_height=b->base_water+n;
    b->water=b->base_height+n; b->height_map=b->water+n;
    b->next=stroke_layers; stroke_layers=b; stroke_checkpoint_bytes+=n*8;
    return b;
}
void esenho_stroke_layer_select(int layer) {
    if(!stroke_enabled || stroke_replaying || stroke_map_owner==layer) return;
    size_t n=(size_t)get_width()*get_height();
    stroke_layer_state *old=stroke_layer_find(stroke_map_owner), *next=stroke_layer_find(layer);
    if(old && stroke_layer_pixels(old)==n) {
        if(!stroke_pending.sample_count) stroke_layer_validate(old);
        memcpy(old->water,w_get_water_map(),n); memcpy(old->height_map,w_get_height_map(),n);
    }
    if(next && stroke_layer_pixels(next)==n) {
        memcpy(w_get_water_map(),next->water,n); memcpy(w_get_height_map(),next->height_map,n);
    } else if(stroke_map_owner!=-1 || w_layer_get_active()!=layer) { memset(w_get_water_map(),0,n); memset(w_get_height_map(),0,n); }
    stroke_map_owner=layer;
}
static void stroke_layer_checkpoint(stroke_layer_state *b, uint32_t flags) {
    size_t n=stroke_layer_pixels(b);
    for(size_t i=0;i<stroke_count;i++) {
        esenho_stroke_object_t *s=&stroke_objects[i];
        if(s->layer!=b->layer) continue;
        s->limitations|=flags|ESENHO_STROKE_FLATTENED;
        for(size_t k=0;k<s->sample_count;k++) free(s->samples[k].core);
        free(s->samples); s->samples=NULL; s->sample_count=0;
    }
    memcpy(b->base,w_layer_get_pixels(b->layer),n*4);
    if(stroke_map_owner==b->layer) {
        memcpy(b->water,w_get_water_map(),n); memcpy(b->height_map,w_get_height_map(),n);
    }
    memcpy(b->base_water,b->water,n); memcpy(b->base_height,b->height_map,n);
    b->flags|=flags; b->reference=stroke_pixel_hash(b->layer); stroke_recount();
}
static void stroke_layer_validate(stroke_layer_state *b) {
    if(b->width!=w_layer_get_width(b->layer) || b->height!=w_layer_get_height(b->layer)) return;
    size_t n=stroke_layer_pixels(b);
    if(b->reference!=stroke_pixel_hash(b->layer) ||
       (stroke_map_owner==b->layer && (memcmp(b->water,w_get_water_map(),n) || memcmp(b->height_map,w_get_height_map(),n))))
        stroke_layer_checkpoint(b,ESENHO_STROKE_RASTER_CHANGE);
}
static void stroke_layers_sync(void) {
    /* Live ink/maps differ from the last completed checkpoint by design. */
    if(stroke_pending.sample_count || stroke_replaying) return;
    for(stroke_layer_state *b=stroke_layers;b;) {
        stroke_layer_state *next=b->next;
        if(b->width!=w_layer_get_width(b->layer) || b->height!=w_layer_get_height(b->layer) || !w_layer_get_pixels(b->layer))
            stroke_layer_drop(b->layer);
        else stroke_layer_validate(b);
        b=next;
    }
}
static void stroke_layer_begin(int layer) {
    esenho_stroke_layer_select(layer);
    stroke_layer_state *b=stroke_layer_find(layer);
    if(b && (b->width!=get_width() || b->height!=get_height())) { stroke_layer_drop(layer); b=NULL; }
    if(!b) {
        b=stroke_layer_new(layer);
        if(!b) { stroke_overflow=1; return; }
        stroke_layer_checkpoint(b,0);
    } else stroke_layer_validate(b);
}
void esenho_stroke_layer_prepare(int layer) {
    /* History must retain material maps even before the first object exists. */
    if(stroke_enabled && !stroke_replaying && !stroke_pending.sample_count &&
       w_layer_get_width(layer)==get_width() && w_layer_get_height(layer)==get_height())
        stroke_layer_begin(layer);
}
static void stroke_layer_end(int layer, uint32_t flags) {
    stroke_layer_state *b=stroke_layer_find(layer); if(!b) return;
    size_t n=stroke_layer_pixels(b);
    memcpy(b->water,w_get_water_map(),n); memcpy(b->height_map,w_get_height_map(),n);
    b->reference=stroke_pixel_hash(layer);
    if(flags) stroke_layer_checkpoint(b,flags);
}
void esenho_stroke_flatten(void) { esenho_stroke_recording_clear(); }

static void stroke_object_io(ep_io *io, esenho_stroke_object_t *s) {
    ep_string(io,s->brush_id,sizeof(s->brush_id)); ep_string(io,s->tool_id,sizeof(s->tool_id));
    s->surface=ep_i32(io,s->surface); s->alpha_lock=ep_i32(io,s->alpha_lock); s->clipping=ep_i32(io,s->clipping);
    s->seed=ep_u32(io,s->seed); s->plugin_seed=ep_u32(io,s->plugin_seed); s->limitations=ep_u32(io,s->limitations);
    s->color=ep_i32(io,s->color);
    if(s->surface<0 || s->surface>9 || (s->alpha_lock!=0 && s->alpha_lock!=1) ||
       (s->clipping!=0 && s->clipping!=1)) { io->failed=1; return; }
    for(int i=0;i<4;i++) s->bounds[i]=ep_float(io,s->bounds[i]);
    uint32_t count=ep_u32(io,(uint32_t)s->sample_count);
    if(count>stroke_budget/(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size()) ||
       (s->limitations && count) || (!s->limitations && count<2)) { io->failed=1; return; }
    if(io->reading) {
        s->samples=calloc(count,sizeof(*s->samples));
        if(count && !s->samples) { io->failed=1; return; }
        s->sample_count=count;
    }
    for(size_t i=0;i<count && !io->failed;i++) {
        esenho_stroke_sample_t *p=&s->samples[i];
        p->phase=ep_i32(io,p->phase); p->color=ep_i32(io,p->color); p->eraser=ep_i32(io,p->eraser);
        p->pressure=ep_i32(io,p->pressure); p->tilt_x=ep_i32(io,p->tilt_x); p->tilt_y=ep_i32(io,p->tilt_y);
        p->x0=ep_float(io,p->x0); p->y0=ep_float(io,p->y0); p->x1=ep_float(io,p->x1); p->y1=ep_float(io,p->y1);
        p->event_ns=ep_i64(io,p->event_ns); p->render_ns=ep_i64(io,p->render_ns);
        if(p->event_ns<0 || p->render_ns<0 || (i && p->event_ns<s->samples[i-1].event_ns) ||
           (i && p->render_ns && p->render_ns<s->samples[i-1].render_ns)) { io->failed=1; break; }
        esenho_stroke_host_t *h=&p->host;
        h->size=ep_float(io,h->size); h->spacing=ep_float(io,h->spacing);
        h->opacity=ep_float(io,h->opacity); h->flow=ep_float(io,h->flow); h->gamma=ep_float(io,h->gamma);
        h->pressure_min=ep_i32(io,h->pressure_min); h->pressure_max=ep_i32(io,h->pressure_max);
        h->pressure_curve=ep_i32(io,h->pressure_curve); h->symmetry=ep_i32(io,h->symmetry); h->speed_mode=ep_i32(io,h->speed_mode);
        h->param_count=ep_i32(io,h->param_count);
        if(h->param_count<0 || h->param_count>ESENHO_STROKE_MAX_PARAMS ||
           p->phase!=(i==0?0:i==count-1?2:1) || fabsf(p->x0)>1000000 || fabsf(p->y0)>1000000 ||
           fabsf(p->x1)>1000000 || fabsf(p->y1)>1000000 || h->size<0 || h->size>65536 ||
           h->opacity<0 || h->opacity>1 || h->flow<0 || h->flow>1 || h->gamma<=0 || h->gamma>100 ||
           h->pressure_min<0 || h->pressure_max>100 || h->pressure_min>=h->pressure_max ||
           h->pressure_curve<0 || h->pressure_curve>4 || h->spacing< -1 || h->spacing>1 ||
           h->symmetry<0 || h->symmetry>4 || (h->speed_mode!=0 && h->speed_mode!=1)) { io->failed=1; break; }
        for(int j=0;j<h->param_count;j++) h->params[j]=ep_i32(io,h->params[j]);
        uint8_t core[1024]; uint32_t bytes=io->reading?0:w_brush_snapshot_export(p->core,core,sizeof(core));
        bytes=ep_u32(io,bytes);
        if(!bytes || bytes>sizeof(core)) { io->failed=1; break; }
        ep_data(io,core,bytes);
        if(io->reading && !io->failed) {
            p->core=malloc(w_brush_snapshot_size());
            if(!p->core || !w_brush_snapshot_import(p->core,core,bytes)) io->failed=1;
        }
    }
}
uint8_t *esenho_stroke_layer_export(int layer, size_t *size) {
    *size=0;
    if(stroke_pending.sample_count) return NULL;
    stroke_layers_sync();
    ep_io io={0};
    ep_u32(&io,0x4f534545); /* EESO */ ep_u32(&io,1);
    ep_u32(&io,get_width()); ep_u32(&io,get_height());
    stroke_layer_state *b=stroke_layer_find(layer);
    ep_u32(&io,b!=NULL);
    if(b) {
        size_t n=stroke_layer_pixels(b);
        ep_u32(&io,b->flags);
        for(size_t i=0;i<n;i++) ep_u32(&io,b->base[i]);
        ep_data(&io,b->base_water,n*4); /* base water, base height, current water, current height */
    }
    size_t count=0; for(size_t i=0;i<stroke_count;i++) count+=stroke_objects[i].layer==layer;
    ep_u32(&io,count);
    for(size_t i=0;i<stroke_count && !io.failed;i++) if(stroke_objects[i].layer==layer) stroke_object_io(&io,&stroke_objects[i]);
    if(io.failed) { free(io.data); return NULL; }
    *size=io.pos; return io.data;
}
int esenho_stroke_layer_import(int layer, const uint8_t *data, size_t size) {
    if(stroke_pending.sample_count || size>512u*1024u*1024u) return 0;
    ep_io io={.data=(uint8_t*)data,.size=size,.reading=1};
    if(ep_u32(&io,0)!=0x4f534545 || ep_u32(&io,0)!=1 || ep_u32(&io,0)!=(uint32_t)get_width() ||
       ep_u32(&io,0)!=(uint32_t)get_height() || w_layer_get_width(layer)!=get_width() || w_layer_get_height(layer)!=get_height()) return 0;
    /* Parse into a temporary checkpoint/list. Publish only a fully valid payload. */
    stroke_layer_state *b=NULL; esenho_stroke_object_t *objects=NULL;
    uint32_t has_base=ep_u32(&io,0), count=0;
    if(has_base>1) return 0;
    if(has_base) {
        b=stroke_layer_new(layer);
        if(!b) return 0;
        stroke_layers=b->next; b->next=NULL;
        size_t n=stroke_layer_pixels(b);
        b->flags=ep_u32(&io,0);
        for(size_t i=0;i<n && !io.failed;i++) b->base[i]=ep_u32(&io,0);
        ep_data(&io,b->base_water,n*4);
    }
    count=ep_u32(&io,0);
    if(count>100000 || (count && !b) || count>size/40) io.failed=1;
    if(!io.failed && count) { objects=calloc(count,sizeof(*objects)); if(!objects) io.failed=1; }
    size_t bytes=0;
    for(uint32_t i=0;i<count && !io.failed;i++) {
        objects[i].layer=layer; objects[i].width=get_width(); objects[i].height=get_height();
        stroke_object_io(&io,&objects[i]);
        bytes+=sizeof(*objects)+objects[i].sample_count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size());
        if(bytes>stroke_budget) io.failed=1;
        if(!objects[i].limitations && strcmp(objects[i].brush_id,"classic") &&
           strcmp(objects[i].brush_id,"parametric") && strcmp(objects[i].brush_id,"particle_spray")) io.failed=1;
    }
    size_t replaced=0;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer)
        replaced+=sizeof(*stroke_objects)+stroke_objects[i].sample_count*
            (sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size());
    if(io.failed || io.pos!=size || bytes+stroke_bytes-replaced>stroke_budget) goto fail;
    esenho_stroke_object_t *all=realloc(stroke_objects,(stroke_count+count+1)*sizeof(*all));
    if(!all) goto fail;
    stroke_objects=all;
    stroke_layer_drop(layer);
    if(b) { b->reference=stroke_pixel_hash(layer); b->next=stroke_layers; stroke_layers=b; }
    if(count) memcpy(stroke_objects+stroke_count,objects,count*sizeof(*objects));
    stroke_count+=count; free(objects); stroke_recount();
    if(b && stroke_map_owner==layer) {
        size_t n=stroke_layer_pixels(b); memcpy(w_get_water_map(),b->water,n); memcpy(w_get_height_map(),b->height_map,n);
    }
    return 1;
fail:
    if(objects) { for(uint32_t i=0;i<count;i++) stroke_free(&objects[i]); free(objects); }
    if(b) stroke_layer_free(b);
    return 0;
}

int esenho_stroke_edit_object(size_t index, int action, float dx, float dy, int color) {
    if(!stroke_enabled || stroke_pending.sample_count || index>=stroke_count || !isfinite(dx) || !isfinite(dy) ||
       fabsf(dx)>100000 || fabsf(dy)>100000) return -1;
    esenho_stroke_object_t *s=&stroke_objects[index];
    int layer=s->layer;
    stroke_layer_state *b=stroke_layer_find(layer); if(!b) return -1;
    stroke_layers_sync(); b=stroke_layer_find(layer);
    s=index<stroke_count?&stroke_objects[index]:NULL;
    if(!b || !s || s->layer!=layer || s->limitations || b->width!=get_width() || b->height!=get_height()) return -1;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer && !stroke_objects[i].limitations) {
        const char *id=stroke_objects[i].brush_id;
        if(strcmp(id,"classic") && !native_find_brush(id)) return -1;
    }
    if(action<ESENHO_EDIT_MOVE || action>ESENHO_EDIT_PARAMS) return -1;
    if(action==ESENHO_EDIT_RECOLOR) {
        for(size_t i=0;i<s->sample_count;i++) if(s->samples[i].eraser) return -1;
    }
    if((action==ESENHO_EDIT_SCALE && (dx<.25f || dx>4)) ||
       (action==ESENHO_EDIT_PARAMS && (dx<.25f || dx>4 || dy<0 || dy>4))) return -1;
    if(action==ESENHO_EDIT_MOVE || action==ESENHO_EDIT_SCALE) {
        float cx=(s->bounds[0]+s->bounds[2])*.5f, cy=(s->bounds[1]+s->bounds[3])*.5f;
        for(size_t i=0;i<s->sample_count;i++) {
            esenho_stroke_sample_t *p=&s->samples[i];
            float v[4]={p->x0,p->y0,p->x1,p->y1};
            for(int j=0;j<4;j++) {
                float c=j%2?cy:cx;
                float x=action==ESENHO_EDIT_SCALE?c+(v[j]-c)*dx:v[j]+(j%2?dy:dx);
                if(!isfinite(x) || fabsf(x)>1000000) return -1;
            }
        }
    }
    size_t destination=index;
    if(action==ESENHO_EDIT_ORDER) {
        if(dx!=1 && dx!=-1) return -1;
        for(int64_t i=(int64_t)index+(int)dx;i>=0 && i<(int64_t)stroke_count;i+=(int)dx)
            if(stroke_objects[i].layer==layer && !stroke_objects[i].limitations) { destination=i; break; }
        if(destination==index) return -1;
    }
    /* Allocate the complete duplicate before changing either the log or pixels. */
    esenho_stroke_object_t copy={0};
    if(action==ESENHO_EDIT_DUPLICATE) {
        size_t bytes=sizeof(copy)+s->sample_count*(sizeof(*s->samples)+w_brush_snapshot_size());
        if(stroke_bytes+bytes>stroke_budget) return -1;
        copy=*s; copy.samples=calloc(s->sample_count,sizeof(*copy.samples));
        if(!copy.samples) return -1;
        for(size_t i=0;i<s->sample_count;i++) {
            copy.samples[i]=s->samples[i]; copy.samples[i].core=malloc(w_brush_snapshot_size());
            if(!copy.samples[i].core) { copy.sample_count=i; stroke_free(&copy); return -1; }
            memcpy(copy.samples[i].core,s->samples[i].core,w_brush_snapshot_size());
        }
    }
    void *saved=malloc(w_brush_snapshot_size()); if(!saved) { stroke_free(&copy); return -1; }
    w_brush_snapshot_capture(saved); esenho_stroke_host_t host=stroke_host_capture();
    const native_brush_t *brush=g_current_brush;
    int active=w_layer_get_active(), surface=esenho_surface, alpha=w_layer_get_alpha_lock(layer), clipping=w_layer_get_clipping(layer);
    int32_t selection[6]; w_select_get_info(selection);
    if(selection[0]) { free(saved); stroke_free(&copy); return -1; } /* Keep the editor's selection intact. */
    int64_t start=stroke_now();
    int result=(int)index;
    if(action==ESENHO_EDIT_DELETE) {
        stroke_free(s); memmove(s,s+1,(--stroke_count-index)*sizeof(*s)); result=-2;
    } else if(action==ESENHO_EDIT_DUPLICATE) {
        esenho_stroke_object_t *all=realloc(stroke_objects,(stroke_count+1)*sizeof(*all));
        if(!all) { stroke_free(&copy); free(saved); return -1; }
        stroke_objects=all;
        memmove(all+index+2,all+index+1,(stroke_count-index-1)*sizeof(*all));
        all[index+1]=copy; stroke_count++; result=(int)index+1;
    } else if(action==ESENHO_EDIT_ORDER) {
        esenho_stroke_object_t temp=*s;
        *s=stroke_objects[destination]; stroke_objects[destination]=temp; result=(int)destination;
    } else {
        float cx=(s->bounds[0]+s->bounds[2])*.5f, cy=(s->bounds[1]+s->bounds[3])*.5f;
        if(action==ESENHO_EDIT_RECOLOR) s->color=color;
        if(action==ESENHO_EDIT_MOVE) {
            s->bounds[0]+=dx; s->bounds[2]+=dx; s->bounds[1]+=dy; s->bounds[3]+=dy;
        }
        if(action==ESENHO_EDIT_SCALE) for(int j=0;j<4;j++) {
            float center=j%2?cy:cx;
            s->bounds[j]=center+(s->bounds[j]-center)*dx;
        }
        for(size_t i=0;i<s->sample_count;i++) {
            esenho_stroke_sample_t *p=&s->samples[i];
            if(action==ESENHO_EDIT_MOVE) { p->x0+=dx; p->x1+=dx; p->y0+=dy; p->y1+=dy; }
            if(action==ESENHO_EDIT_SCALE) {
                p->x0=cx+(p->x0-cx)*dx; p->x1=cx+(p->x1-cx)*dx;
                p->y0=cy+(p->y0-cy)*dx; p->y1=cy+(p->y1-cy)*dx;
            }
            if(action==ESENHO_EDIT_RECOLOR) p->color=color;
            if(action==ESENHO_EDIT_PARAMS) {
                if(dx!=1.f) p->host.size=fminf(100,fmaxf(1,p->host.size*dx));
                if(dy!=1.f) p->host.opacity=fminf(1,fmaxf(0,p->host.opacity*dy));
                w_brush_snapshot_multiply(p->core,dx,dy);
            }
        }
    }
    stroke_recount();
    esenho_stroke_layer_select(layer);
    size_t n=stroke_layer_pixels(b);
    memcpy(w_layer_get_pixels(layer),b->base,n*4);
    memcpy(w_get_water_map(),b->base_water,n); memcpy(w_get_height_map(),b->base_height,n);
    stroke_last_replay_count=0;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer && !stroke_objects[i].limitations) {
        esenho_stroke_recording_replay(i,layer); stroke_last_replay_count++;
        int32_t bounds[4]; w_stroke_dirty_get(bounds);
        /* Invisible/off-canvas strokes retain selectable geometry. */
        if(bounds[2]>=bounds[0] && bounds[3]>=bounds[1])
            for(int j=0;j<4;j++) stroke_objects[i].bounds[j]=(float)bounds[j];
    }
    stroke_layer_end(layer,0);
    w_mark_layer_dirty_rect(layer,0,0,b->width-1,b->height-1);
    g_current_brush=brush;
    if(brush && brush->init) brush->init(get_width(),get_height());
    refresh_procedural_inputs();
    w_brush_snapshot_restore(saved,1); stroke_host_restore(&host); free(saved);
    esenho_surface=surface; g_procedural_last_ns=0;
    w_layer_set_alpha_lock(layer,alpha); w_layer_set_clipping(layer,clipping);
    w_layer_select(active); esenho_stroke_layer_select(active);
    stroke_last_replay_ms=(stroke_now()-start)/1000000.;
    return result;
}

int esenho_stroke_edit(size_t index, int remove, float dx, float dy) {
    return esenho_stroke_edit_object(index,remove?ESENHO_EDIT_DELETE:ESENHO_EDIT_MOVE,dx,dy,0)!=-1;
}
