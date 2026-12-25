package com.example.aikey.nfc

enum class NfcState(val code: Int, val label: String) {
    UNKNOWN(-1, "未知"),
    OFF(1, "已关闭"),
    TURNING_ON(2, "正在开启"),
    ON(3, "已开启"),
    TURNING_OFF(4, "正在关闭");

    val isTurning: Boolean
        get() = this == TURNING_ON || this == TURNING_OFF

    companion object {
        fun fromCode(code: Int): NfcState {
            return entries.firstOrNull { it.code == code } ?: UNKNOWN
        }
    }
}

data class NfcResult(
    val success: Boolean,
    val state: NfcState,
    val error: String? = null,
    val methods: String? = null
) {
    /** true 只代表 STATE_ON；UNKNOWN / TURNING_* 返回 null，避免误判为关闭。 */
    val enabled: Boolean?
        get() = when (state) {
            NfcState.ON -> true
            NfcState.OFF -> false
            else -> null
        }
}
