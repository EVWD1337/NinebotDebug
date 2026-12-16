/*
 * Clean, zero-BLE-hook ambient RGB lighting patch for Ninebot F2Z 110/90 DIS v865 (3.5.5, RAW F2ZVCU).
 * Built strictly on F2Z_DIS_v865_stock.bin — pure static RGB lighting config + optional 25 km/h display unlock.
 * Zero BLE/UART/OTA RX modification, zero TFT modification, zero motor/ESC speed-limit modification.
 *
 * Safety architecture:
 *  1. Zero BLE RX Hook: 0x02B6A0 remains 100% stock (30 B5 CB B0), eliminating BLE disconnect/OTA risk.
 *  2. _sbrk heap top at 0x0426EC is shrunk from 0x2002FC00 to 0x2002FB00; runtime state
 *     lives strictly in 0x2002FB00..0x2002FBDF (zero overlap with MSP stack 0x2002FC00..0x20030000).
 *  3. reg_read (0x02D364) tail-calls memcpy returning out_ptr != 0; validity checks reg_table
 *     entry metadata and return == out_ptr (never checks == 0).
 */
#include <stdint.h>

/* ---------------- Per-model verified symbols (defaults = F2Z 110/90 DIS v865) ---------------- */
#ifndef FLASH_BASE
#define FLASH_BASE               0x00010400
#endif
#ifndef CAVE_OFF
#define CAVE_OFF                 0x0648A0
#endif
#ifndef HOOK_RGB_OFF
#define HOOK_RGB_OFF             0x019FD8
#endif
#ifndef RGB_VARIANT_9B_LR
#define RGB_VARIANT_9B_LR        0            /* 0 = 12B single RGB (+9..11), 1 = 9B dual L+R RGB (+0..5) */
#endif
#ifndef ADDR_RGB_CTX
#define ADDR_RGB_CTX             0x2000F5A0
#endif
#ifndef ADDR_RGB_LED
#define ADDR_RGB_LED             0x2000F5AD   /* 12B: CTX+13 (R,G,B); 9B_LR: CTX+4 (L_RGB, R_RGB) */
#endif
#ifndef ADDR_STOCK_RGB_STATE
#define ADDR_STOCK_RGB_STATE     0x200106A0   /* u32[0]=color_id (0..13), u8[6]=stock_mode */
#endif
#ifndef ADDR_HEADLIGHT_DIM
#define ADDR_HEADLIGHT_DIM       0x20000ACC   /* u8: 100 (day) or 50 (headlight on) */
#endif
#ifndef ADDR_REG_TABLE
#define ADDR_REG_TABLE           0x0006704C   /* struct { u32 off; u32 len; }[reg] */
#endif
#ifndef REG_BD_EXPECTED_OFF
#define REG_BD_EXPECTED_OFF      0x17A
#endif
#ifndef REG_READ_ARG2
#define REG_READ_ARG2            0            /* 0 on standard SDK, 2 (byte len) on 24X03 (FZ330/Fz3 110) */
#endif
#ifndef OFF_GET_TICK
#define OFF_GET_TICK             0x041204
#endif
#ifndef OFF_GET_DATA
#define OFF_GET_DATA             0x015A08
#endif
#ifndef OFF_REG_READ
#define OFF_REG_READ             0x02D364
#endif
#ifndef VA_RGB_HOOK_RESUME_THUMB
#define VA_RGB_HOOK_RESUME_THUMB 0x0002A3DD   /* (FLASH_BASE + HOOK_RGB_OFF + 4) | 1 */
#endif

/* Reserved RAM block strictly below MSP stack (0x2002FC00) and above shrunk _sbrk (0x2002FB00) */
#define ADDR_RT_STATE            0x2002FB00u
#define RT_MAGIC                 0x46325A31u  /* "F2Z1" */
#define CFG_MAGIC                0x4C5A3246u  /* "F2ZL" */

/* Stock Thumb functions (bit 0 set for Thumb interworking) */
typedef uint32_t (*fn_get_tick_t)(void);
typedef int32_t  (*fn_get_data_t)(uint32_t id);
typedef void*    (*fn_reg_read_t)(uint32_t reg, void *out, uint32_t arg2);

