package com.example.aikey.nfc;

interface INfcUserService {
    void destroy() = 16777114;
    void exit() = 1;
    String getStatus() = 2;
    String setEnabled(boolean enabled) = 3;
}
