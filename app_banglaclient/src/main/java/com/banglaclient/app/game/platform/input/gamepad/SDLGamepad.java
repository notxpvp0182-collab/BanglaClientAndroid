package com.banglaclient.app.game.platform.input.gamepad;

import android.view.KeyEvent;
import android.view.MotionEvent;

import com.banglaclient.app.game.platform.input.PlatformGamepad;

import com.banglaclient.sdl.input.SDLControllerManager;


/**
 * SDL3 Gamepad implementation
 */
public class SDLGamepad implements PlatformGamepad {
    @Override
    public void sendKeyEvent(KeyEvent event) {
        SDLControllerManager.onNativeButton(event.getDeviceId(), event.getKeyCode(), event.getScanCode(), event.getAction() == KeyEvent.ACTION_DOWN);
    }

    @Override
    public void sendMotionEvent(MotionEvent event) {
        SDLControllerManager.handleJoystickMotionEvent(event);
    }

    @Override
    public void onDestroy() {

    }
}