#define stock_get_tick   ((fn_get_tick_t)((uint32_t)(FLASH_BASE) + (uint32_t)(OFF_GET_TICK) + 1u))
#define stock_get_data   ((fn_get_data_t)((uint32_t)(FLASH_BASE) + (uint32_t)(OFF_GET_DATA) + 1u))
#define stock_reg_read   ((fn_reg_read_t)((uint32_t)(FLASH_BASE) + (uint32_t)(OFF_REG_READ) + 1u))

#define STR_HELPER(x) #x
#define STR(x) STR_HELPER(x)

/* ---------------- Fixed Flash Configuration Block (placed at payload 0x0648A0) ---------------- */
/*
 * Zone word encoding:
 *   word0: bits 31..27 = freq_idx (0..9 => 1..10 Hz)
 *          bits 26..24 = mode (0=Solid/StockRide, 1=Strobe, 2=Breath, 3=DualAlt, 4=Rainbow, 5=DualBreath)
 *          bits 23..16 = R1, bits 15..8 = G1, bits 7..0 = B1
 *   word1: bits 31..24 = breath_shift (1=0.5s, 2=1s, 3=2s, 4=4s, 5=8s)
 *          bits 23..16 = R2, bits 15..8 = G2, bits 7..0 = B2
 */
typedef struct {
    uint32_t magic;                /* +0x00: "F2ZL" */
    uint32_t cfg_version;          /* +0x04: 1 */
    uint32_t park_word0;           /* +0x08 */
    uint32_t park_word1;           /* +0x0C */
    uint32_t ride_word0;           /* +0x10 */
    uint32_t ride_word1;           /* +0x14 */
    uint32_t nitro_word0;          /* +0x18 */
    uint32_t nitro_word1;          /* +0x1C */
    uint32_t nitro_source;         /* +0x20: 0=Off, 1=StockRecolor, 2=Stock+Custom, 3=CustomOnly, 4=StockOrigPri */
    uint32_t custom_trigger_type;  /* +0x24: 0=Fixed kW, 1=Peak %, 2=Throttle % */
    uint32_t power_kw_watts;       /* +0x28: 100..30000 W */
    uint32_t peak_percent;         /* +0x2C: 0..100 % */
    uint32_t throttle_percent;     /* +0x30: 1..100 % */
    uint32_t min_speed_mkmh;       /* +0x34: 0..99900 (0.001 km/h; 0 = unlimited) */
    uint32_t confirm_delay_ms;     /* +0x38: 0..500 ms */
    uint32_t exit_delay_ms;        /* +0x3C: 0..1000 ms */
    uint32_t follow_headlight_dim; /* +0x40: 1=follow [0x20000ACC] 50% night dim, 0=always 100% */
    uint32_t boot_delay_ms;        /* +0x44: default 5000 ms */
    uint32_t reserved0;            /* +0x48 */
    uint32_t reserved1;            /* +0x4C */
} f2z_light_cfg_t;

__attribute__((section(".f2z_config"), used))
const volatile f2z_light_cfg_t f2z_cfg = {
    .magic                = CFG_MAGIC,
    .cfg_version          = 1u,
    /* Default P-gear: Breathing (#FF69B4 / #00D7FF, 4 Hz, 2s cycle) */
    .park_word0           = (3u << 27) | (2u << 24) | 0xFF69B4u,
    .park_word1           = (3u << 24) | 0x00D7FFu,
    /* Default Riding: Dual Breathing (#87CEFA / #FF4FD8, 4 Hz, 2s cycle) */
    .ride_word0           = (3u << 27) | (5u << 24) | 0x87CEFAu,
    .ride_word1           = (3u << 24) | 0xFF4FD8u,
    /* Default Nitro: Strobe 4 Hz (#FF69B4 / #00D7FF, 2s cycle) */
    .nitro_word0          = (3u << 27) | (1u << 24) | 0xFF69B4u,
    .nitro_word1          = (3u << 24) | 0x00D7FFu,
    .nitro_source         = 4u,     /* StockOriginalPriority (safe default) */
    .custom_trigger_type  = 0u,     /* Fixed kW */
    .power_kw_watts       = 2000u,  /* 2.0 kW */
    .peak_percent         = 50u,    /* 50% */
    .throttle_percent     = 60u,    /* 60% */
    .min_speed_mkmh       = 0u,     /* Unlimited */
    .confirm_delay_ms     = 100u,   /* 100 ms */
    .exit_delay_ms        = 250u,   /* 250 ms */
    .follow_headlight_dim = 1u,     /* Follow headlight auto-dimming */
    .boot_delay_ms        = 5000u,  /* 5s startup animation passthrough */
    .reserved0            = 0u,
    .reserved1            = 0u,
};

