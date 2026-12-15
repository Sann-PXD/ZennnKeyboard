package com.zenn.keyboard

import android.graphics.Paint
import java.util.Locale

private const val VARIATION_SELECTOR = "\uFE0F"
private const val REGIONAL_INDICATOR_A = 0x1F1E6
private const val HOME_COUNTRY = "ID"
private val INDONESIAN = Locale("id", "ID")

enum class EmojiCategory(val icon: String, val title: String) {
    RECENT("🕘", "Terbaru"),
    FACES("😀", "Wajah"),
    PEOPLE("👋", "Orang & tangan"),
    NATURE("🐶", "Hewan & alam"),
    FOOD("🍔", "Makanan"),
    ACTIVITY("⚽", "Aktivitas"),
    TRAVEL("🚗", "Perjalanan"),
    OBJECTS("💡", "Objek"),
    SYMBOLS("\u2764\uFE0F", "Simbol"),
    FLAGS("🏁", "Bendera"),
}

// Satu kelompok emoji dengan judul, supaya mudah dicari saat menggulir
class EmojiSection(val title: String, val emojis: List<String>)

// Isi satu kelompok: daftar emoji (dipisah spasi) dan/atau kode unicode.
// Yang ditampilkan hanya emoji yang bisa digambar font HP (dicek lewat Paint.hasGlyph).
private class Spec(
    val title: String,
    val text: String = "",
    val ranges: List<IntRange> = emptyList(),
    val singles: List<Int> = emptyList(),
)

