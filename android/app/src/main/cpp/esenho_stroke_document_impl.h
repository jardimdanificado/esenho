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
static int stroke_migration_color=(int)0xff000000u;
void esenho_stroke_migration_defaults(int color) { stroke_migration_color=color; }
static size_t stroke_extra_bytes(const esenho_stroke_object_t *s) {
    return (s->legacy_json?strlen(s->legacy_json)+1:0)+(s->object_json?strlen(s->object_json)+1:0)+
        s->region_points*2*sizeof(float)+s->region_contours*sizeof(uint32_t);
}
static void stroke_recount(void) {
    stroke_bytes=stroke_count*sizeof(*stroke_objects);
    for(size_t i=0;i<stroke_count;i++) stroke_bytes+=stroke_objects[i].sample_count*
        (sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size()) +
        stroke_extra_bytes(&stroke_objects[i]);
}
static int stroke_object_clone(const esenho_stroke_object_t *source,esenho_stroke_object_t *out) {
    esenho_stroke_object_t copy=*source;
    copy.samples=NULL; copy.sample_count=0; copy.object_json=NULL; copy.legacy_json=NULL;
    copy.region_xy=NULL; copy.region_ends=NULL;
    if(source->object_json && !(copy.object_json=strdup(source->object_json))) goto fail;
    if(source->legacy_json && !(copy.legacy_json=strdup(source->legacy_json))) goto fail;
    if(source->region_points) {
        copy.region_xy=malloc(source->region_points*2*sizeof(float));
        copy.region_ends=malloc(source->region_contours*sizeof(uint32_t));
        if(!copy.region_xy || !copy.region_ends) goto fail;
        memcpy(copy.region_xy,source->region_xy,source->region_points*2*sizeof(float));
        memcpy(copy.region_ends,source->region_ends,source->region_contours*sizeof(uint32_t));
    }
    if(source->sample_count) {
        copy.samples=calloc(source->sample_count,sizeof(*copy.samples)); if(!copy.samples) goto fail;
        for(size_t i=0;i<source->sample_count;i++) {
            copy.samples[i]=source->samples[i]; copy.samples[i].core=malloc(w_brush_snapshot_size());
            copy.sample_count=i+1; if(!copy.samples[i].core) goto fail;
            memcpy(copy.samples[i].core,source->samples[i].core,w_brush_snapshot_size());
        }
    }
    *out=copy; return 1;
fail:
    stroke_free(&copy); return 0;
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
        if(s->layer!=b->layer || s->legacy_id[0]) continue;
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

static int stroke_legacy_id_valid(const char *id) {
    size_t n=id?strlen(id):0; if(!n || n>=64) return 0;
    for(size_t i=0;i<n;i++) if(!((id[i]>='a' && id[i]<='z') || (id[i]>='A' && id[i]<='Z') ||
        (id[i]>='0' && id[i]<='9') || id[i]=='-' || id[i]=='_')) return 0;
    return 1;
}
static int stroke_edit_impl(size_t index, int action, float dx, float dy, int color, esenho_stroke_object_t *replacement);

static void stroke_object_io(ep_io *io, esenho_stroke_object_t *s, int version, int *migrated) {
    int old_unpainted=0;
    if(version==2) {
        ep_string(io,s->legacy_id,sizeof(s->legacy_id));
        uint32_t len=ep_u32(io,io->reading?0:s->legacy_json?strlen(s->legacy_json):0);
        if(len>1024u*1024u || (!!len != !!s->legacy_id[0]) || (len && !stroke_legacy_id_valid(s->legacy_id))) { io->failed=1; return; }
        if(io->reading && len) {
            s->legacy_json=calloc(len+1,1); if(!s->legacy_json) { io->failed=1; return; }
        }
        if(len) {
            ep_data(io,s->legacy_json,len);
            if(io->reading && memchr(s->legacy_json,0,len)) io->failed=1;
        }
    }
    if(version>=3) {
        /* Retired v3/v4 flag: consume old files; every current stroke paints. */
        old_unpainted=ep_i32(io,0);
        if(old_unpainted!=0 && old_unpainted!=1) { io->failed=1; return; }
        if(io->reading && old_unpainted && migrated) *migrated=1;
    }
    if(version>=4) {
        ep_string(io,s->object_id,sizeof(s->object_id));
        uint32_t len=ep_u32(io,io->reading?0:s->object_json?strlen(s->object_json):0);
        if(len>1024u*1024u || (!!len != !!s->object_id[0]) || (len && !stroke_legacy_id_valid(s->object_id))) { io->failed=1; return; }
        if(io->reading && len) { s->object_json=calloc(len+1,1); if(!s->object_json) { io->failed=1; return; } }
        if(len) { ep_data(io,s->object_json,len); if(io->reading && memchr(s->object_json,0,len)) io->failed=1; }
        s->prepared=ep_i32(io,s->prepared);
        if(s->prepared!=0 && s->prepared!=1) { io->failed=1; return; }
        s->hidden=ep_i32(io,s->hidden);
        if(s->hidden!=0 && s->hidden!=1) { io->failed=1; return; }
        s->operation=ep_i32(io,s->operation); s->even_odd=ep_i32(io,s->even_odd);
        ep_string(io,s->filter_id,sizeof(s->filter_id));
        s->filter_p1=ep_i32(io,s->filter_p1); s->filter_p2=ep_i32(io,s->filter_p2);
        uint32_t points=ep_u32(io,(uint32_t)s->region_points), contours=ep_u32(io,(uint32_t)s->region_contours);
        if((s->operation!=0 && s->operation!=2 && s->operation!=3 && s->operation!=4) || s->even_odd<0 || s->even_odd>1 ||
           points>stroke_budget/(2*sizeof(float)) || contours>points/3 ||
           (!!points != !!contours) || (!!points != !!s->operation) ||
           (points && !stroke_region_workspace(get_width(),get_height(),points)) ||
           (s->operation==3 && (!native_find_filter(s->filter_id) || !stroke_filter_workspace(s->filter_id,get_width(),get_height())))) {
            io->failed=1; return;
        }
        if(io->reading && points) {
            s->region_xy=calloc(points,2*sizeof(float)); s->region_ends=calloc(contours,sizeof(uint32_t));
            if(!s->region_xy || !s->region_ends) { io->failed=1; return; }
            s->region_points=points; s->region_contours=contours;
        }
        for(size_t i=0;i<(size_t)points*2 && !io->failed;i++) {
            s->region_xy[i]=ep_float(io,s->region_xy[i]);
            if(fabsf(s->region_xy[i])>1000000) io->failed=1;
        }
        uint32_t prev=0;
        for(size_t i=0;i<contours && !io->failed;i++) {
            uint32_t end=ep_u32(io,s->region_ends[i]); s->region_ends[i]=end;
            if(end<prev || end-prev<3 || end>points || (i==contours-1 && end!=points)) io->failed=1;
            prev=end;
        }
    }
    ep_string(io,s->brush_id,sizeof(s->brush_id)); ep_string(io,s->tool_id,sizeof(s->tool_id));
    s->surface=ep_i32(io,s->surface); s->alpha_lock=ep_i32(io,s->alpha_lock); s->clipping=ep_i32(io,s->clipping);
    s->seed=ep_u32(io,s->seed); s->plugin_seed=ep_u32(io,s->plugin_seed); s->limitations=ep_u32(io,s->limitations);
    s->color=ep_i32(io,s->color);
    if(s->surface<0 || s->surface>9 || (s->alpha_lock!=0 && s->alpha_lock!=1) ||
       (s->clipping!=0 && s->clipping!=1)) { io->failed=1; return; }
    for(int i=0;i<4;i++) s->bounds[i]=ep_float(io,s->bounds[i]);
    uint32_t count=ep_u32(io,(uint32_t)s->sample_count);
    if(count>stroke_budget/(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size()) ||
       (s->limitations && count) || (!s->limitations && !s->legacy_id[0] && count<2)) { io->failed=1; return; }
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
           (version<4?p->phase!=(i==0?0:i==count-1?2:1):
               (p->phase<0 || p->phase>2 || (!i && p->phase!=0) || (i==count-1 && p->phase!=2) ||
                (i && ((s->samples[i-1].phase==2)!=(p->phase==0))))) || fabsf(p->x0)>1000000 || fabsf(p->y0)>1000000 ||
           fabsf(p->x1)>1000000 || fabsf(p->y1)>1000000 || h->size<0 || h->size>65536 ||
           h->opacity<0 || h->opacity>1 || h->flow<0 || h->flow>1 || h->gamma<=0 || h->gamma>100 ||
           h->pressure_min<0 || h->pressure_max>100 || h->pressure_min>=h->pressure_max ||
           h->pressure_curve<0 || h->pressure_curve>4 || h->spacing< -1 || h->spacing>(s->prepared?5:1) ||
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
    /* Reader-only marker lets the shared editor restore the old stored brush
     * appearance before exporting the ordinary stroke. No alternate state is kept. */
    if(io->reading && old_unpainted && s->object_json && s->object_json[0]=='{') {
        const char *rest=s->object_json+1;
        while(*rest==' ' || *rest=='\t' || *rest=='\r' || *rest=='\n') rest++;
        const char *marker=*rest=='}'?"\"legacyStrokeMigration\":true":"\"legacyStrokeMigration\":true,";
        size_t len=strlen(s->object_json), extra=strlen(marker);
        char *json=malloc(len+extra+1);
        if(!json) { io->failed=1; return; }
        json[0]='{'; memcpy(json+1,marker,extra); memcpy(json+1+extra,s->object_json+1,len);
        free(s->object_json); s->object_json=json;
    }
    /* Geometry-only old rows had no color. Retain every stored brush snapshot. */
    if(io->reading && old_unpainted && !s->color) {
        s->color=stroke_migration_color;
        for(size_t i=0;i<s->sample_count;i++) s->samples[i].color=s->color;
    }
}
uint8_t *esenho_stroke_layer_export(int layer, size_t *size) {
    *size=0;
    if(stroke_pending.sample_count) return NULL;
    stroke_layers_sync();
    ep_io io={0};
    int version=3;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer && (stroke_objects[i].object_id[0] || stroke_objects[i].operation || stroke_objects[i].hidden || stroke_objects[i].prepared)) version=4;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer)
        for(size_t j=1;j<stroke_objects[i].sample_count;j++) if(stroke_objects[i].samples[j].phase==0) version=4;
    /* Legacy JSON is a reader-only boundary. Kotlin must migrate before export. */
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer && stroke_objects[i].legacy_id[0]) return NULL;
    ep_u32(&io,0x4f534545); /* EESO */ ep_u32(&io,version);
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
    for(size_t i=0;i<stroke_count && !io.failed;i++) if(stroke_objects[i].layer==layer) stroke_object_io(&io,&stroke_objects[i],version,NULL);
    if(io.failed) { free(io.data); return NULL; }
    *size=io.pos; return io.data;
}
static int stroke_id_compare(const void *left,const void *right) {
    return strcmp(*(const char *const *)left,*(const char *const *)right);
}
int esenho_stroke_layer_import(int layer, const uint8_t *data, size_t size) {
    if(stroke_pending.sample_count || size>512u*1024u*1024u) return 0;
    ep_io io={.data=(uint8_t*)data,.size=size,.reading=1};
    if(ep_u32(&io,0)!=0x4f534545) return 0;
    uint32_t version=ep_u32(&io,0);
    if((version!=1 && version!=2 && version!=3 && version!=4) || ep_u32(&io,0)!=(uint32_t)get_width() ||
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
    size_t bytes=0; int migrated=0;
    for(uint32_t i=0;i<count && !io.failed;i++) {
        objects[i].layer=layer; objects[i].width=get_width(); objects[i].height=get_height();
        stroke_object_io(&io,&objects[i],version,&migrated);
        bytes+=sizeof(*objects)+objects[i].sample_count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size()) +
            stroke_extra_bytes(&objects[i]);
        if(bytes>stroke_budget) io.failed=1;
        if(!objects[i].legacy_id[0] && !objects[i].limitations && strcmp(objects[i].brush_id,"classic") &&
           (objects[i].prepared?!native_find_stroke_brush(objects[i].brush_id):
           (strcmp(objects[i].brush_id,"parametric") && strcmp(objects[i].brush_id,"particle_spray")))) io.failed=1;
    }
    size_t replaced=0;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer)
        replaced+=sizeof(*stroke_objects)+stroke_objects[i].sample_count*
            (sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size()) +
            stroke_extra_bytes(&stroke_objects[i]);
    if(io.failed || io.pos!=size || bytes+stroke_bytes-replaced>stroke_budget) goto fail;
    /* Object identities are global document keys; reject ambiguous projections
     * before replacing the existing layer or any owned allocation. */
    const char **keys=malloc((stroke_count+count+1)*sizeof(*keys));
    if(!keys) goto fail;
    size_t key_count=0;
    for(size_t i=0;i<count;i++) if(objects[i].object_id[0]) keys[key_count++]=objects[i].object_id;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer!=layer && stroke_objects[i].object_id[0]) keys[key_count++]=stroke_objects[i].object_id;
    qsort(keys,key_count,sizeof(*keys),stroke_id_compare);
    for(size_t i=1;i<key_count;i++) if(!strcmp(keys[i-1],keys[i])) { io.failed=1; break; }
    free(keys); if(io.failed) goto fail;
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
    if(migrated) {
        for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer && !stroke_objects[i].limitations && !stroke_objects[i].legacy_id[0]) {
            int enabled=stroke_enabled; stroke_enabled=1;
            int result=stroke_edit_impl(i,ESENHO_EDIT_MOVE,0,0,0,NULL);
            stroke_enabled=enabled; if(result<0) return 0;
            break;
        }
    }
    return 1;
