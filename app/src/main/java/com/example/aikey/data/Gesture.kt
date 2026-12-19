package com.example.aikey.data

enum class Gesture(val label: String, val prefsKey: String) {
    SINGLE("单击", "action_single"),
    DOUBLE("双击", "action_double"),
    TRIPLE("三击", "action_triple"),
    LONG("长按", "action_long")
}
