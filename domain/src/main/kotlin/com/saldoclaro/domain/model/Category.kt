package com.saldoclaro.domain.model

import java.util.UUID

data class Category(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: MovementType,
    val icon: IconGlyph,
    val parentId: String? = null,
    val archived: Boolean = false,
    val iconColor: IconBackground? = null,
)