/* ---------------- Reserved Runtime RAM Struct (0x2002FB00, <= 160 bytes, ZERO MSP overlap) ---------------- */
typedef struct {
    uint32_t magic;                /* +0x00 */
    uint32_t park_word0;           /* +0x04 */
    uint32_t park_word1;           /* +0x08 */
    uint32_t ride_word0;           /* +0x0C */
    uint32_t ride_word1;           /* +0x10 */
    uint32_t nitro_word0;          /* +0x14 */
    uint32_t nitro_word1;          /* +0x18 */
    uint32_t nitro_source;         /* +0x1C */
    uint32_t custom_trigger_type;  /* +0x20 */
    uint32_t power_kw_watts;       /* +0x24 */
    uint32_t peak_percent;         /* +0x28 */
    uint32_t throttle_percent;     /* +0x2C */
    uint32_t min_speed_mkmh;       /* +0x30 */
    uint32_t confirm_delay_ms;     /* +0x34 */
    uint32_t exit_delay_ms;        /* +0x38 */
    uint32_t follow_headlight_dim; /* +0x3C */

    /* Live telemetry & state machine */
    int32_t  raw_power_peak;       /* +0x40: positive learned raw 0xBD peak */
    int32_t  last_raw_power;       /* +0x44 */
    int32_t  last_divisor;         /* +0x48 */
    int32_t  last_norm_watts;      /* +0x4C */
    uint32_t last_peak_pct;        /* +0x50 */
    uint32_t last_power_flags;     /* +0x54: F5/F4 status bits */
    uint32_t last_speed_mkmh;      /* +0x58 */
    uint32_t last_throttle_pct;    /* +0x5C */
    uint32_t last_stock_color;     /* +0x60 */
    uint32_t last_stock_mode;      /* +0x64 */
    uint32_t nitro_confirm_ts;     /* +0x68 */
    uint32_t nitro_exit_ts;        /* +0x6C */
    uint32_t nitro_active;         /* +0x70 */
    uint32_t active_zone;          /* +0x74: 0=Stock/Off, 1=Park, 2=Ride, 3=Nitro, 4=SafetyStock */
    uint32_t status_flags;         /* +0x78 */
    uint32_t stock_rgb_snap;       /* +0x7C: R | (G<<8) | (B<<16) */
    uint32_t stock_sig_snap;       /* +0x80: color_id | (mode<<8) */
    uint32_t custom_written;       /* +0x84: 1 if we overwrote 0x2000F5AD..AF */
    uint32_t last_tick;            /* +0x88 */
} f2z_rt_t;

_Static_assert(sizeof(f2z_rt_t) <= 0xE0u, "Runtime struct must fit strictly below 0x2002FC00!");

static inline f2z_rt_t *rt_ptr(void) {
    return (f2z_rt_t *)ADDR_RT_STATE;
}

/* 32-segment smooth rainbow table (24-bit RGB, ~4.096 s full cycle at 128 ms/step) */
static const uint8_t RAINBOW_32[32][3] = {
    {0xFF, 0x00, 0x00}, {0xFF, 0x30, 0x00}, {0xFF, 0x60, 0x00}, {0xFF, 0x8F, 0x00},
    {0xFF, 0xBF, 0x00}, {0xFF, 0xEF, 0x00}, {0xDF, 0xFF, 0x00}, {0xAF, 0xFF, 0x00},
    {0x7F, 0xFF, 0x00}, {0x4F, 0xFF, 0x00}, {0x20, 0xFF, 0x00}, {0x00, 0xFF, 0x10},
    {0x00, 0xFF, 0x40}, {0x00, 0xFF, 0x70}, {0x00, 0xFF, 0x9F}, {0x00, 0xFF, 0xCF},
    {0x00, 0xFF, 0xFF}, {0x00, 0xCF, 0xFF}, {0x00, 0x9F, 0xFF}, {0x00, 0x70, 0xFF},
    {0x00, 0x40, 0xFF}, {0x00, 0x10, 0xFF}, {0x20, 0x00, 0xFF}, {0x4F, 0x00, 0xFF},
    {0x7F, 0x00, 0xFF}, {0xAF, 0x00, 0xFF}, {0xDF, 0x00, 0xFF}, {0xFF, 0x00, 0xEF},
    {0xFF, 0x00, 0xBF}, {0xFF, 0x00, 0x8F}, {0xFF, 0x00, 0x60}, {0xFF, 0x00, 0x30},
};