fail:
    if(objects) { for(uint32_t i=0;i<count;i++) stroke_free(&objects[i]); free(objects); }
    if(b) stroke_layer_free(b);
    return 0;
}

enum { STROKE_REPLACE=ESENHO_EDIT_NODE+1 };
static int stroke_edit_impl(size_t index, int action, float dx, float dy, int color,
                            esenho_stroke_object_t *replacement) {
    if(!stroke_enabled || stroke_pending.sample_count || index>=stroke_count || !isfinite(dx) || !isfinite(dy) ||
       fabsf(dx)>100000 || fabsf(dy)>100000) return -1;
    esenho_stroke_object_t *s=&stroke_objects[index];
    int layer=s->layer;
    stroke_layer_state *b=stroke_layer_find(layer); if(!b) return -1;
    stroke_layers_sync(); b=stroke_layer_find(layer);
    s=index<stroke_count?&stroke_objects[index]:NULL;
    if(!b || !s || s->layer!=layer || s->limitations || b->width!=get_width() || b->height!=get_height()) return -1;
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer && !stroke_objects[i].limitations && !stroke_objects[i].legacy_id[0]) {
        const char *id=stroke_objects[i].brush_id;
        if(strcmp(id,"classic") && !(stroke_objects[i].prepared?native_find_stroke_brush(id):native_find_brush(id))) return -1;
    }
    if(action<ESENHO_EDIT_MOVE || action>STROKE_REPLACE || (action==STROKE_REPLACE && !replacement)) return -1;
    if(s->legacy_id[0] && action!=STROKE_REPLACE) return -1; /* Reader-only migration slot. */
    if(action==ESENHO_EDIT_NODE && (s->operation || color<0 || (size_t)color>=s->sample_count)) return -1;
    if(action==ESENHO_EDIT_RECOLOR) {
        for(size_t i=0;i<s->sample_count;i++) if(s->samples[i].eraser) return -1;
    }
    if(action==ESENHO_EDIT_NODE) {
        for(size_t i=(size_t)color;i<s->sample_count && i<=(size_t)color+1;i++) {
            const esenho_stroke_sample_t *p=&s->samples[i];
            if(fabsf(p->x0+dx)>1000000 || fabsf(p->y0+dy)>1000000 ||
               fabsf(p->x1+dx)>1000000 || fabsf(p->y1+dy)>1000000) return -1;
        }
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
    if(action==ESENHO_EDIT_MOVE || action==ESENHO_EDIT_SCALE) {
        float cx=(s->bounds[0]+s->bounds[2])*.5f,cy=(s->bounds[1]+s->bounds[3])*.5f;
        for(size_t i=0;i<s->region_points*2;i++) {
            float center=i%2?cy:cx;
            float v=action==ESENHO_EDIT_MOVE?s->region_xy[i]+(i%2?dy:dx):center+(s->region_xy[i]-center)*dx;
            if(!isfinite(v) || fabsf(v)>1000000) return -1;
        }
    }
    size_t destination=index;
    if(action==ESENHO_EDIT_ORDER) {
        if(dx!=1 && dx!=-1) return -1;
        for(int64_t i=(int64_t)index+(int)dx;i>=0 && i<(int64_t)stroke_count;i+=(int)dx)
            if(stroke_objects[i].layer==layer && !stroke_objects[i].limitations ) { destination=i; break; }
        if(destination==index) return -1;
    }
    /* Allocate the complete duplicate before changing either the log or pixels. */
    esenho_stroke_object_t copy={0};
    if(action==ESENHO_EDIT_DUPLICATE) {
        size_t bytes=sizeof(copy)+s->sample_count*(sizeof(*s->samples)+w_brush_snapshot_size())+stroke_extra_bytes(s);
        if(stroke_bytes+bytes>stroke_budget) return -1;
        if(!stroke_object_clone(s,&copy)) return -1;
        if(copy.object_id[0]) {
            static uint64_t duplicate_serial;
            snprintf(copy.object_id,sizeof(copy.object_id),"copy-%llx-%llu",(unsigned long long)stroke_now(),(unsigned long long)++duplicate_serial);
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
    if(action==STROKE_REPLACE) {
        stroke_free(s); *s=*replacement; *replacement=(esenho_stroke_object_t){0};
    } else if(action==ESENHO_EDIT_NODE) {
        /* Keep the following segment's previous endpoint connected. */
        int legacy=stroke_legacy_coordinates(s);
        esenho_stroke_sample_t *p=&s->samples[color];
        if(legacy) { p->x1+=dx; p->y1+=dy; } else { p->x0+=dx; p->y0+=dy; }
        if(color==0) { if(legacy) { p->x0+=dx; p->y0+=dy; } else { p->x1+=dx; p->y1+=dy; } }
        if((size_t)color+1<s->sample_count) {
            p=&s->samples[color+1];
            if(legacy) { p->x0+=dx; p->y0+=dy; } else { p->x1+=dx; p->y1+=dy; }
        }
    } else if(action==ESENHO_EDIT_DELETE) {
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
        for(size_t i=0;i<s->region_points*2;i++) {
            if(action==ESENHO_EDIT_MOVE) s->region_xy[i]+=i%2?dy:dx;
            if(action==ESENHO_EDIT_SCALE) { float center=i%2?cy:cx; s->region_xy[i]=center+(s->region_xy[i]-center)*dx; }
        }
        if(action==ESENHO_EDIT_PARAMS && s->operation==2) {
            unsigned alpha=(unsigned)((unsigned)s->color>>24); alpha=(unsigned)fminf(255,alpha*dy);
            s->color=(s->color&0xffffffu)|(alpha<<24);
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
    for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==layer && !stroke_objects[i].limitations && !stroke_objects[i].legacy_id[0]) {
        esenho_stroke_recording_replay(i,layer); stroke_last_replay_count++;
        int32_t bounds[4]; w_stroke_dirty_get(bounds);
        /* Invisible/off-canvas strokes retain selectable geometry. */
        if(!stroke_objects[i].operation && !stroke_objects[i].hidden && bounds[2]>=bounds[0] && bounds[3]>=bounds[1])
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

int esenho_stroke_edit_object(size_t index, int action, float a, float b, int color) {
    return stroke_edit_impl(index,action,a,b,color,NULL);
}
int esenho_stroke_edit(size_t index, int remove, float dx, float dy) {
    return esenho_stroke_edit_object(index,remove?ESENHO_EDIT_DELETE:ESENHO_EDIT_MOVE,dx,dy,0)!=-1;
}

static int stroke_path_object(int layer, const float *path,size_t count,int color,const float *times_ms,esenho_stroke_object_t *out) {
    if(count<2 || !path || count>stroke_budget/(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size()) ||
       (g_current_brush && !native_find_stroke_brush(g_current_brush->id))) return 0;
    esenho_stroke_object_t s={.layer=layer,.width=get_width(),.height=get_height(),.surface=esenho_surface,
        .alpha_lock=w_layer_get_alpha_lock(layer),.color=color};
    snprintf(s.brush_id,sizeof(s.brush_id),"%s",g_current_brush?g_current_brush->id:"classic");
    snprintf(s.tool_id,sizeof(s.tool_id),"%s",stroke_tool_id);
    s.bounds[0]=s.bounds[2]=path[0]; s.bounds[1]=s.bounds[3]=path[1];
    s.samples=calloc(count,sizeof(*s.samples)); if(!s.samples) return 0;
    s.prepared=g_current_brush && strcmp(s.brush_id,"parametric") && strcmp(s.brush_id,"particle_spray");
    int legacy=g_current_brush && !g_current_brush->render_segment;
    esenho_stroke_host_t host=stroke_host_capture();
    if(host.param_count>ESENHO_STROKE_MAX_PARAMS) { stroke_free(&s); return 0; }
    for(size_t i=0;i<count;i++) {
        const float *v=path+i*4, *prev=i?path+(i-1)*4:v;
        if(times_ms && (!isfinite(times_ms[i]) || times_ms[i]<0 || times_ms[i]>1e12f ||
            (i && times_ms[i]<times_ms[i-1]))) { stroke_free(&s); return 0; }
        s.bounds[0]=fminf(s.bounds[0],v[0]); s.bounds[2]=fmaxf(s.bounds[2],v[0]);
        s.bounds[1]=fminf(s.bounds[1],v[1]); s.bounds[3]=fmaxf(s.bounds[3],v[1]);
        for(int j=0;j<4;j++) if(!isfinite(v[j]) || fabsf(v[j])>1000000) { stroke_free(&s); return 0; }
        if(v[2]<0 || v[2]>1 || v[3]<0 || v[3]>4) { stroke_free(&s); return 0; }
        esenho_stroke_sample_t *p=&s.samples[i]; s.sample_count=i+1;
        p->core=malloc(w_brush_snapshot_size()); if(!p->core) { stroke_free(&s); return 0; }
        w_brush_snapshot_capture(p->core);
        if(!i) s.seed=w_brush_snapshot_seed(p->core);
        uint8_t portable[1024]; if(!w_brush_snapshot_export(p->core,portable,sizeof(portable))) { stroke_free(&s); return 0; }
        p->host=host; p->host.size=fminf(100,fmaxf(1,host.size*v[3]));
        w_brush_snapshot_multiply(p->core,v[3],1);
        p->phase=i==0?0:i==count-1?2:1; p->color=color; p->pressure=(int)lroundf(v[2]*1000);
        p->x0=legacy?prev[0]:v[0]; p->y0=legacy?prev[1]:v[1];
        p->x1=legacy?v[0]:prev[0]; p->y1=legacy?v[1]:prev[1];
        /* Stable synthetic render clock; original stroke timing drives pressure before this boundary. */
        p->event_ns=p->render_ns=1000000000LL+(times_ms?(int64_t)llround((double)times_ms[i]*1000000.):(int64_t)i*8000000LL);
    }
    s.plugin_seed=(uint32_t)(int64_t)(path[0]*777.f+path[1]*333.f); if(!s.plugin_seed) s.plugin_seed=0x8a5b3c1d;
    *out=s; return 1;
}
int esenho_stroke_path_add(int layer,const float *path,size_t count,int replace_index,const float *times_ms,int color) {
    if(!stroke_enabled || stroke_pending.sample_count || replace_index< -1 ||
       (replace_index>=0 && ((size_t)replace_index>=stroke_count || stroke_objects[replace_index].layer!=layer || stroke_objects[replace_index].limitations))) return -1;
    esenho_stroke_object_t s={0};
    if(!stroke_path_object(layer,path,count,color,times_ms,&s)) return -1;
    size_t oldbytes=0;
    if(replace_index>=0) {
        const esenho_stroke_object_t *old=&stroke_objects[replace_index];
        oldbytes=sizeof(*old)+old->sample_count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size())+stroke_extra_bytes(old);
    }
    size_t bytes=sizeof(s)+count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size())+
        (replace_index>=0 && stroke_objects[replace_index].object_json?strlen(stroke_objects[replace_index].object_json)+1:0);
    if(stroke_bytes-oldbytes+bytes>stroke_budget) { stroke_free(&s); return -1; }
    if(replace_index>=0) {
        esenho_stroke_object_t *old=&stroke_objects[replace_index];
        s.hidden=old->hidden;
        snprintf(s.object_id,sizeof(s.object_id),"%s",old->object_id);
        if(old->object_json) { s.object_json=strdup(old->object_json); if(!s.object_json) { stroke_free(&s); return -1; } }
        int result=stroke_edit_impl((size_t)replace_index,STROKE_REPLACE,0,0,0,&s);
        stroke_free(&s); return result;
    } else {
        stroke_layer_begin(layer);
        if(!stroke_layer_find(layer)) { stroke_free(&s); return -1; }
        void *all=realloc(stroke_objects,(stroke_count+1)*sizeof(*stroke_objects));
        if(!all) { stroke_free(&s); return -1; }
        stroke_objects=all; replace_index=(int)stroke_count; stroke_objects[stroke_count++]=s;
    }
    stroke_recount();
    int result=stroke_edit_impl(replace_index,ESENHO_EDIT_MOVE,0,0,0,NULL);
    if(result<0) { stroke_free(&stroke_objects[--stroke_count]); stroke_recount(); }
    return result;
}

int esenho_stroke_object_metadata_set(size_t index,const char *id,const char *json) {
    if(index>=stroke_count || stroke_pending.sample_count || !id || !json ||
       !stroke_legacy_id_valid(id) || !*json || strlen(json)>1024u*1024u) return 0;
    for(size_t i=0;i<stroke_count;i++) if(i!=index && !strcmp(stroke_objects[i].object_id,id)) return 0;
    esenho_stroke_object_t *s=&stroke_objects[index];
    size_t old=s->object_json?strlen(s->object_json)+1:0;
    if(stroke_bytes-old+strlen(json)+1>stroke_budget) return 0;
    char *copy=strdup(json); if(!copy) return 0;
    free(s->object_json); s->object_json=copy;
    snprintf(s->object_id,sizeof(s->object_id),"%s",id); stroke_recount(); return 1;
}
int esenho_stroke_region_set(size_t index,const float *xy,size_t points,const uint32_t *ends,size_t contours,
        int even_odd,int operation,int color,const char *filter_id,int p1,int p2) {
    if(index>=stroke_count || !xy || !ends || points<3 || !contours || contours>points/3 ||
       points>stroke_budget/(2*sizeof(float)) || (even_odd!=0 && even_odd!=1) ||
       (operation!=2 && operation!=3 && operation!=4) || (operation==3 &&
       (!filter_id || strlen(filter_id)>=sizeof(stroke_objects[index].filter_id) ||
        !stroke_filter_workspace(filter_id,get_width(),get_height())))) return 0;
    uint32_t prev=0;
    for(size_t i=0;i<contours;i++) {
        if(ends[i]<prev || ends[i]-prev<3 || ends[i]>points) return 0;
        prev=ends[i];
    }
    if(prev!=points || !stroke_region_workspace(get_width(),get_height(),points)) return 0;
    for(size_t i=0;i<points*2;i++) if(!isfinite(xy[i]) || fabsf(xy[i])>1000000) return 0;
    const esenho_stroke_object_t *old=&stroke_objects[index];
    if(old->limitations || old->legacy_id[0] || stroke_bytes-old->region_points*2*sizeof(float)-old->region_contours*sizeof(uint32_t)+
       points*2*sizeof(float)+contours*sizeof(uint32_t)>stroke_budget) return 0;
    esenho_stroke_object_t s={0}; if(!stroke_object_clone(old,&s)) return 0;
    free(s.region_xy); free(s.region_ends);
    s.region_xy=malloc(points*2*sizeof(float)); s.region_ends=malloc(contours*sizeof(uint32_t));
    if(!s.region_xy || !s.region_ends) { stroke_free(&s); return 0; }
    memcpy(s.region_xy,xy,points*2*sizeof(float)); memcpy(s.region_ends,ends,contours*sizeof(uint32_t));
    s.region_points=points; s.region_contours=contours; s.even_odd=even_odd; s.operation=operation;
    s.alpha_lock=w_layer_get_alpha_lock(s.layer);
    s.color=operation==4?old->color:color; s.filter_p1=p1; s.filter_p2=p2;
    snprintf(s.filter_id,sizeof(s.filter_id),"%s",operation==3?filter_id:"");
    s.bounds[0]=s.bounds[2]=xy[0]; s.bounds[1]=s.bounds[3]=xy[1];
    for(size_t i=1;i<points;i++) {
        s.bounds[0]=fminf(s.bounds[0],xy[i*2]); s.bounds[2]=fmaxf(s.bounds[2],xy[i*2]);
        s.bounds[1]=fminf(s.bounds[1],xy[i*2+1]); s.bounds[3]=fmaxf(s.bounds[3],xy[i*2+1]);
    }
    int result=stroke_edit_impl(index,STROKE_REPLACE,0,0,0,&s);
    stroke_free(&s); return result>=0;
}

int esenho_stroke_paint_set(size_t index,const float *points,size_t count,const int *changes,size_t change_count,
        int color,uint32_t seed,int surface,int eraser) {
    if(index>=stroke_count || stroke_pending.sample_count || count<2 || change_count%3 || !points ||
       surface<0 || surface>9 || (eraser!=0 && eraser!=1)) return 0;
    const esenho_stroke_object_t *old=&stroke_objects[index];
    if(old->limitations || old->legacy_id[0] || w_layer_get_active()!=old->layer ||
       (g_current_brush && !native_find_stroke_brush(g_current_brush->id))) return 0;
    size_t bytes=sizeof(*old)+count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size())+(old->object_json?strlen(old->object_json)+1:0);
    size_t oldbytes=sizeof(*old)+old->sample_count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size())+stroke_extra_bytes(old);
    if(count>stroke_budget/(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size()) || stroke_bytes-oldbytes+bytes>stroke_budget) return 0;
    int previous_phase=2;
    for(size_t i=0;i<count;i++) {
        const float *p=points+i*4;
        for(int j=0;j<4;j++) if(!isfinite(p[j])) return 0;
        int phase=(int)p[3];
        if(fabsf(p[0])>1000000 || fabsf(p[1])>1000000 || p[2]<0 || p[2]>1000 ||
           phase!=p[3] || phase<0 || phase>2 || ((previous_phase==2)!=(phase==0)) ||
           (i==count-1 && phase!=2)) return 0;
        previous_phase=phase;
    }
    for(size_t j=0;j<change_count;j+=3) {
        int at=changes[j],id=changes[j+1];
        if(at<0 || (size_t)at>=count || (j && at<changes[j-3]) ||
           (id<1 || (id>77 && id<10000) || id>=10000+ESENHO_STROKE_MAX_PARAMS)) return 0;
    }
    void *saved=malloc(w_brush_snapshot_size()); if(!saved) return 0;
    w_brush_snapshot_capture(saved); esenho_stroke_host_t host=stroke_host_capture();
    esenho_stroke_object_t s={.layer=old->layer,.width=get_width(),.height=get_height(),.surface=surface,
        .alpha_lock=w_layer_get_alpha_lock(old->layer),.color=color,.seed=seed,.plugin_seed=seed,.prepared=1};
    snprintf(s.brush_id,sizeof(s.brush_id),"%s",g_current_brush?g_current_brush->id:"classic");
    snprintf(s.tool_id,sizeof(s.tool_id),"%s",stroke_tool_id);
    s.hidden=old->hidden;
    snprintf(s.object_id,sizeof(s.object_id),"%s",old->object_id);
    if(old->object_json && !(s.object_json=strdup(old->object_json))) { free(saved); return 0; }
    s.samples=calloc(count,sizeof(*s.samples)); if(!s.samples) { free(saved); stroke_free(&s); return 0; }
    s.bounds[0]=s.bounds[2]=points[0]; s.bounds[1]=s.bounds[3]=points[1];
    w_brush_set_seed(seed);
    g_pressure_min=0; g_pressure_max=100; g_pressure_curve=0; g_pressure_gamma=1; g_stroke_replay=1;
    size_t next=0; int valid=1,legacy=g_current_brush && !g_current_brush->render_segment;
    float px=points[0],py=points[1];
    for(size_t i=0;i<count;i++) {
        while(next<change_count && changes[next]==(int)i) {
            int id=changes[next+1],value=changes[next+2]; next+=3;
            if(id>=10000) Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeSetBrushParam(NULL,NULL,id-10000,value);
            else {
                Java_app_esenho_nativeengine_EsenhoNativeBridge_nativeBrushSetParam(NULL,NULL,id,value);
                if(id==1) g_brush_size=fminf(100,fmaxf(1,value));
                if(id==2) g_procedural_opacity=fminf(1,fmaxf(0,value/100.f));
                if(id==5) g_procedural_spacing=fminf(5,fmaxf(.02f,value/100.f));
            }
        }
        const float *v=points+i*4;
        esenho_stroke_sample_t *p=&s.samples[i]; s.sample_count=i+1;
        p->core=malloc(w_brush_snapshot_size()); if(!p->core) { valid=0; break; }
        w_brush_snapshot_capture(p->core);
        if(!w_brush_snapshot_export(p->core,NULL,0)) { valid=0; break; }
        p->phase=(int)v[3]; p->pressure=(int)lroundf(v[2]); p->color=color; p->eraser=eraser;
        if(!p->phase) { px=v[0]; py=v[1]; }
        p->x0=legacy?px:v[0]; p->y0=legacy?py:v[1]; p->x1=legacy?v[0]:px; p->y1=legacy?v[1]:py;
        px=v[0]; py=v[1];
        p->event_ns=p->render_ns=1000000000LL+(int64_t)i*8000000LL;
        p->host=stroke_host_capture();
        if(p->host.param_count>ESENHO_STROKE_MAX_PARAMS) { valid=0; break; }
        s.bounds[0]=fminf(s.bounds[0],v[0]); s.bounds[2]=fmaxf(s.bounds[2],v[0]);
        s.bounds[1]=fminf(s.bounds[1],v[1]); s.bounds[3]=fmaxf(s.bounds[3],v[1]);
    }
    w_brush_snapshot_restore(saved,1); stroke_host_restore(&host); free(saved);
    int result=valid?stroke_edit_impl(index,STROKE_REPLACE,0,0,0,&s):-1;
    stroke_free(&s); return result>=0;
}

int esenho_stroke_object_visible_set(size_t index,int visible) {
    if(index>=stroke_count || (visible!=0 && visible!=1)) return 0;
    int old=stroke_objects[index].hidden;
    if(old==!visible) return 1;
    stroke_objects[index].hidden=!visible;
    if(stroke_edit_impl(index,ESENHO_EDIT_MOVE,0,0,0,NULL)<0) { stroke_objects[index].hidden=old; return 0; }
    return 1;
}

/* Geometry-only resampling preserves the original effective brush snapshots.
 * This is used when an ordinary recorded stroke first acquires editable curves. */
int esenho_stroke_path_set(size_t index,const float *path,size_t count) {
    if(index>=stroke_count || !path || count<2 || stroke_pending.sample_count) return 0;
    const esenho_stroke_object_t *old=&stroke_objects[index];
    if(old->limitations || old->legacy_id[0] || old->operation || old->sample_count<2 ||
       count>stroke_budget/(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size())) return 0;
    size_t bytes=sizeof(*old)+count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size())+stroke_extra_bytes(old);
    size_t oldbytes=sizeof(*old)+old->sample_count*(sizeof(esenho_stroke_sample_t)+w_brush_snapshot_size())+stroke_extra_bytes(old);
    if(stroke_bytes-oldbytes+bytes>stroke_budget) return 0;
    for(size_t i=0;i<count;i++) {
        const float *p=path+i*4;
        for(int j=0;j<4;j++) if(!isfinite(p[j]) || fabsf(p[j])>1000000) return 0;
        if(p[2]<0 || p[2]>1 || p[3]<0 || p[3]>4) return 0;
    }
    float *dist=calloc(old->sample_count+count,sizeof(float)); if(!dist) return 0;
    float *nextdist=dist+old->sample_count; int legacy=stroke_legacy_coordinates(old);
    for(size_t i=1;i<old->sample_count;i++) {
        const esenho_stroke_sample_t *a=&old->samples[i-1],*b=&old->samples[i];
        dist[i]=dist[i-1]+hypotf((legacy?b->x1:b->x0)-(legacy?a->x1:a->x0),(legacy?b->y1:b->y0)-(legacy?a->y1:a->y0));
    }
    for(size_t i=1;i<count;i++) nextdist[i]=nextdist[i-1]+hypotf(path[i*4]-path[(i-1)*4],path[i*4+1]-path[(i-1)*4+1]);
    esenho_stroke_object_t s={0};
    if(!stroke_object_clone(old,&s)) { free(dist); return 0; }
    for(size_t i=0;i<s.sample_count;i++) free(s.samples[i].core);
    free(s.samples); s.sample_count=0; s.samples=calloc(count,sizeof(*s.samples));
    if(!s.samples) { free(dist); stroke_free(&s); return 0; }
    size_t at=0; int valid=1;
    s.bounds[0]=s.bounds[2]=path[0]; s.bounds[1]=s.bounds[3]=path[1];
    for(size_t i=0;i<count;i++) {
        float t=nextdist[count-1]>.0001f?nextdist[i]/nextdist[count-1]:(float)i/(count-1);
        float target=t*dist[old->sample_count-1],u;
        if(dist[old->sample_count-1]>.0001f) {
            while(at+1<old->sample_count-1 && dist[at+1]<target) at++;
            u=dist[at+1]>dist[at]?fminf(1,fmaxf(0,(target-dist[at])/(dist[at+1]-dist[at]))):0;
        } else {
            float position=t*(old->sample_count-1);
            at=(size_t)floorf(position); if(at>=old->sample_count-1) at=old->sample_count-2;
            u=position-at;
        }
        size_t nearest=u>.5f?at+1:at;
        esenho_stroke_sample_t *p=&s.samples[i]; *p=old->samples[nearest];
        s.sample_count=i+1; p->core=malloc(w_brush_snapshot_size());
        if(!p->core) { valid=0; break; }
        memcpy(p->core,old->samples[nearest].core,w_brush_snapshot_size());
        w_brush_snapshot_multiply(p->core,path[i*4+3],1);
        p->host.size=fminf(100,fmaxf(1,p->host.size*path[i*4+3]));
        p->pressure=(int)lroundf(path[i*4+2]*1000);
        p->phase=i==0?0:i==count-1?2:1;
        const float *v=path+i*4,*prev=i?path+(i-1)*4:v;
        p->x0=legacy?prev[0]:v[0]; p->y0=legacy?prev[1]:v[1]; p->x1=legacy?v[0]:prev[0]; p->y1=legacy?v[1]:prev[1];
        p->event_ns=old->samples[at].event_ns+(int64_t)llround((old->samples[at+1].event_ns-old->samples[at].event_ns)*(double)u);
        p->render_ns=old->samples[at].render_ns+(int64_t)llround((old->samples[at+1].render_ns-old->samples[at].render_ns)*(double)u);
        s.bounds[0]=fminf(s.bounds[0],v[0]); s.bounds[2]=fmaxf(s.bounds[2],v[0]);
        s.bounds[1]=fminf(s.bounds[1],v[1]); s.bounds[3]=fmaxf(s.bounds[3],v[1]);
    }
    free(dist);
    int result=valid?stroke_edit_impl(index,STROKE_REPLACE,0,0,0,&s):-1;
    stroke_free(&s); return result>=0;
}

