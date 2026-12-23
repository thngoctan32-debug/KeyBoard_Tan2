package com.poohkids.calcime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import java.util.concurrent.CopyOnWriteArraySet

data class OtpEntry(
    val code: String,
    val sender: String,
    val receivedAtMs: Long
)

object OtpSmsStore {
    private const val PREFS_NAME = "keyboard_tan_otp_prefs"
    private const val KEY_OTP_CODE = "otp_code"
    private const val KEY_OTP_SENDER = "otp_sender"
    private const val KEY_OTP_TIME = "otp_time"
    private const val OTP_TTL_MS = 3 * 60 * 1000L // 3 phút

    private val listeners = CopyOnWriteArraySet<(OtpEntry?) -> Unit>()

    private val otpKeywords = listOf(
        "otp", "mã xác thực", "mã xác nhận", "xác minh", "verification",
        "code", "ngân hàng", "bank", "vietcombank", "techcombank", "mbbank",
        "bidv", "agribank", "vpbank", "tpbank", "acb", "sacombank"
    )

    fun extractOtpFromMessage(sender: String, body: String): String? {
        val lower = body.lowercase()
        val hasKeyword = otpKeywords.any { lower.contains(it) }
        val match = Regex("(?<!\\d)\\d{4,8}(?!\\d)").find(body) ?: return null
        val code = match.value
        // Tránh nhận nhầm năm 4 chữ số nếu không có từ khóa OTP/ngân hàng
        if (!hasKeyword && code.length == 4 && (code.startsWith("19") || code.startsWith("20"))) {
            return null
        }
        return code
    }

    fun saveOtp(context: Context, code: String, sender: String) {
        val now = System.currentTimeMillis()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_OTP_CODE, code)
            .putString(KEY_OTP_SENDER, sender)
            .putLong(KEY_OTP_TIME, now)
            .apply()
        val entry = OtpEntry(code, sender, now)
        listeners.forEach { it(entry) }
    }

    fun getActiveOtp(context: Context): OtpEntry? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val code = prefs.getString(KEY_OTP_CODE, null) ?: return null
        val time = prefs.getLong(KEY_OTP_TIME, 0L)
        if (System.currentTimeMillis() - time > OTP_TTL_MS) {
            clearOtp(context)
            return null
        }
        val sender = prefs.getString(KEY_OTP_SENDER, "") ?: ""
        return OtpEntry(code, sender, time)
    }

    fun clearOtp(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_OTP_CODE)
            .remove(KEY_OTP_SENDER)
            .remove(KEY_OTP_TIME)
            .apply()
        listeners.forEach { it(null) }
    }

    fun addListener(listener: (OtpEntry?) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (OtpEntry?) -> Unit) {
        listeners.remove(listener)
    }
}

class OtpSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val fullBody = messages.joinToString(separator = "") { it.messageBody.orEmpty() }
        val sender = messages.firstOrNull()?.originatingAddress.orEmpty()
        val otp = OtpSmsStore.extractOtpFromMessage(sender, fullBody) ?: return
        OtpSmsStore.saveOtp(context.applicationContext, otp, sender)
    }
}