private val SPECS = mapOf(
    EmojiCategory.FACES to listOf(
        Spec("Senyum & tawa", "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 🫠 😉 😊 😇"),
        Spec("Cinta & suka", "🥰 😍 🤩 😘 😗 ☺️ 😚 😙 🥲 😋"),
        Spec("Iseng & lidah", "😛 😜 🤪 😝 🤑 🤗 🤭 🫢 🫣 🤫 🤔 🫡 🤐 🤨"),
        Spec("Datar & ragu", "😐 😑 😶 🫥 😏 😒 🙄 😬 🤥 😌 😔 🫨"),
        Spec("Lelah & sakit", "😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 🤯 🥱"),
        Spec("Gaya", "🤠 🥳 🥸 😎 🤓 🧐"),
        Spec("Sedih & khawatir", "😕 🫤 😟 🙁 ☹️ 😮 😯 😲 😳 🥺 🥹 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫"),
        Spec("Marah & seram", "😤 😡 😠 🤬 😈 👿 💀 ☠️ 💩 🤡 👹 👺 👻 👽 👾 🤖"),
        Spec("Kucing & monyet", "😺 😸 😹 😻 😼 😽 🙀 😿 😾 🙈 🙉 🙊"),
    ),
    EmojiCategory.PEOPLE to listOf(
        Spec(
            "Tangan",
            "👋 🤚 🖐️ ✋ 🖖 🫱 🫲 🫳 🫴 👌 🤌 🤏 ✌️ 🤞 🫰 🤟 🤘 🤙 👈 👉 👆 🖕 👇 ☝️ 🫵 " +
                "👍 👎 ✊ 👊 🤛 🤜 👏 🙌 🫶 👐 🤲 🤝 🙏 ✍️ 💅 🤳 💪",
        ),
        Spec("Gestur", "🙅 🙆 💁 🙋 🧏 🙇 🤦 🤷 🙎 🙍 💇 💆"),
        Spec("Orang", ranges = listOf(0x1F466..0x1F478, 0x1F47C..0x1F47C, 0x1F9D1..0x1F9DF)),
        Spec("Tubuh", "👀 👁️ 👂 🦻 👃 👄 👅 🦷 🦴 🧠 🫀 🫁"),
    ),
    EmojiCategory.NATURE to listOf(
        Spec("Hewan", ranges = listOf(0x1F400..0x1F43E, 0x1F980..0x1F9AE, 0x1FAB0..0x1FABA)),
        Spec("Tumbuhan", ranges = listOf(0x1F330..0x1F344)),
        Spec(
            "Langit & cuaca",
            ranges = listOf(0x1F300..0x1F320),
            singles = listOf(0x2600, 0x2601, 0x2614, 0x26C4, 0x26A1, 0x2744, 0x2B50, 0x2728),
        ),
    ),
    EmojiCategory.FOOD to listOf(
        Spec(
            "Buah & sayur",
            "🍎 🍏 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🫐 🍈 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🥬 🥒 🌶️ 🫑 🌽 🥕 🫒 🧄 🧅 🥔 🍠",
        ),
        Spec(
            "Makanan",
            "🍞 🥐 🥖 🫓 🥨 🥯 🥞 🧇 🧀 🍖 🍗 🥩 🥓 🍔 🍟 🍕 🌭 🥪 🌮 🌯 🫔 🥙 🧆 🥚 🍳 🥘 🍲 🫕 🥣 🥗 🍿 🧈 🧂 🥫 " +
                "🍱 🍘 🍙 🍚 🍛 🍜 🍝 🍢 🍣 🍤 🍥 🥮 🍡 🥟 🥠 🥡",
        ),
        Spec("Manis & camilan", "🍦 🍧 🍨 🍩 🍪 🎂 🍰 🧁 🥧 🍫 🍬 🍭 🍮 🍯"),
        Spec("Minuman", "🍼 🥛 ☕ 🫖 🍵 🍶 🍾 🍷 🍸 🍹 🍺 🍻 🥂 🥃 🧃 🥤 🧋 🧊 🥢 🍽️ 🍴 🥄"),
    ),
    EmojiCategory.ACTIVITY to listOf(
        Spec("Perayaan", ranges = listOf(0x1F380..0x1F393)),
        Spec("Hiburan & musik", ranges = listOf(0x1F3A0..0x1F3BC)),
        Spec(
            "Olahraga & game",
            ranges = listOf(
                0x1F3BD..0x1F3CA, 0x1F3CF..0x1F3D3, 0x1F93C..0x1F93E, 0x1F945..0x1F945,
                0x1F947..0x1F94F, 0x1FA80..0x1FA86,
            ),
            singles = listOf(0x26BD, 0x26BE, 0x26F3, 0x265F),
        ),
    ),
    EmojiCategory.TRAVEL to listOf(
        Spec(
            "Kendaraan",
            ranges = listOf(0x1F680..0x1F6C5, 0x1F6D5..0x1F6D7, 0x1F6F4..0x1F6FC),
            singles = listOf(0x2708, 0x26F5, 0x26FD, 0x2693),
        ),
        Spec(
            "Tempat & bangunan",
            ranges = listOf(0x1F3E0..0x1F3F0, 0x1F5FB..0x1F5FF),
            singles = listOf(0x26EA, 0x26FA),
        ),
    ),
    EmojiCategory.OBJECTS to listOf(
        Spec("Pakaian & aksesori", ranges = listOf(0x1F451..0x1F465, 0x1F9E2..0x1F9E6)),
        Spec(
            "Gawai & uang",
            ranges = listOf(0x1F4B0..0x1F4FC),
            singles = listOf(0x231A, 0x231B, 0x260E),
        ),
        Spec(
            "Alat & benda",
            ranges = listOf(
                0x1F4A1..0x1F4A1, 0x1F4AC..0x1F4AE, 0x1F488..0x1F492, 0x1F50B..0x1F517,
                0x1F9E7..0x1F9FF, 0x1FA70..0x1FA7C, 0x1FA90..0x1FAAC,
            ),
            singles = listOf(0x2709, 0x270F, 0x2702, 0x2699),
        ),
        Spec("Jam", ranges = listOf(0x1F550..0x1F567)),
    ),
    EmojiCategory.SYMBOLS to listOf(
        Spec("Hati", "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❤️‍🔥 ❤️‍🩹 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟"),
        Spec("Tanda", "✅ ❌ ❎ ✔️ ✖️ ➕ ➖ ➗ ❗ ❓ ❕ ❔ ‼️ ⁉️ ⚠️ 🚫 ⭕ 💯 💢 ♻️ ©️ ®️ ™️"),
        Spec("Panah", "➡️ ⬅️ ⬆️ ⬇️ ↔️ ↕️ ↗️ ↘️ ↙️ ↖️ 🔃 🔄 🔁 🔀 ▶️ ◀️ 🔼 🔽 ⏩ ⏪"),
        Spec("Warna & bentuk", "🔴 🟠 🟡 🟢 🔵 🟣 🟤 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 🟫 ⬛ ⬜ 🔶 🔷 🔸 🔹 🔺 🔻 💠"),
        Spec("Lainnya", "♠️ ♣️ ♥️ ♦️ 💤 💥 💫 💦 💨 ✨ ⭐ 🌟 ⚡ 🔥"),
    ),
)