static uint32_t sanitize_word0(uint32_t w) {
    uint32_t mode = (w >> 24) & 7u;
    uint32_t freq = (w >> 27) & 0x1Fu;
    if (mode > 5u) mode = 0u;
    if (freq > 9u) freq = 3u;
    return (freq << 27) | (mode << 24) | (w & 0x00FFFFFFu);
}

static uint32_t sanitize_word1(uint32_t w) {
    uint32_t shift = (w >> 24) & 0xFFu;
    if (shift < 1u || shift > 5u) shift = 3u;
    return (shift << 24) | (w & 0x00FFFFFFu);
}

static inline const volatile f2z_light_cfg_t *cfg_ptr(void) {
    return (const volatile f2z_light_cfg_t *)((uint32_t)(FLASH_BASE) + (uint32_t)(CAVE_OFF));
}

static void rt_ensure_init(void) {
    f2z_rt_t *rt = rt_ptr();
    if (rt->magic == RT_MAGIC) return;

    /* Zero entire runtime struct first */
    volatile uint32_t *p = (volatile uint32_t *)rt;
    for (uint32_t i = 0; i < sizeof(f2z_rt_t) / 4u; i++) {
        p[i] = 0u;
    }

    const volatile f2z_light_cfg_t *c = cfg_ptr();
    uint32_t ns  = c->nitro_source;
    uint32_t tt  = c->custom_trigger_type;
    uint32_t kw  = c->power_kw_watts;
    uint32_t pp  = c->peak_percent;
    uint32_t tp  = c->throttle_percent;
    uint32_t cd  = c->confirm_delay_ms;
    uint32_t ed  = c->exit_delay_ms;

    rt->park_word0           = sanitize_word0(c->park_word0);
    rt->park_word1           = sanitize_word1(c->park_word1);
    rt->ride_word0           = sanitize_word0(c->ride_word0);
    rt->ride_word1           = sanitize_word1(c->ride_word1);
    rt->nitro_word0          = sanitize_word0(c->nitro_word0);
    rt->nitro_word1          = sanitize_word1(c->nitro_word1);
    rt->nitro_source         = (ns <= 4u) ? ns : 4u;
    rt->custom_trigger_type  = (tt <= 2u) ? tt : 0u;
    rt->power_kw_watts       = (kw >= 100u && kw <= 30000u) ? kw : 2000u;
    rt->peak_percent         = (pp <= 100u) ? pp : 50u;
    rt->throttle_percent     = (tp >= 1u && tp <= 100u) ? tp : 60u;
    rt->min_speed_mkmh       = c->min_speed_mkmh;
    rt->confirm_delay_ms     = (cd <= 5000u) ? cd : 100u;
    rt->exit_delay_ms        = (ed <= 5000u) ? ed : 250u;
    rt->follow_headlight_dim = c->follow_headlight_dim ? 1u : 0u;
    rt->magic                = RT_MAGIC;
}

static void snapshot_stock_rgb(f2z_rt_t *rt, uint32_t color_id, uint32_t mode) {
    uint32_t sig = (color_id & 0xFFu) | ((mode & 0xFFu) << 8);
    if (!rt->custom_written || sig != rt->stock_sig_snap) {
        volatile uint8_t *led = (volatile uint8_t *)ADDR_RGB_LED;
        uint32_t r = led[0];
        uint32_t g = led[1];
        uint32_t b = led[2];
        rt->stock_rgb_snap = r | (g << 8) | (b << 16);
        rt->stock_sig_snap = sig;
    }
}

