/* Voxel ray tracer for the hub concept renders. Built and called by render3d.py.
   Blocks are 1-2 boxes with a 16x16 procedural texture; sun + shadows, one bounce of sky light, and
   Minecraft-style flood-filled block light (coloured). */
#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

typedef struct { float x, y, z; } V3;
static inline V3 v(float x, float y, float z) { V3 r = {x, y, z}; return r; }
static inline V3 add(V3 a, V3 b) { return v(a.x + b.x, a.y + b.y, a.z + b.z); }
static inline V3 mul(V3 a, float s) { return v(a.x * s, a.y * s, a.z * s); }
static inline V3 mulv(V3 a, V3 b) { return v(a.x * b.x, a.y * b.y, a.z * b.z); }
static inline float dot(V3 a, V3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
static inline V3 norm(V3 a) { return mul(a, 1.f / sqrtf(dot(a, a))); }
static inline V3 lerp(V3 a, V3 b, float t) { return add(mul(a, 1 - t), mul(b, t)); }

/* one row per palette entry */
typedef struct {
    float rgb[3], emit[3], alpha;
    float pattern;       /* 0 noise, 1 planks, 2 bricks, 3 log, 4 tiles, 5 smooth, 6 leaves, 7 ice */
    float nbox;
    float box[12];
} Pal;

typedef struct {
    float cam[3], look[3], fov;
    float sun_dir[3], sun[3], zenith[3], horizon[3], fog, ambient, block, exposure, stars, aurora, ground_y;
    float ground[3];
} Scene;

static int NX, NY, NZ;
static const uint8_t *G;
static const Pal *P;
static const Scene *S;
static uint8_t *L[3], *C8;
static int CX, CY, CZ;
/* brightest block light, and the colour of each kind (warm, ice blue, violet): the concept look unless lamps() changes it */
static int LMAX = 24;
static int GAME;         /* lamps() was called: glowing blocks look lit, not like the sun */
static float TINT[9] = {1, .60f, .27f, .38f, .76f, 1, .62f, .28f, 1};
#define AT(x, y, z) (((size_t)(x) * NY + (y)) * NZ + (z))
#define INSIDE(x, y, z) ((x) >= 0 && (y) >= 0 && (z) >= 0 && (x) < NX && (y) < NY && (z) < NZ)

static inline int solid(uint8_t b) { return b && P[b].alpha >= 1 && P[b].nbox == 1 && P[b].box[0] <= 0 && P[b].box[1] <= 0 && P[b].box[2] <= 0 && P[b].box[3] >= 1 && P[b].box[4] >= 1 && P[b].box[5] >= 1; }

static inline uint32_t hash3(int a, int b, int c) {
    uint32_t h = (uint32_t)a * 374761393u + (uint32_t)b * 668265263u + (uint32_t)c * 2147483647u;
    h = (h ^ (h >> 13)) * 1274126177u;
    return h ^ (h >> 16);
}
static inline float h01(int a, int b, int c) { return (hash3(a, b, c) & 0xffff) / 65535.f; }
static inline float rnd(uint32_t *s) { *s ^= *s << 13; *s ^= *s >> 17; *s ^= *s << 5; return (*s >> 8) / 16777216.f; }

typedef struct { float t; V3 p, n; uint8_t b; int x, y, z; } Hit;

static int box_hit(const float *b, V3 o, V3 inv, float *t, int *axis) {
    float lo = -1e9f, hi = 1e9f; int ax = 0;
    const float oo[3] = {o.x, o.y, o.z}, ii[3] = {inv.x, inv.y, inv.z};
    for (int i = 0; i < 3; i++) {
        float a = (b[i] - oo[i]) * ii[i], c = (b[i + 3] - oo[i]) * ii[i];
        if (a > c) { float q = a; a = c; c = q; }
        if (a > lo) { lo = a; ax = i; }
        if (c < hi) hi = c;
    }
    if (lo > hi || lo < 1e-4f) return 0;
    *t = lo; *axis = ax; return 1;
}

/* Walks the grid. through: accumulated tint of see-through blocks (NULL = stop at the first solid only). */
static int trace(V3 o, V3 d, float tmax, Hit *h, V3 *through) {
    if (fabsf(d.x) < 1e-7f) d.x = 1e-7f;
    if (fabsf(d.y) < 1e-7f) d.y = 1e-7f;
    if (fabsf(d.z) < 1e-7f) d.z = 1e-7f;
    V3 inv = v(1 / d.x, 1 / d.y, 1 / d.z);
    float t0 = 0, t1 = tmax;
    const float n[3] = {NX, NY, NZ}, oo[3] = {o.x, o.y, o.z}, ii[3] = {inv.x, inv.y, inv.z};
    for (int i = 0; i < 3; i++) {
        float a = -oo[i] * ii[i], c = (n[i] - oo[i]) * ii[i];
        if (a > c) { float q = a; a = c; c = q; }
        if (a > t0) t0 = a;
        if (c < t1) t1 = c;
    }
    if (t0 >= t1) return 0;
    float t = t0 + 1e-4f;
    V3 p = add(o, mul(d, t));
    int x = floorf(p.x), y = floorf(p.y), z = floorf(p.z);
    int sx = d.x > 0 ? 1 : -1, sy = d.y > 0 ? 1 : -1, sz = d.z > 0 ? 1 : -1;
    uint8_t last = 0;
    while (t < t1 && INSIDE(x, y, z)) {
        if (!C8[((x >> 3) * CY + (y >> 3)) * CZ + (z >> 3)]) {      /* empty 8x8x8 chunk: jump over it */
            float ex = (((x >> 3) + (sx > 0)) * 8 - o.x) * inv.x, ey = (((y >> 3) + (sy > 0)) * 8 - o.y) * inv.y,
                  ez = (((z >> 3) + (sz > 0)) * 8 - o.z) * inv.z;
            float te = fminf(ex, fminf(ey, ez));
            t = fmaxf(te, t) + 1e-3f;
            p = add(o, mul(d, t));
            x = floorf(p.x); y = floorf(p.y); z = floorf(p.z);
            last = 0;
            continue;
        }
        uint8_t b = G[AT(x, y, z)];
        if (b) {
            const Pal *q = &P[b];
            V3 lo = v(o.x - x, o.y - y, o.z - z);
            float bt = 1e9f; int ax = 0;
            for (int i = 0; i < (int)q->nbox; i++) {
                float tt; int a;
                if (box_hit(q->box + 6 * i, lo, inv, &tt, &a) && tt < bt) { bt = tt; ax = a; }
            }
            if (bt < tmax) {
                if (q->alpha < 1) {
                    if (through && last != b) *through = mulv(*through, lerp(v(1, 1, 1), v(q->rgb[0], q->rgb[1], q->rgb[2]), q->alpha));
                } else {
                    h->t = bt; h->b = b; h->x = x; h->y = y; h->z = z;
                    h->p = add(o, mul(d, bt));
                    h->n = ax == 0 ? v(-sx, 0, 0) : ax == 1 ? v(0, -sy, 0) : v(0, 0, -sz);
                    return 1;
                }
            }
        }
        last = b;
        float tx = (x + (sx > 0) - o.x) * inv.x, ty = (y + (sy > 0) - o.y) * inv.y, tz = (z + (sz > 0) - o.z) * inv.z;
        if (tx < ty && tx < tz) { x += sx; t = tx; } else if (ty < tz) { y += sy; t = ty; } else { z += sz; t = tz; }
    }
    return 0;
}

static float texture(const Hit *h, int pat) {
    float u, w; int face;
    if (h->n.y != 0) { u = h->p.x; w = h->p.z; face = 1; } else if (h->n.x != 0) { u = h->p.z; w = h->p.y; face = 0; } else { u = h->p.x; w = h->p.y; face = 0; }
    int iu = (int)floorf(u * 16), iw = (int)floorf(w * 16), pu = iu & 15, pw = iw & 15;
    float n = h01(iu, iw, h->b), cell = h01(iu >> 1, iw >> 1, h->b + 77), blk = h01(h->x, h->y * 7 + face, h->z);
    float k = 0.95f + 0.05f * blk;
    switch (pat) {
    case 1: k *= 0.92f + 0.10f * h01(iu >> 2, iw, 3); if ((pw & 3) == 0) k *= 0.80f; break;
    case 2: k *= 0.93f + 0.09f * n; if ((pw & 7) == 0 || ((pu + ((pw >> 3) & 1) * 8) & 15) == 0) k *= 0.80f; break;
    case 3: k *= face ? 0.9f + 0.15f * n : 0.82f + 0.24f * h01(iu, iw >> 3, 5); break;
    case 4: k *= 0.95f + 0.06f * n; if (pw == 0 || pu == 0) k *= 0.82f; break;
    case 5: k *= 0.98f + 0.03f * n; break;
    case 6: k *= 0.62f + 0.55f * n; break;
    case 7: k *= 0.93f + 0.08f * cell; if (((pu + pw * 2) & 31) == 3) k *= 1.08f; break;
    default: k *= 0.88f + 0.10f * n + 0.06f * cell;
    }
    return k;
}

static V3 sky(V3 d) {
    float up = fmaxf(d.y, 0);
    V3 z = v(S->zenith[0], S->zenith[1], S->zenith[2]), hz = v(S->horizon[0], S->horizon[1], S->horizon[2]);
    V3 c = lerp(hz, z, powf(up, 0.45f));
    V3 sd = v(S->sun_dir[0], S->sun_dir[1], S->sun_dir[2]);
    float a = fmaxf(dot(d, sd), 0);
    V3 sc = v(S->sun[0], S->sun[1], S->sun[2]);
    c = add(c, mul(sc, 0.10f * powf(a, 6) + 0.25f * powf(a, 60)));
    if (S->stars > 0 && up > 0.02f) {
        int a1 = (int)floorf(atan2f(d.x, d.z) * 260), b1 = (int)floorf(d.y * 260);
        if (h01(a1, b1, 9) > 0.9975f) c = add(c, mul(v(1, 1, 1), S->stars * h01(b1, a1, 4) * fminf(up * 4, 1)));
    }
    if (S->aurora > 0 && d.y > 0.05f) {
        float px = d.x / d.y, pz = d.z / d.y;
        for (int i = 0; i < 2; i++) {
            float line = pz + 2.2f + i * 1.7f + 0.7f * sinf(px * 0.8f + i * 2) + 0.25f * sinf(px * 2.3f + i);
            float g = line > 0 ? expf(-line * 1.3f) : expf(line * 9);
            g *= 0.6f + 0.4f * sinf(px * 7 + 3 * sinf(px * 1.7f));
            c = add(c, mul(i ? v(0.25f, 0.45f, 1.0f) : v(0.15f, 0.95f, 0.65f), S->aurora * g * fminf(1, up * 3)));
        }
    }
    return c;
}

static V3 block_light(V3 p, V3 n) {
    p = add(p, mul(n, 0.5f));
    float fx = p.x - 0.5f, fy = p.y - 0.5f, fz = p.z - 0.5f;
    int x = floorf(fx), y = floorf(fy), z = floorf(fz);
    fx -= x; fy -= y; fz -= z;
    float c[3] = {0, 0, 0}, ws = 1e-4f;
    for (int i = 0; i < 8; i++) {
        int a = x + (i & 1), b = y + ((i >> 1) & 1), e = z + (i >> 2);
        if (!INSIDE(a, b, e) || solid(G[AT(a, b, e)])) continue;
        float w = ((i & 1) ? fx : 1 - fx) * (((i >> 1) & 1) ? fy : 1 - fy) * ((i >> 2) ? fz : 1 - fz);
        ws += w;
        for (int k = 0; k < 3; k++) { float q = L[k][AT(a, b, e)] / (float)LMAX; c[k] += w * q * q * (0.35f + 0.65f * q); }
    }
    V3 s = add(add(mul(v(TINT[0], TINT[1], TINT[2]), c[0]), mul(v(TINT[3], TINT[4], TINT[5]), c[1])), mul(v(TINT[6], TINT[7], TINT[8]), c[2]));
    return mul(s, S->block / ws);
}

static V3 shade(const Hit *h, uint32_t *s, int bounce) {
    const Pal *q = &P[h->b];
    V3 alb = mul(v(q->rgb[0], q->rgb[1], q->rgb[2]), texture(h, (int)q->pattern));
    V3 em = v(q->emit[0], q->emit[1], q->emit[2]);
    if (GAME) em = mul(mulv(alb, em), 1.3f);
    V3 o = add(h->p, mul(h->n, 0.002f)), light = block_light(h->p, h->n);
    V3 sd = v(S->sun_dir[0], S->sun_dir[1], S->sun_dir[2]);
    V3 j = norm(add(sd, mul(v(rnd(s) - .5f, rnd(s) - .5f, rnd(s) - .5f), 0.02f)));
    float nl = dot(h->n, j);
    Hit k;
    if (nl > 0 && S->sun[0] + S->sun[1] + S->sun[2] > 0) {
        V3 t = v(1, 1, 1);
        if (!trace(o, j, 1e4f, &k, &t)) light = add(light, mul(mulv(t, v(S->sun[0], S->sun[1], S->sun[2])), nl));
    }
    if (bounce) {
        float a = 6.2831853f * rnd(s), zz = 1 - 2 * rnd(s), r = sqrtf(fmaxf(0, 1 - zz * zz));
        V3 d = norm(add(h->n, mul(v(r * cosf(a), zz, r * sinf(a)), 0.999f)));
        V3 t = v(1, 1, 1);
        if (trace(o, d, 1e4f, &k, &t)) light = add(light, mul(mulv(t, shade(&k, s, 0)), 0.9f));
        else {
            V3 c = sky(d.y < 0 ? v(d.x, 0, d.z) : d);
            if (S->stars > 0) { float m = c.x > 1 ? 1 / c.x : 1; c = mul(c, m); }
            light = add(light, mul(mulv(t, c), S->ambient));
        }
    } else light = add(light, mul(v(S->zenith[0] + S->horizon[0], S->zenith[1] + S->horizon[1], S->zenith[2] + S->horizon[2]), 0.12f * S->ambient));
    return bounce ? add(mulv(alb, light), em) : mulv(alb, light);      /* lamps already count as block light */
}

/* Three kinds of light, so lamps keep their colour all the way out: 0 warm, 1 ice blue, 2 violet. */
static int kind(const float *e) { return e[0] >= e[2] ? 0 : (e[1] > 0.5f || e[1] > e[0]) ? 1 : 2; }

/* Flood-fills block light the way the game does: minus one level per block, stopped by full blocks. */
static void flood(void) {
    size_t n = (size_t)NX * NY * NZ;
    const long step[6] = {(long)NY * NZ, -(long)NY * NZ, NZ, -NZ, 1, -1};
    uint32_t *q = malloc(n * 4);
    for (int c = 0; c < 3; c++) {
        L[c] = calloc(n, 1);
        for (int lv = LMAX; lv > 1; lv--) {
            size_t m = 0;
            for (size_t i = 0; i < n; i++) {
                uint8_t b = G[i];
                if (b) {
                    const float *e = P[b].emit;
                    float top = fmaxf(e[0], fmaxf(e[1], e[2]));
                    if (top > 0 && kind(e) == c && (int)(fminf(1, top) * LMAX) == lv && L[c][i] < lv) L[c][i] = lv;
                }
                if (L[c][i] == lv) q[m++] = i;
            }
            for (size_t k = 0; k < m; k++) {
                size_t i = q[k];
                int z = i % NZ, y = (i / NZ) % NY, x = i / NZ / NY;
                const int ok[6] = {x < NX - 1, x > 0, y < NY - 1, y > 0, z < NZ - 1, z > 0};
                for (int f = 0; f < 6; f++)
                    if (ok[f] && L[c][i + step[f]] < lv - 1 && !solid(G[i + step[f]])) L[c][i + step[f]] = lv - 1;
            }
        }
    }
    free(q);
}

/* Call before setup. max 15 and one colour = the game's own light. */
void lamps(int max, const float *tint) {
    LMAX = max;
    GAME = 1;
    memcpy(TINT, tint, sizeof TINT);
}

void setup(const uint8_t *grid, int nx, int ny, int nz, const float *pal) {
    G = grid; NX = nx; NY = ny; NZ = nz; P = (const Pal *)pal;
    for (int c = 0; c < 3; c++) { free(L[c]); L[c] = NULL; }
    free(C8);
    CX = (NX + 7) >> 3; CY = (NY + 7) >> 3; CZ = (NZ + 7) >> 3;
    C8 = calloc((size_t)CX * CY * CZ, 1);
    for (int x = 0; x < NX; x++) for (int y = 0; y < NY; y++) for (int z = 0; z < NZ; z++)
        if (G[AT(x, y, z)]) C8[((x >> 3) * CY + (y >> 3)) * CZ + (z >> 3)] = 1;
    flood();
}

/* fov <= 0 means a straight-down map, -fov blocks wide */
void render(const float *scene, int w, int hgt, int spp, float *out) {
    S = (const Scene *)scene;
    V3 cam = v(S->cam[0], S->cam[1], S->cam[2]), f = norm(add(v(S->look[0], S->look[1], S->look[2]), mul(cam, -1)));
    int map = S->fov <= 0;
    V3 r = map ? v(1, 0, 0) : norm(v(-f.z, 0, f.x)), u = map ? v(0, 0, -1) : v(r.y * f.z - r.z * f.y, r.z * f.x - r.x * f.z, r.x * f.y - r.y * f.x);
    if (map) f = v(0, -1, 0);
    float k = map ? -S->fov / 2 : tanf(S->fov * 3.14159265f / 360);
    #pragma omp parallel for schedule(dynamic, 4)
    for (int y = 0; y < hgt; y++) for (int x = 0; x < w; x++) {
        V3 sum = v(0, 0, 0);
        uint32_t s = hash3(x, y, 1) | 1;
        for (int i = 0; i < 4; i++) rnd(&s);
        for (int i = 0; i < spp; i++) {
            float a = ((x + rnd(&s)) * 2 / w - 1) * k, b = (1 - (y + rnd(&s)) * 2 / hgt) * k * hgt / w;
            V3 o = map ? add(cam, add(mul(r, a), mul(u, b))) : cam, d = map ? f : norm(add(f, add(mul(r, a), mul(u, b))));
            V3 t = v(1, 1, 1), c; Hit h;
            float dist;
            if (trace(o, d, 1e4f, &h, &t)) { c = shade(&h, &s, 1); dist = h.t; }
            else if (d.y < -0.001f) {
                dist = (o.y - S->ground_y) / -d.y;
                V3 sd = v(S->sun_dir[0], S->sun_dir[1], S->sun_dir[2]);
                V3 e = add(mul(v(S->sun[0], S->sun[1], S->sun[2]), fmaxf(0, sd.y)), mul(sky(v(0, 1, 0)), S->ambient));
                c = mulv(v(S->ground[0], S->ground[1], S->ground[2]), e);
            } else { c = sky(d); dist = 0; }
            if (!map && dist > 0) {
                float g = 1 - expf(-dist * S->fog);
                V3 fd = v(d.x, fmaxf(d.y, 0.0f), d.z);
                c = lerp(c, sky(norm(fd)), g);
            }
            c = mulv(c, t);
            float m = fmaxf(c.x, fmaxf(c.y, c.z));
            if (m > 6) c = mul(c, 6 / m);
            sum = add(sum, c);
        }
        sum = mul(sum, S->exposure / spp);
        float *q = out + 3 * (y * w + x);
        q[0] = sum.x; q[1] = sum.y; q[2] = sum.z;
    }
}

/* How far each ray gets before it hits something you can't see through (out: one float per ray). */
void probe(const float *cam, const float *dirs, int n, float *out) {
    #pragma omp parallel for
    for (int i = 0; i < n; i++) {
        Hit h;
        out[i] = trace(v(cam[0], cam[1], cam[2]), v(dirs[3 * i], dirs[3 * i + 1], dirs[3 * i + 2]), 1e4f, &h, NULL) ? h.t : 1e9f;
    }
}