private val FLAG_EXTRAS = listOf(0x1F3C1, 0x1F6A9, 0x1F38C, 0x1F3F4)

object EmojiCatalog {
    private val paint = Paint()
    private val cache = mutableMapOf<EmojiCategory, List<EmojiSection>>()

    // Hasil disimpan di cache, jadi pemeriksaan font hanya terjadi sekali per kategori
    fun sections(category: EmojiCategory): List<EmojiSection> =
        cache.getOrPut(category) { build(category) }

    private fun build(category: EmojiCategory): List<EmojiSection> {
        if (category == EmojiCategory.FLAGS) return flags()
        val specs = SPECS[category] ?: return emptyList()
        // Emoji yang sama tidak ditampilkan dua kali dalam satu kategori
        val seen = HashSet<String>()
        val out = ArrayList<EmojiSection>()
        for (spec in specs) {
            val items = ArrayList<String>()
            fun take(token: String) {
                val emoji = renderable(token) ?: return
                if (seen.add(emoji)) items.add(emoji)
            }
            spec.text.split(' ').filter { it.isNotEmpty() }.forEach { take(it) }
            for (range in spec.ranges) for (codePoint in range) take(codePointString(codePoint))
            spec.singles.forEach { take(codePointString(it)) }
            if (items.isNotEmpty()) out.add(EmojiSection(spec.title, items))
        }
        return out
    }

    // Bendera umum dulu (Indonesia paling depan), lalu semua negara urut abjad nama Indonesia
    private fun flags(): List<EmojiSection> {
        val common = ArrayList<String>()
        renderable(flagOf(HOME_COUNTRY))?.let { common.add(it) }
        for (codePoint in FLAG_EXTRAS) renderable(codePointString(codePoint))?.let { common.add(it) }

        val countries = Locale.getISOCountries()
            .filter { it != HOME_COUNTRY }
            .sortedBy { Locale("", it).getDisplayCountry(INDONESIAN) }
            .mapNotNull { renderable(flagOf(it)) }

        return listOf(EmojiSection("Umum", common), EmojiSection("Semua negara (A–Z)", countries))
            .filter { it.emojis.isNotEmpty() }
    }

    // Bendera = dua huruf regional indicator (ID -> 🇮🇩)
    private fun flagOf(country: String): String {
        val first = REGIONAL_INDICATOR_A + (country[0] - 'A')
        val second = REGIONAL_INDICATOR_A + (country[1] - 'A')
        return codePointString(first) + codePointString(second)
    }

    private fun codePointString(codePoint: Int): String = String(Character.toChars(codePoint))

    // Simbol lama satu karakter (❤ ✔ ☀) butuh variation selector supaya tampil sebagai emoji berwarna
    private fun renderable(token: String): String? {
        if (token.length == 1) {
            val styled = token + VARIATION_SELECTOR
            if (paint.hasGlyph(styled)) return styled
        }
        return if (paint.hasGlyph(token)) token else null
    }
}
