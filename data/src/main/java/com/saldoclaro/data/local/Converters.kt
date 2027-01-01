package com.saldoclaro.data.local

import androidx.room.TypeConverter
import com.saldoclaro.domain.model.CategoryIcon
import com.saldoclaro.domain.model.IconBackground
import com.saldoclaro.domain.model.IconGlyph

internal class BudgetConverters {
    @TypeConverter fun toStorage(ids: Set<String>): String = ids.sorted().joinToString(",")
    @TypeConverter fun fromStorage(value: String): Set<String> =
        if (value.isEmpty()) emptySet() else value.split(',').toSet()
}

internal class IconAppearanceConverters {
    @TypeConverter fun glyphFromText(value: String?): IconGlyph? =
        value?.let { IconGlyph.parse(it) ?: CategoryIcon.GENERAL }

    @TypeConverter fun glyphToText(value: IconGlyph?): String? = value?.name

    @TypeConverter fun backgroundFromText(value: String?): IconBackground? =
        value?.let(IconBackground::parse)

    @TypeConverter fun backgroundToText(value: IconBackground?): String? = value?.name
}
