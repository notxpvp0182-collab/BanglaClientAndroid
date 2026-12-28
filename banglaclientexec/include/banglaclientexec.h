//
// Created by maks on 30.06.2026.
//

#include <stdbool.h>

#ifndef POJAVLAUNCHER_BANGLACLIENTEXEC_H
#define POJAVLAUNCHER_BANGLACLIENTEXEC_H


typedef struct {
    int force_gles_context;
    int override_major_version;
    int disp_width;
    int disp_height;
    float disp_hz;
} banglaclientexec_renderspec_t;

extern banglaclientexec_renderspec_t banglaclientexec_renderspec;

extern const char* banglaclientexec_native_dir;
void* banglaclientexec_acq_vulkan_handle();
void* banglaclientexec_acq_egl_handle();
void banglaclientexec_make_bigcore_affine();

#endif //POJAVLAUNCHER_BANGLACLIENTEXEC_H
