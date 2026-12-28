package com.banglaclient.sdl;

import static com.banglaclient.sdl.SDLConstants.SDL_INIT_AUDIO;
import static com.banglaclient.sdl.SDLConstants.SDL_INIT_CONTROLLER;
import static com.banglaclient.sdl.SDLConstants.SDL_INIT_EVERYTHING;

import android.app.Activity;
import android.content.Context;

import com.banglaclient.sdl.audio.SDLAudioManager;
import com.banglaclient.sdl.hid.HIDDeviceManager;
import com.banglaclient.sdl.input.SDLControllerManager;

public class SDLSubsystem {
    private static int mInitializedSubsystems = SDL_INIT_EVERYTHING;
    private static int mCompiledSubsystems = SDL_INIT_EVERYTHING;

    static public void setupAllSubsystems(Activity context) {
        setupSubsystems(context, SDL_INIT_EVERYTHING);
    }

    static public void setupSubsystems(Activity context, int subsystems) {
        SDL.setContext(context);

        mCompiledSubsystems = SDL.nativeGetCompiledSubsystems();
        mInitializedSubsystems = (subsystems & mCompiledSubsystems);

        if (isSubsystemCompiled(SDL_INIT_AUDIO)) {
            SDLAudioManager.nativeSetupJNI();
        }

        if (isSubsystemCompiled(SDL_INIT_CONTROLLER)) {
            HIDDeviceManager.acquire(context);
            SDLControllerManager.nativeSetupJNI();
        }
    }

    static public void initialize() {
        initialize(mInitializedSubsystems);
    }

    static public void initialize(int subsystems) {
        SDL.setContext(null);
        SDL.setNativeSurface(null);

        if (isSubsystemCompiled(SDL_INIT_AUDIO)) {
            SDLAudioManager.initialize();
        }

        if (isSubsystemCompiled(SDL_INIT_CONTROLLER)) {
            SDLControllerManager.initialize();
        }
    }

    static boolean isSubsystemInitialized(int subsystem) {
        return (mInitializedSubsystems & subsystem) != 0;
    }

    public static boolean isSubsystemCompiled(int subsystem) {
        return (mCompiledSubsystems & subsystem) != 0;
    }

    static boolean isControllerManagerReady() {
        return isSubsystemInitialized(SDL_INIT_CONTROLLER);
    }

}