/* Non-destructive replay/export. A stale checkpoint uses current raster as a
 * base, without consolidating or rewriting the editor's retained operation log.
 * Runs on the drawing thread between strokes, never on an encoder thread. */
extern void *w_export_surface_begin(int percent);
extern void w_export_surface_end(void *context);
extern int w_export_surface_render(void *,uint32_t *,size_t);
extern void w_export_resample(uint32_t *,int,int,const uint32_t *,int,int);
extern void w_brush_snapshot_export_scale(void *,float);
static int stroke_export_layer_ready(const stroke_layer_state *b) {
    if(b->width!=w_layer_get_width(b->layer) || b->height!=w_layer_get_height(b->layer) ||
       b->width!=get_width() || b->height!=get_height() || b->reference!=stroke_pixel_hash(b->layer)) return 0;
    size_t n=stroke_layer_pixels(b);
    return stroke_map_owner!=b->layer ||
        (!memcmp(b->water,w_get_water_map(),n) && !memcmp(b->height_map,w_get_height_map(),n));
}
static int stroke_export_eligible(const esenho_stroke_object_t *s) {
    return !s->hidden && !s->limitations && !s->legacy_id[0] &&
        w_layer_get_visible(s->layer) && w_layer_get_opacity(s->layer);
}
int esenho_stroke_export_count(void) {
    if(stroke_pending.sample_count || stroke_replaying) return -1;
    int n=0;
    for(stroke_layer_state *b=stroke_layers;b;b=b->next) if(stroke_export_layer_ready(b))
        for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==b->layer) n+=stroke_export_eligible(&stroke_objects[i]);
    return n;
}
int esenho_stroke_export_frame(int percent,int prefix,uint32_t *output,size_t pixels) {
    if(!output || stroke_pending.sample_count || stroke_replaying || percent<1 || percent>400) return 0;
    int sw=get_width(),sh=get_height(),dw=(int64_t)sw*percent/100,dh=(int64_t)sh*percent/100;
    if(dw<1)dw=1;if(dh<1)dh=1;
    if(dw>8192 || dh>8192 || (size_t)dw*dh!=pixels || pixels>4194304) return 0;
    uint8_t *eligible=calloc(stroke_count+1,1);
    if(!eligible) return 0;
    int total=0;
    for(stroke_layer_state *b=stroke_layers;b;b=b->next) if(stroke_export_layer_ready(b))
        for(size_t i=0;i<stroke_count;i++) if(stroke_objects[i].layer==b->layer)
            total+=(eligible[i]=stroke_export_eligible(&stroke_objects[i]));
    if(prefix<0)prefix=total;
    if(prefix>total){free(eligible);return 0;}
    void *core=malloc(w_brush_snapshot_size());if(!core){free(eligible);return 0;}
    size_t param_count=0;
    for(stroke_param_state_t *p=stroke_params;p;p=p->next) param_count++;
    stroke_param_state_t *params=malloc((param_count?param_count:1)*sizeof(*params));
    if(!params){free(core);free(eligible);return 0;}
    size_t param_at=0;
    for(stroke_param_state_t *p=stroke_params;p;p=p->next) params[param_at++]=*p;
    const native_brush_t *brush=g_current_brush;
    esenho_stroke_host_t host=stroke_host_capture();w_brush_snapshot_capture(core);
    int surface=esenho_surface,pressure=g_procedural_last_pressure;
    float last_x=g_last_dab_x,last_y=g_last_dab_y,carry=g_dab_carry;
    int64_t last_ns=g_procedural_last_ns;
    void *context=w_export_surface_begin(percent);if(!context){free(params);free(core);free(eligible);return 0;}
    int ok=1;float scale=percent/100.f;
    /* Restore only replayable checkpoints. Everything else stays raster. */
    for(stroke_layer_state *b=stroke_layers;b && ok;b=b->next) {
        int has_replay=0;
        for(size_t i=0;i<stroke_count;i++) if(eligible[i] && stroke_objects[i].layer==b->layer){has_replay=1;break;}
        if(!has_replay) continue;
        w_layer_select(b->layer);
        w_export_resample(w_layer_get_pixels(b->layer),dw,dh,b->base,b->width,b->height);
        for(int y=0;y<dh;y++)for(int x=0;x<dw;x++) {
            size_t at=(size_t)y*dw+x,from=(size_t)((int64_t)y*b->height/dh)*b->width+(int64_t)x*b->width/dw;
            w_get_water_map()[at]=b->base_water[from];w_get_height_map()[at]=b->base_height[from];
        }
        int seen=0;
        for(size_t i=0;i<stroke_count && ok;i++) {
            esenho_stroke_object_t *s=&stroke_objects[i];
            if(!eligible[i])continue;
            if(seen++>=prefix || s->layer!=b->layer)continue;
            esenho_stroke_object_t copy={0};if(!stroke_object_clone(s,&copy)){ok=0;break;}
            copy.width=dw;copy.height=dh;
            for(int k=0;k<4;k++)copy.bounds[k]*=scale;
            for(size_t k=0;k<copy.region_points*2;k++)copy.region_xy[k]*=scale;
            for(size_t k=0;k<copy.sample_count;k++) {
                esenho_stroke_sample_t *p=&copy.samples[k];p->x0*=scale;p->y0*=scale;p->x1*=scale;p->y1*=scale;
                p->host.size*=scale;w_brush_snapshot_export_scale(p->core,scale);
            }
            esenho_stroke_object_t original=*s;*s=copy;
            ok=esenho_stroke_recording_replay(i,b->layer);*s=original;stroke_free(&copy);
        }
    }
    if(ok) ok=w_export_surface_render(context,output,pixels);
    w_export_surface_end(context);
    for(size_t i=0;i<param_count;i++) {
        stroke_param_state_t *saved=&params[i],*live=stroke_param_state(saved->brush);
        if(saved->brush->set_param) for(int k=0;k<saved->count && k<ESENHO_STROKE_MAX_PARAMS;k++)
            saved->brush->set_param(k,saved->values[k]);
        if(live){live->count=saved->count;memcpy(live->values,saved->values,sizeof(live->values));}
    }
    free(params);
    g_current_brush=brush;if(brush && brush->init)brush->init(sw,sh);
    refresh_procedural_inputs();w_brush_snapshot_restore(core,1);stroke_host_restore(&host);free(core);free(eligible);
    esenho_surface=surface;g_procedural_last_pressure=pressure;g_procedural_last_ns=last_ns;
    g_last_dab_x=last_x;g_last_dab_y=last_y;g_dab_carry=carry;
    return ok;
}
