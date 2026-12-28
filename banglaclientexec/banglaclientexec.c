//
// Created by maks on 30.06.2026.
//

#include <banglaclientexec.h>
#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include <driver_helper/nsbypass.h>
#include <dlfcn.h>

#include "utils.h"
#include "paths.h"

banglaclientexec_renderspec_t banglaclientexec_renderspec;

const char* banglaclientexec_native_dir = NULL;
char* native_egl_path = NULL;
bool egl_use_bypass = false;

JNIEXPORT jboolean JNICALL
Java_com_banglaclient_banglaclientexec_BanglaClientExec_prepareEgl(JNIEnv *env, jclass clazz, jstring egl_path,
                                               jboolean use_bypass, jboolean use_gles,
                                               jint gles_version) {
    save_jvm_string(env, &native_egl_path, egl_path);
    if(native_egl_path == NULL) return false;
    if(use_bypass && !get_primary_namespace()) return false;
    egl_use_bypass = use_bypass;
    void* preload_handle = banglaclientexec_acq_egl_handle();
    if(!preload_handle) {
        printf("BanglaClientExec: Failed to load EGL: %s\n", dlerror());
        return false;
    }
    printf("BanglaClientExec: Loaded EGL %s (banglaclientexec namespace: %b)\n", native_egl_path, egl_use_bypass);
    banglaclientexec_renderspec.force_gles_context = use_gles;
    banglaclientexec_renderspec.override_major_version = gles_version;
    return true;
}

JNIEXPORT void JNICALL
Java_com_banglaclient_banglaclientexec_BanglaClientExec_setNativeLibraryDir(JNIEnv *env, jclass clazz, jstring dir) {
    save_jvm_string(env, (char **) &banglaclientexec_native_dir, dir);
    return;
}

JNIEXPORT void JNICALL
Java_com_banglaclient_banglaclientexec_BanglaClientExec_setDisplayParams(JNIEnv *env, jclass clazz, jint width,
                                                     jint height, jfloat hz) {
    // TODO: implement setDisplayParams()
    banglaclientexec_renderspec.disp_width = width;
    banglaclientexec_renderspec.disp_height = height;
    banglaclientexec_renderspec.disp_hz = hz;
}

void* banglaclientexec_acq_egl_handle() {
    int flags = RTLD_LOCAL | RTLD_NOW;
    if(egl_use_bypass) {
        struct android_namespace_t* ns = get_primary_namespace();
        if(ns == NULL) return NULL;
        return linker_ns_dlopen(ns, native_egl_path, flags);
    }
    else return dlopen(native_egl_path, flags);
}

