package com.saldoclaro.core

import androidx.room.TypeConverter
import java.io.Serializable
import java.util.Locale

sealed interface IconGlyph : Serializable {
    val name: String

    companion object {
        fun parse(value: String): IconGlyph? =
            CategoryIcon.entries.find { it.name == value } ?: EmojiIcon.parse(value)
    }
}

enum class CategoryIcon(val label: String) : IconGlyph {
    GENERAL("General"), FOOD("Comida"), HOME("Hogar"), SHOPPING("Compras"),
    TRANSPORT("Transporte"), HEALTH("Salud"), LEISURE("Ocio"), MONEY("Dinero"),
    BANK("Banco"), CASH("Efectivo"), CARD("Tarjeta"), SAVINGS("Ahorros"),
    WALLET("Billetera"), INSURANCE("Seguro"), INVESTMENT("Inversión"), EMERGENCY("Emergencia"),
    RESTAURANT("Restaurante"), COFFEE("Café"), GROCERIES("Mercado"), UTILITIES("Servicios"),
    PHARMACY("Farmacia"), EDUCATION("Educación"), SUBSCRIPTION("Suscripción"), PHONE("Telefonía"),
    CAR("Carro"), PUBLIC_TRANSIT("Transporte público"), FUEL("Combustible"), TRAVEL("Viajes"),
    MAINTENANCE("Mantenimiento"), WORK("Trabajo"), FAMILY("Familia"), GIFTS("Regalos")
}

@ConsistentCopyVisibility
data class EmojiIcon private constructor(val glyph: String) : IconGlyph {
    override val name: String get() = glyph

    companion object {
        // One pictographic symbol with optional emoji presentation. Avoid text, controls and arbitrary sequences.
        private val pictograph = Regex(
            "[\\x{1F300}-\\x{1F321}\\x{1F324}-\\x{1F6FF}\\x{1F7E0}-\\x{1F7EB}\\x{1F900}-\\x{1FAFF}" +
                "\\x{2600}-\\x{26FF}\\x{2700}-\\x{27BF}\\x{231A}\\x{231B}\\x{2328}\\x{1F17F}\\x{23F0}\\x{2B50}]\\uFE0F?"
        )

        fun parse(value: String): EmojiIcon? =
            value.trim().takeIf(pictograph::matches)?.let {
                val base = it.removeSuffix("\uFE0F")
                EmojiIcon(if (base.length == 1 || base == "🅿") base + "\uFE0F" else base)
            }
    }
}

sealed interface IconBackground : Serializable {
    val name: String
    val rgb: Int

    companion object {
        fun parse(value: String): IconBackground? =
            IconColor.entries.find { it.name == value } ?: HexIconColor.parse(value)
    }
}

enum class IconColor(val label: String, override val rgb: Int) : IconBackground {
    TEAL("Turquesa", 0x00796D), BLUE("Azul", 0x3461BB), VIOLET("Violeta", 0x7151BD),
    GREEN("Verde", 0x327445), ROSE("Rosa", 0xAA3773), CORAL("Coral", 0xB04436),
    AMBER("Ámbar", 0x926007), SLATE("Pizarra", 0x546579),
}

@ConsistentCopyVisibility
data class HexIconColor private constructor(val hex: String) : IconBackground {
    override val name: String get() = hex
    override val rgb: Int get() = hex.substring(1).toInt(radix = 16)

    companion object {
        private val format = Regex("#[0-9A-Fa-f]{6}")

        fun parse(value: String): HexIconColor? =
            value.trim().takeIf(format::matches)?.let { HexIconColor(it.uppercase(Locale.ROOT)) }
    }
}

data class IconSuggestion(val icon: IconGlyph, val background: HexIconColor)

internal class IconAppearanceConverters {
    @TypeConverter fun glyphFromText(value: String?): IconGlyph? =
        value?.let { IconGlyph.parse(it) ?: CategoryIcon.GENERAL }

    @TypeConverter fun glyphToText(value: IconGlyph?): String? = value?.name

    @TypeConverter fun backgroundFromText(value: String?): IconBackground? =
        value?.let(IconBackground::parse)

    @TypeConverter fun backgroundToText(value: IconBackground?): String? = value?.name
}

val AccountType.defaultIcon: CategoryIcon
    get() = when (this) {
        AccountType.BANK -> CategoryIcon.BANK
        AccountType.CASH -> CategoryIcon.CASH
        AccountType.CREDIT -> CategoryIcon.CARD
        AccountType.SAVINGS -> CategoryIcon.SAVINGS
    }
