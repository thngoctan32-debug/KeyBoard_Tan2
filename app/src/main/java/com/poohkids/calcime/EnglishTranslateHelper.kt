package com.poohkids.calcime

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

object EnglishTranslateHelper {
    private val cache = ConcurrentHashMap<String, String>()

    private val zhToViExact: Map<String, String> = mapOf(
        "你好" to "Chào bạn",
        "在吗" to "Có đó không",
        "在不在" to "Có online không",
        "亲" to "Shop ơi",
        "亲亲" to "Shop ơi",
        "已修改" to "Đã sửa",
        "已修改亲亲" to "Đã sửa rồi shop ơi",
        "老板" to "Chủ shop",
        "好的" to "Ok nhé",
        "好" to "Ok",
        "行" to "Được",
        "可以" to "Được nhé",
        "不行" to "Không được",
        "没问题" to "Không vấn đề",
        "谢谢" to "Cảm ơn",
        "辛苦了" to "Vất vả rồi",
        "稍等" to "Đợi chút",
        "等一下" to "Đợi chút nhé",
        "不好意思" to "Xin lỗi nhé",
        "明白" to "Hiểu rồi",
        "知道了" to "Biết rồi",
        "多少钱" to "Bao nhiêu tiền?",
        "怎么卖" to "Bán sao?",
        "能便宜吗" to "Bớt được không?",
        "便宜点" to "Bớt chút đi",
        "包邮" to "Bao ship",
        "不包邮" to "Không bao ship",
        "运费" to "Phí ship",
        "定金" to "Tiền cọc",
        "尾款" to "Tiền còn lại",
        "付款" to "Đã thanh toán",
        "退款" to "Hoàn tiền",
        "退差价" to "Hoàn chênh lệch",
        "拼单" to "Ghép đơn",
        "拿货价" to "Giá sỉ",
        "批发价" to "Giá sỉ",
        "有货吗" to "Còn hàng không?",
        "现货" to "Hàng có sẵn",
        "断货" to "Hết hàng",
        "缺货" to "Thiếu hàng",
        "补货" to "Nhập thêm hàng",
        "断码" to "Lệch size",
        "尺码" to "Size",
        "均码" to "Freesize",
        "实拍" to "Ảnh thật",
        "细节图" to "Ảnh chi tiết",
        "发货" to "Gửi hàng",
        "什么时候发货" to "Khi nào gửi?",
        "发了吗" to "Gửi chưa?",
        "已发货" to "Đã gửi hàng",
        "漏发" to "Gửi thiếu",
        "错发" to "Gửi nhầm",
        "少发" to "Giao thiếu",
        "补发" to "Gửi bù",
        "单号" to "Mã vận đơn",
        "物流" to "Vận chuyển",
        "查物流" to "Kiểm tra đơn",
        "签收" to "Đã nhận",
        "仓库" to "Kho",
        "集运仓" to "Kho gom hàng",
        "重量" to "Cân nặng",
        "包装" to "Đóng gói",
        "破损" to "Hỏng/rách",
        "质量问题" to "Lỗi chất lượng",
        "瑕疵" to "Lỗi nhẹ",
        "退货" to "Trả hàng",
        "换货" to "Đổi hàng",
        "验货" to "Kiểm hàng"
    )

    private val vietnameseSpecificChars =
        "ăắằẳẵặâấầẩẫậđêếềểễệôốồổỗộơớờởỡợưứừửữựáàảãạéèẻẽẹíìỉĩịóòỏõọúùủũụýỳỷỹỵ"

    private val zhToViTranslator: Translator by lazy {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.CHINESE)
            .setTargetLanguage(TranslateLanguage.VIETNAMESE)
            .build()
        Translation.getClient(options)
    }

    private val viToEnTranslator: Translator by lazy {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.VIETNAMESE)
            .setTargetLanguage(TranslateLanguage.ENGLISH)
            .build()
        Translation.getClient(options)
    }

    @Volatile
    private var zhViReady = false

    @Volatile
    private var viEnReady = false

    private fun containsChinese(text: String): Boolean {
        return text.any { ch ->
            val code = ch.code
            (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF)
        }
    }

    private fun containsVietnameseDiacritics(text: String): Boolean {
        val lower = text.lowercase()
        return lower.any { it in vietnameseSpecificChars }
    }

    private suspend fun ensureReady(
        translator: Translator,
        alreadyReady: Boolean,
        onReady: () -> Unit
    ): Boolean {
        if (alreadyReady) return true
        return try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            onReady()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun shortenVietnamese(raw: String): String {
        return raw
            .replace(Regex("\\[[^\\]]*\\]"), "")
            .replace("Thân mến", "Shop ơi")
            .replace("Ông chủ", "Chủ shop")
            .replace("Bao thư", "Bao ship")
            .replace("Đơn hàng vận chuyển", "Mã vận đơn")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    suspend fun translateDynamic(selectedRaw: String?): String? {
        val text = selectedRaw?.trim().orEmpty()
        if (text.isEmpty()) return null

        if (containsChinese(text)) {
            val key = "ZH_VI:$text"
            cache[key]?.let { return it }
            val compact = text.replace(Regex("\\s+"), "")
            zhToViExact[compact]?.let { exact ->
                cache[key] = exact
                return exact
            }
            if (!ensureReady(zhToViTranslator, zhViReady) { zhViReady = true }) return null
            val out = try {
                shortenVietnamese(zhToViTranslator.translate(text).await())
            } catch (_: Exception) {
                null
            }
            if (!out.isNullOrBlank()) {
                cache[key] = out
                return out
            }
            return null
        }

        if (containsVietnameseDiacritics(text)) {
            val key = "VI_EN:$text"
            cache[key]?.let { return it }
            if (!ensureReady(viToEnTranslator, viEnReady) { viEnReady = true }) return null
            val out = try {
                viToEnTranslator.translate(text).await().trim()
            } catch (_: Exception) {
                null
            }
            if (!out.isNullOrBlank()) {
                cache[key] = out
                return out
            }
            return null
        }

        return null
    }

    fun close() {
        try {
            zhToViTranslator.close()
            viToEnTranslator.close()
        } catch (_: Exception) {
        }
    }
}
