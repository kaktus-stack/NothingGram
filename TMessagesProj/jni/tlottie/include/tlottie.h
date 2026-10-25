#ifndef TLOTTIE_H
#define TLOTTIE_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define TLOTTIE_OK 0

#define TLOTTIE_FITZ_NONE 0
#define TLOTTIE_FITZ_TYPE_12 1
#define TLOTTIE_FITZ_TYPE_3 2
#define TLOTTIE_FITZ_TYPE_4 3
#define TLOTTIE_FITZ_TYPE_5 4
#define TLOTTIE_FITZ_TYPE_6 5

typedef enum {
    TLOTTIE_CHANNEL_RGBA = 0,
    TLOTTIE_CHANNEL_BGRA = 1,
    TLOTTIE_CHANNEL_ARGB = 2,
    TLOTTIE_CHANNEL_ABGR = 3
} TlottieChannelOrder;

typedef struct {
    const uint8_t *prefix;
    size_t prefix_len;
    uint32_t color;
} TLottieLayerColorReplacement;

typedef struct {
    uint32_t old_color;
    uint32_t new_color;
} TLottieColorReplacement;

typedef struct TLottieInstance TLottieInstance;

TLottieInstance *tlottie_new_with_options(
    const uint8_t *json, size_t json_length, uint32_t fitz_modifier,
    const TLottieLayerColorReplacement *layer_replacements, size_t layer_replacements_count,
    const TLottieColorReplacement *color_replacements, size_t color_replacements_count,
    TlottieChannelOrder channel_order);

TLottieInstance *tlottie_new(const uint8_t *json, size_t json_length);

void tlottie_drop(TLottieInstance *instance);

uint32_t tlottie_frame_count(const TLottieInstance *instance);
float tlottie_frame_rate(const TLottieInstance *instance);
uint32_t tlottie_width(const TLottieInstance *instance);
uint32_t tlottie_height(const TLottieInstance *instance);

int32_t tlottie_render_alpha8_with_options(
    TLottieInstance *instance, float frame,
    uint32_t width, uint32_t height, uint8_t *buffer, size_t buffer_size,
    uint32_t bytes_per_pixel, float curve_tolerance, int clear);

int32_t tlottie_render_with_options(
    TLottieInstance *instance, float frame,
    uint32_t width, uint32_t height, uint32_t *buffer, size_t buffer_size,
    uint32_t bytes_per_pixel, float curve_tolerance, int clear);

int32_t tlottie_render_alpha8(
    TLottieInstance *instance, float frame,
    uint32_t width, uint32_t height, uint8_t *buffer, size_t buffer_size,
    uint32_t bytes_per_pixel);

int32_t tlottie_render(
    TLottieInstance *instance, float frame,
    uint32_t width, uint32_t height, uint32_t *buffer, size_t buffer_size,
    uint32_t bytes_per_pixel);

#ifdef __cplusplus
}
#endif

#endif // TLOTTIE_H
