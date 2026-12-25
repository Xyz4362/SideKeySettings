package com.example.aikey.shortcuts;

interface IShortcutUserService {
    void destroy() = 16777114;
    void exit() = 1;
    String listShortcuts(in String[] packages, int kind) = 2;
    String startShortcut(String packageName, String shortcutId) = 3;
}
