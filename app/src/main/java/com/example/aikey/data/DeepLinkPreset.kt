package com.example.aikey.data

enum class DeepLinkPreset(
    val id: String,
    val label: String,
    val uri: String,
    val command: String? = null,
    val subtitle: String = "通过深度链接跳转"
) {
    WECHAT_SCAN(
        "wechat_scan",
        "微信扫一扫",
        "#Intent;action=com.tencent.mm.action.BIZSHORTCUT;launchFlags=0x14000000;package=com.tencent.mm;B.LauncherUI.From.Scaner.Shortcut=true;end"
    ),
    WECHAT_PAY(
        "wechat_pay",
        "微信付款码",
        "#Intent;action=com.tencent.mm.action.BIZSHORTCUT;launchFlags=0x14000000;package=com.tencent.mm;S.LauncherUI.Shortcut.LaunchType=launch_type_offline_wallet;end"
    ),
    ALIPAY_SCAN(
        "alipay_scan",
        "支付宝扫一扫",
        "alipays://platformapi/startapp?appId=10000007&sourceId=scan3dtouch#Intent;component=com.eg.android.AlipayGphone/com.alipay.mobile.quinox.LauncherActivity;B.directly=true;B.fromDesktop=true;end"
    ),
    ALIPAY_PAY(
        "alipay_pay",
        "支付宝付款码",
        "alipays://platformapi/startapp?saId=20000056&source=shortcut#Intent;component=com.eg.android.AlipayGphone/com.alipay.mobile.quinox.LauncherActivity;B.directly=true;B.fromDesktop=true;end"
    ),
    ALIPAY_TRANSIT(
        "alipay_transit",
        "支付宝乘车码",
        "alipays://platformapi/startapp?appId=200011235&chInfo=ch_oppoSide"
    ),
    ALIPAY_SCAN_SHIZUKU(
        "alipay_scan_shizuku",
        "支付宝扫一扫（shizuku）",
        "",
        command = "am start -n com.eg.android.AlipayGphone/com.alipay.mobile.quinox.LauncherActivity -a android.intent.action.VIEW -d 'alipays://platformapi/startapp?appId=10000007&sourceId=scan3dtouch' --ez directly true --ez fromDesktop true",
        subtitle = "通过命令跳转，适用于深度链接跳转被系统拦截的情况"
    ),
    ALIPAY_PAY_SHIZUKU(
        "alipay_pay_shizuku",
        "支付宝付款码（shizuku）",
        "",
        command = "am start -n com.eg.android.AlipayGphone/com.alipay.mobile.quinox.LauncherActivity -a android.intent.action.VIEW -d 'alipays://platformapi/startapp?saId=20000056&source=shortcut' --ez directly true --ez fromDesktop true",
        subtitle = "通过命令跳转，适用于深度链接跳转被系统拦截的情况"
    );

    val isCommand: Boolean
        get() = !command.isNullOrBlank()

    companion object {
        fun fromId(id: String?): DeepLinkPreset? {
            if (id.isNullOrBlank()) return null
            return entries.firstOrNull { it.id == id }
        }
    }
}
