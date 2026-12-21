package com.rin.videomaker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlin.math.sin
import kotlin.random.Random

class Theme(val name: String, val bg: Int, val panel: Int, val accent: Int, val text: Int, val texture: Int) {
    val dim get() = Color.argb(160, Color.red(text), Color.green(text), Color.blue(text))
    val line get() = Color.argb(70, Color.red(accent), Color.green(accent), Color.blue(accent))

    companion object {
        private fun t(n: String, bg: String, panel: String, accent: String, texture: Int) =
            Theme(n, Color.parseColor(bg), Color.parseColor(panel), Color.parseColor(accent), Color.parseColor("#ECEAE6"), texture)

        val ALL by lazy {
            listOf(
                t("Карбон", "#101113", "#1B1D21", "#E0483E", 0),
                t("Чёрная кожа", "#14100E", "#221B17", "#C9A15A", 1),
                t("Воронёная сталь", "#12151A", "#1E232B", "#6FA8DC", 2),
                t("Графитовый лён", "#151515", "#222222", "#D0D0D0", 3),
                t("Антрацит", "#171819", "#242628", "#F0A030", 4),
                t("Морёный дуб", "#17100B", "#261B12", "#D9924A", 5),
                t("Обсидиановые соты", "#0E0F12", "#1A1C22", "#E8C547", 6),
                t("Перфорация", "#111214", "#1D1F23", "#4FD1C5", 7),
                t("Косая нить", "#0F1214", "#1B2024", "#8BC34A", 8),
                t("Чёрный мрамор", "#0C0C0E", "#19191D", "#D4AF37", 9),
                t("Синий чертёж", "#0C1220", "#152036", "#4C9AFF", 10),
                t("Кольчуга", "#121316", "#1F2126", "#B0BEC5", 11),
                t("Драконья чешуя", "#0D1412", "#17231F", "#2ECC8F", 12),
                t("Ночной прилив", "#0A121A", "#121F2C", "#35C3E8", 13),
                t("Вулканический пепел", "#171212", "#261D1D", "#FF6A3D", 14),
                t("Алмазная грань", "#110F18", "#1D1A2A", "#A78BFA", 15),
                t("Бордовый кирпич", "#170D0E", "#27171A", "#E05A6D", 16),
                t("Изумрудное сукно", "#0B140F", "#14241B", "#E3C16F", 17),
                t("Пурпурный бархат", "#140C16", "#231528", "#E879C9", 18),
                t("Звёздная ночь", "#090B14", "#141829", "#FFD166", 19)
            )
        }
    }