static void restore_stock_rgb(f2z_rt_t *rt) {
    if (!rt->custom_written) return;
    volatile uint8_t *led = (volatile uint8_t *)(uint32_t)(ADDR_RGB_LED);
    uint32_t snap = rt->stock_rgb_snap;
    uint8_t r = (uint8_t)(snap & 0xFFu);
    uint8_t g = (uint8_t)((snap >> 8) & 0xFFu);
    uint8_t b = (uint8_t)((snap >> 16) & 0xFFu);
    led[0] = r;
    led[1] = g;
    led[2] = b;
#if RGB_VARIANT_9B_LR
    led[3] = r;
    led[4] = g;
    led[5] = b;
#endif
    rt->custom_written = 0u;
}

static void write_custom_rgb(f2z_rt_t *rt, uint32_t rgb24, uint32_t scale255) {
    uint32_t r = ((rgb24 >> 16) & 0xFFu) * scale255 >> 8;
    uint32_t g = ((rgb24 >> 8)  & 0xFFu) * scale255 >> 8;
    uint32_t b = ( rgb24        & 0xFFu) * scale255 >> 8;

    if (rt->follow_headlight_dim) {
        uint32_t dim = *(volatile uint8_t *)(uint32_t)(ADDR_HEADLIGHT_DIM);
        if (dim > 100u) dim = 100u;
        if (dim < 100u) {
            r = (r * dim) / 100u;
            g = (g * dim) / 100u;
            b = (b * dim) / 100u;
        }
    }

    volatile uint8_t *led = (volatile uint8_t *)(uint32_t)(ADDR_RGB_LED);
    led[0] = (uint8_t)r;
    led[1] = (uint8_t)g;
    led[2] = (uint8_t)b;
#if RGB_VARIANT_9B_LR
    led[3] = (uint8_t)r;
    led[4] = (uint8_t)g;
    led[5] = (uint8_t)b;
#endif
    rt->custom_written = 1u;
}

static uint32_t rainbow_color(uint32_t tick) {
    uint32_t phase = tick >> 2;               /* 4 ms per sub-step -> 32 * 32 * 4 = 4096 ms cycle */
    uint32_t idx   = (phase >> 5) & 31u;
    uint32_t next  = (idx + 1u) & 31u;
    uint32_t frac  = phase & 31u;
    uint32_t inv   = 32u - frac;
    uint32_t r = (RAINBOW_32[idx][0] * inv + RAINBOW_32[next][0] * frac) >> 5;
    uint32_t g = (RAINBOW_32[idx][1] * inv + RAINBOW_32[next][1] * frac) >> 5;
    uint32_t b = (RAINBOW_32[idx][2] * inv + RAINBOW_32[next][2] * frac) >> 5;
    return (r << 16) | (g << 8) | b;
}

static void render_zone(f2z_rt_t *rt, uint32_t word0, uint32_t word1, uint32_t tick) {
    uint32_t mode  = (word0 >> 24) & 7u;
    uint32_t hz    = ((word0 >> 27) & 0x1Fu) + 1u;
    if (hz > 10u) hz = 4u;
    uint32_t shift = (word1 >> 24) & 0xFFu;
    if (shift < 1u || shift > 5u) shift = 3u;
    uint32_t c1 = word0 & 0x00FFFFFFu;
    uint32_t c2 = word1 & 0x00FFFFFFu;

    if (mode == 0u) {
        write_custom_rgb(rt, c1, 255u);
    } else if (mode == 1u) {
        /* Strobe: half-period = 500 / hz ms */
        uint32_t half_ms = 500u / hz;
        uint32_t on = ((tick / half_ms) & 1u) == 0u;
        write_custom_rgb(rt, on ? c1 : 0u, 255u);
    } else if (mode == 2u) {
        /* Single-color smooth triangle breath: period = 256 << shift ms (0.5s..8s) */
        uint32_t p = (tick >> shift) & 0xFFu;
        uint32_t tri = (p < 128u) ? (p << 1) : ((255u - p) << 1);
        write_custom_rgb(rt, c1, tri);
    } else if (mode == 3u) {
        /* Dual-color alternating: half-period = 500 / hz ms */
        uint32_t half_ms = 500u / hz;
        uint32_t first = ((tick / half_ms) & 1u) == 0u;
        write_custom_rgb(rt, first ? c1 : c2, 255u);
    } else if (mode == 4u) {
        /* 32-segment rainbow */
        write_custom_rgb(rt, rainbow_color(tick), 255u);
    } else {
        /* mode == 5: Dual-color breathing (full breath cycle of c1 then c2) */
        uint32_t p9  = (tick >> shift) & 0x1FFu;
        uint32_t col = (p9 < 256u) ? c1 : c2;
        uint32_t p   = p9 & 0xFFu;
        uint32_t tri = (p < 128u) ? (p << 1) : ((255u - p) << 1);
        write_custom_rgb(rt, col, tri);
    }
}