    /** Seamless-looking tile used as the window background. */
    fun tile(density: Float): Bitmap {
        val n = 192
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = Random(texture * 97 + 5)
        fun light(a: Int) { p.color = Color.argb(a, 255, 255, 255) }
        fun dark(a: Int) { p.color = Color.argb(a, 0, 0, 0) }
        fun speckle(count: Int) = repeat(count) {
            if (r.nextBoolean()) light(r.nextInt(14) + 3) else dark(r.nextInt(50) + 10)
            val x = r.nextInt(n).toFloat(); val y = r.nextInt(n).toFloat()
            c.drawRect(x, y, x + 2, y + 2, p)
        }
        p.strokeWidth = 2f
        when (texture) {
            0 -> for (y in 0 until n step 12) for (x in 0 until n step 12) {
                if ((x / 12 + y / 12) % 2 == 0) { light(14); c.drawRect(x.toFloat(), y.toFloat(), x + 12f, y + 6f, p); dark(60); c.drawRect(x.toFloat(), y + 6f, x + 12f, y + 12f, p) }
                else { light(8); c.drawRect(x.toFloat(), y.toFloat(), x + 6f, y + 12f, p); dark(70); c.drawRect(x + 6f, y.toFloat(), x + 12f, y + 12f, p) }
            }
            1 -> repeat(900) {
                val x = r.nextInt(n).toFloat(); val y = r.nextInt(n).toFloat(); val s = r.nextInt(7) + 3f
                dark(45); c.drawCircle(x + 1, y + 1, s, p); light(6); c.drawCircle(x, y, s * 0.8f, p)
            }
            2 -> for (y in 0 until n) { if (r.nextBoolean()) light(r.nextInt(18)) else dark(r.nextInt(60)); c.drawRect(0f, y.toFloat(), n.toFloat(), y + 1f, p) }
            3 -> { for (i in 0 until n step 4) { light(r.nextInt(12) + 2); c.drawRect(0f, i.toFloat(), n.toFloat(), i + 1f, p); light(r.nextInt(12) + 2); c.drawRect(i.toFloat(), 0f, i + 1f, n.toFloat(), p) }; speckle(500) }
            4 -> speckle(3000)
            5 -> for (x in 0 until n step 2) {
                if (r.nextInt(3) == 0) light(r.nextInt(16)) else dark(r.nextInt(55))
                val path = Path(); path.moveTo(x.toFloat(), 0f)
                for (y in 0..n step 8) path.lineTo(x + 5f * sin(y * 6.2832f / n * 2 + x * 0.05f), y.toFloat())
                p.style = Paint.Style.STROKE; c.drawPath(path, p); p.style = Paint.Style.FILL
            }
            6, 7 -> {
                var row = 0
                var y = 0f
                while (y <= n) {
                    var x = if (row % 2 == 0) 0f else 12f
                    while (x <= n) {
                        if (texture == 6) {
                            val path = Path()
                            for (k in 0..5) { val a = k * 1.0472f + 0.5236f; val px = x + 12 * kotlin.math.cos(a); val py = y + 12 * sin(a); if (k == 0) path.moveTo(px, py) else path.lineTo(px, py) }
                            path.close(); p.style = Paint.Style.STROKE; light(18); c.drawPath(path, p); p.style = Paint.Style.FILL
                        } else { dark(140); c.drawCircle(x, y, 5f, p); light(14); c.drawCircle(x, y + 2, 3f, p); dark(140); c.drawCircle(x, y, 3.5f, p) }
                        x += 24f
                    }
                    y += if (texture == 6) 19.2f else 16f; row++
                }
            }
            8 -> for (i in -n until n step 12) { light(14); c.drawLine(i.toFloat(), 0f, i + n.toFloat(), n.toFloat(), p); dark(60); c.drawLine(i + 3f, 0f, i + n + 3f, n.toFloat(), p) }
            9 -> { p.style = Paint.Style.STROKE; repeat(16) {
                val path = Path(); var x = r.nextInt(n).toFloat(); var y = r.nextInt(n).toFloat(); path.moveTo(x, y)
                repeat(14) { x += r.nextInt(31) - 10; y += r.nextInt(31) - 15; path.lineTo(x, y) }
                p.strokeWidth = r.nextInt(3) * 0.6f + 0.6f; light(r.nextInt(30) + 8); c.drawPath(path, p)
            }; p.style = Paint.Style.FILL; speckle(600) }
            10 -> for (i in 0 until n step 24) { light(if (i % 96 == 0) 34 else 16); c.drawRect(0f, i.toFloat(), n.toFloat(), i + 1f, p); c.drawRect(i.toFloat(), 0f, i + 1f, n.toFloat(), p) }
            11 -> { p.style = Paint.Style.STROKE; for (y in 0..n step 16) for (x in 0..n step 16) { light(22); c.drawCircle(x + (y / 16 % 2) * 8f, y.toFloat(), 8f, p) }; p.style = Paint.Style.FILL }
            12 -> for (row in 0..n / 12) for (col in 0..n / 24) { val x = col * 24f + (row % 2) * 12f; val y = row * 12f; dark(90); c.drawCircle(x, y, 13f, p); p.color = panel; c.drawCircle(x, y - 2, 11f, p) }
            13 -> for (y in 0 until n step 16) { p.style = Paint.Style.STROKE; light(20); val path = Path(); path.moveTo(0f, y.toFloat()); for (x in 0..n step 6) path.lineTo(x.toFloat(), y + 5f * sin(x * 6.2832f / 48)); c.drawPath(path, p); p.style = Paint.Style.FILL }
            14 -> { repeat(120) { val x = r.nextInt(n).toFloat(); val y = r.nextInt(n).toFloat(); dark(30); c.drawCircle(x, y, r.nextInt(14) + 4f, p) }; speckle(2200) }
            15 -> for (y in 0 until n step 24) for (x in 0 until n step 24) {
                val path = Path(); path.moveTo(x + 12f, y.toFloat()); path.lineTo(x + 24f, y + 12f); path.lineTo(x + 12f, y + 24f); path.lineTo(x.toFloat(), y + 12f); path.close()
                light(9); c.drawPath(path, p); dark(70); c.drawLine(x + 12f, y + 24f, x + 24f, y + 12f, p)
            }
            16 -> for (row in 0 until 12) for (col in -1..4) { val x = col * 48f + (row % 2) * 24f; val y = row * 16f; light(r.nextInt(12) + 4); c.drawRect(x + 2, y + 2, x + 46, y + 14, p) }
            17 -> { for (y in 0 until n step 8) for (x in 0 until n step 8) { light(if ((x + y) % 16 == 0) 14 else 4); c.drawCircle(x + 4f, y + 4f, 3f, p) }; speckle(900) }
            18 -> { for (x in 0 until n) { p.color = Color.argb((18 + 18 * sin(x * 6.2832f / 64)).toInt(), 255, 180, 240); c.drawRect(x.toFloat(), 0f, x + 1f, n.toFloat(), p) }; speckle(1400) }
            else -> repeat(160) { light(r.nextInt(120) + 20); c.drawCircle(r.nextInt(n).toFloat(), r.nextInt(n).toFloat(), if (r.nextInt(12) == 0) 2f else 1f, p) }
        }
        return bmp
    }
}

object Fonts {
    // file name in assets/fonts (without .ttf) and the name shown to the user
    val ALL = listOf(
        "montserrat" to "Монтсеррат", "rubik" to "Рубик", "nunito" to "Нунито", "exo2" to "Экзо",
        "oswald" to "Освальд", "russoone" to "Руссо", "jura" to "Юра", "playfairdisplay" to "Плейфэр",
        "merriweather" to "Мерриуэзер", "ptserif" to "ПТ Сериф", "cormorantgaramond" to "Корморант",
        "philosopher" to "Философ", "comfortaa" to "Комфортаа", "lobster" to "Лобстер", "pacifico" to "Пацифико",
        "caveat" to "Кавеат", "marckscript" to "Марк Скрипт", "badscript" to "Бэд Скрипт", "neucha" to "Нёуча",
        "amaticsc" to "Аматика", "ruslandisplay" to "Руслан", "poiretone" to "Пуаре"
    )
    private val cache = HashMap<Int, Typeface>()

    @Synchronized
    fun get(c: Context, index: Int): Typeface = cache.getOrPut(index) {
        try {
            // variable fonts default to their thinnest weight, so ask for a readable one
            Typeface.Builder(c.assets, "fonts/${ALL[index].first}.ttf").setFontVariationSettings("'wght' 500").build() ?: Typeface.DEFAULT
        } catch (e: Exception) { Typeface.DEFAULT }
    }
}