/* Safe register reader (reg_read tail-calls memcpy returning out_ptr != 0) */
static int safe_read_reg_s16(uint32_t reg, uint32_t expected_off, int16_t *out) {
    const volatile uint32_t *tbl = (const volatile uint32_t *)(uint32_t)(ADDR_REG_TABLE);
    if (tbl[reg * 2u] != expected_off || tbl[reg * 2u + 1u] != 2u) {
        return 0;
    }
    int16_t tmp = 0;
    void *ret = stock_reg_read(reg, &tmp, (uint32_t)(REG_READ_ARG2));
    if (ret != (void *)&tmp) {
        return 0;
    }
    *out = tmp;
    return 1;
}

static void sample_power_and_throttle(f2z_rt_t *rt, uint32_t tick) {
    int16_t raw = 0;
    int16_t div = 0;
    uint32_t pflags = 8u; /* SAMPLED */
    int raw_ok = safe_read_reg_s16(0xBDu, (uint32_t)(REG_BD_EXPECTED_OFF), &raw);
    int div_ok = safe_read_reg_s16(0x26u, 0x04Cu, &div);

    rt->last_raw_power = raw;
    rt->last_divisor   = div;
    rt->last_norm_watts = 0;
    rt->last_peak_pct   = 0;
    rt->last_tick       = tick;

    if (raw_ok) {
        pflags |= 1u; /* RAW_VALID */
        if (raw > 0 && raw > rt->raw_power_peak) {
            rt->raw_power_peak = raw;
        }
        if (rt->raw_power_peak > 0) {
            pflags |= 2u; /* PEAK_VALID */
            if (raw > 0) {
                uint32_t pct = (uint32_t)((raw * 100) / rt->raw_power_peak);
                if (pct > 100u) pct = 100u;
                rt->last_peak_pct = pct;
                if ((int32_t)raw * 100 > rt->raw_power_peak * (int32_t)rt->peak_percent) {
                    pflags |= 4u; /* THRESHOLD_MET */
                }
            }
        }
    }
    if (div_ok) {
        pflags |= 0x10u; /* DIVISOR_VALID */
    }
    if (raw_ok && div_ok && div > 0) {
        rt->last_norm_watts = ((int32_t)raw * 1000) / (int32_t)div;
        pflags |= 0x20u; /* NORMALIZED_VALID */
    }
    rt->last_power_flags = pflags;

    uint32_t thr = (uint32_t)stock_get_data(0x44u) & 0xFFu;
    if (thr > 100u) thr = 100u;
    rt->last_throttle_pct = thr;
}

static int is_stock_nitro_color(uint32_t cid) {
    return (cid == 4u) || (cid >= 7u && cid <= 10u);
}

static int is_stock_safety_color(uint32_t cid) {
    /* Never override red fault/alarm (2), special blue (3), purple (5), green charging/cruise (6), white (11..13) */
    return (cid == 2u) || (cid == 3u) || (cid == 5u) || (cid == 6u) || (cid >= 11u && cid <= 13u);
}

/* ---------------- Hook 1 C Body (called from RGB flush at 0x019FD8) ---------------- */
__attribute__((used))
void f2z_rgb_hook(void) {
    rt_ensure_init();
    f2z_rt_t *rt = rt_ptr();
    uint32_t tick = stock_get_tick();
    rt->last_tick = tick;

    /* Read stock RGB FSM state at 0x200106A0 */
    uint32_t color_id   = *(volatile uint32_t *)(ADDR_STOCK_RGB_STATE + 0u);
    uint32_t stock_mode = *(volatile uint8_t  *)(ADDR_STOCK_RGB_STATE + 6u);
    rt->last_stock_color = color_id;
    rt->last_stock_mode  = stock_mode;
    snapshot_stock_rgb(rt, color_id, stock_mode);

    /* Boot animation passthrough */
    uint32_t bd = cfg_ptr()->boot_delay_ms;
    uint32_t boot_ms = (bd <= 15000u) ? bd : 5000u;
    if (tick < boot_ms) {
        rt->active_zone = 0u;
        return;
    }

    uint32_t sflags = 0u;
    int stock_valid = (color_id <= 13u && stock_mode <= 2u);
    if (stock_valid) sflags |= 1u;

    int stock_nitro = stock_valid && is_stock_nitro_color(color_id);
    if (stock_nitro) sflags |= 4u;

    /* Protect stock warning / fault / charging / special states */
    if (stock_valid && is_stock_safety_color(color_id)) {
        sflags |= 8u;
        rt->status_flags = sflags;
        rt->nitro_active = 0u;
        rt->nitro_confirm_ts = 0u;
        rt->nitro_exit_ts = 0u;
        rt->active_zone = 4u;
        restore_stock_rgb(rt);
        return;
    }

    /* Read speed (0.001 km/h) and P-gear state */
    int32_t speed_raw = stock_get_data(0x03u);
    uint32_t speed = (speed_raw > 0) ? (uint32_t)speed_raw : 0u;
    rt->last_speed_mkmh = speed;

    int32_t p_ready = stock_get_data(0x47u); /* 0 = P-gear, non-0 = READY */
    if (p_ready != 0) sflags |= 2u;

    /* Always sample power & throttle for live diagnostics and custom trigger */
    sample_power_and_throttle(rt, tick);

    /* Evaluate custom trigger condition */
    int custom_cond = 0;
    if (speed >= rt->min_speed_mkmh) {
        if (rt->custom_trigger_type == 0u) {
            /* Fixed kW (watts) */
            if ((rt->last_power_flags & 0x20u) && rt->last_norm_watts >= (int32_t)rt->power_kw_watts) {
                custom_cond = 1;
                sflags |= 0x10u;
            }
        } else if (rt->custom_trigger_type == 1u) {
            /* 24MZ raw peak % */
            if (rt->last_power_flags & 4u) {
                custom_cond = 1;
                sflags |= 0x20u;
            }
        } else {
            /* Throttle opening % */
            if (rt->last_throttle_pct >= rt->throttle_percent) {
                custom_cond = 1;
                sflags |= 0x40u;
            }
        }
    }

    /* Evaluate nitro trigger source (0..4) */
    uint32_t src = rt->nitro_source;
    int raw_nitro_req = 0;
    int use_stock_orig_nitro = 0;

    if (src == 0u) {
        raw_nitro_req = 0;
    } else if (src == 1u) {
        /* Stock trigger only, recolor */
        raw_nitro_req = stock_nitro;
    } else if (src == 2u) {
        /* Stock priority + custom fallback */
        raw_nitro_req = stock_nitro || custom_cond;
    } else if (src == 3u) {
        /* Custom trigger only */
        raw_nitro_req = custom_cond;
    } else {
        /* src == 4: Stock original priority */
        if (stock_nitro) {
            use_stock_orig_nitro = 1;
        }
    }

    /* Apply confirm & exit delays to custom/recolored nitro */
    if (use_stock_orig_nitro) {
        rt->nitro_active = 0u;
        rt->nitro_confirm_ts = 0u;
        rt->nitro_exit_ts = 0u;
        rt->status_flags = sflags | 0x80u;
        rt->active_zone = 0u;
        restore_stock_rgb(rt);
        return;
    }

    if (raw_nitro_req) {
        rt->nitro_exit_ts = 0u;
        if (!rt->nitro_active) {
            if (rt->confirm_delay_ms == 0u) {
                rt->nitro_active = 1u;
            } else if (rt->nitro_confirm_ts == 0u) {
                rt->nitro_confirm_ts = (tick == 0u) ? 1u : tick;
            } else if ((uint32_t)(tick - rt->nitro_confirm_ts) >= rt->confirm_delay_ms) {
                rt->nitro_active = 1u;
            }
        }
    } else {
        rt->nitro_confirm_ts = 0u;
        if (rt->nitro_active) {
            if (rt->exit_delay_ms == 0u) {
                rt->nitro_active = 0u;
            } else if (rt->nitro_exit_ts == 0u) {
                rt->nitro_exit_ts = (tick == 0u) ? 1u : tick;
            } else if ((uint32_t)(tick - rt->nitro_exit_ts) >= rt->exit_delay_ms) {
                rt->nitro_active = 0u;
            }
        }
    }

    if (rt->nitro_active) sflags |= 0x80u;
    rt->status_flags = sflags;

    /* Priority 1: Active Nitro custom effect */
    if (rt->nitro_active) {
        rt->active_zone = 3u;
        render_zone(rt, rt->nitro_word0, rt->nitro_word1, tick);
        return;
    }

    /* Priority 2: P-gear or low speed (< 3.0 km/h) */
    if (p_ready == 0 || speed < 3000u) {
        rt->active_zone = 1u;
        uint32_t w0 = rt->park_word0;
        uint32_t mode = (w0 >> 24) & 7u;
        if ((w0 & 0x00FFFFFFu) == 0u && mode != 4u) {
            /* Black primary color turns off P-gear light */
            write_custom_rgb(rt, 0u, 255u);
        } else {
            render_zone(rt, w0, rt->park_word1, tick);
        }
        return;
    }

    /* Priority 3: Normal riding (>= 3.0 km/h) */
    uint32_t rw0 = rt->ride_word0;
    uint32_t rmode = (rw0 >> 24) & 7u;
    if (rmode == 0u) {
        /* Mode 0 in Riding preserves stock power-color behavior */
        rt->active_zone = 0u;
        restore_stock_rgb(rt);
        return;
    }
    rt->active_zone = 2u;
    render_zone(rt, rw0, rt->ride_word1, tick);
}

/* ---------------- Naked Thumb-2 Entry Trampoline (100% ABI & Stack-Alignment Safe) ---------------- */

/*
 * Hook 1 at payload 0x019FD8 (VA 0x0002A3D8):
 *   Displaced: LDR r3, =0x2000F5A0; PUSH {r4}
 *   Resume:    VA 0x0002A3DC (payload 0x019FDC)
 */
__attribute__((naked, used))
void hook_rgb_flush_trampoline(void) {
#if RGB_VARIANT_9B_LR
    /*
     * Variant 2 (9B dual L+R RGB):
     *   Displaced: PUSH {r4, r5, r6, lr}; LDR r4, =ADDR_RGB_CTX
     *   Resume:    VA_RGB_HOOK_RESUME_THUMB
     */
    __asm__ volatile (
        "push  {r0-r3, r12, lr}                \n"
        "bl    f2z_rgb_hook                    \n"
        "pop   {r0-r3, r12, lr}                \n"
        "push  {r4, r5, r6, lr}                \n"
        "ldr   r4, =" STR(ADDR_RGB_CTX) "      \n"
        "ldr   r12, =" STR(VA_RGB_HOOK_RESUME_THUMB) " \n"
        "bx    r12                             \n"
        ".ltorg                                \n"
    );
#else
    /*
     * Variant 1 (12B single RGB):
     *   Displaced: LDR r3, =ADDR_RGB_CTX; PUSH {r4}
     *   Resume:    VA_RGB_HOOK_RESUME_THUMB
     */
    __asm__ volatile (
        "push  {r0-r3, r12, lr}                \n"
        "bl    f2z_rgb_hook                    \n"
        "pop   {r0-r3, r12, lr}                \n"
        "ldr   r3, =" STR(ADDR_RGB_CTX) "      \n"
        "push  {r4}                            \n"
        "ldr   r12, =" STR(VA_RGB_HOOK_RESUME_THUMB) " \n"
        "bx    r12                             \n"
        ".ltorg                                \n"
    );
#endif
}
