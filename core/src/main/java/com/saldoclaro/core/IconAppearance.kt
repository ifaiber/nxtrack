package com.saldoclaro.core

enum class CategoryIcon(val label: String) {
    GENERAL("General"), FOOD("Comida"), HOME("Hogar"), SHOPPING("Compras"),
    TRANSPORT("Transporte"), HEALTH("Salud"), LEISURE("Ocio"), MONEY("Dinero"),
    BANK("Banco"), CASH("Efectivo"), CARD("Tarjeta"), SAVINGS("Ahorros")
}

enum class IconColor(val label: String) {
    TEAL("Turquesa"), BLUE("Azul"), VIOLET("Violeta"), GREEN("Verde"),
    ROSE("Rosa"), CORAL("Coral"), AMBER("Ámbar"), SLATE("Pizarra")
}

val AccountType.defaultIcon: CategoryIcon
    get() = when (this) {
        AccountType.BANK -> CategoryIcon.BANK
        AccountType.CASH -> CategoryIcon.CASH
        AccountType.CREDIT -> CategoryIcon.CARD
        AccountType.SAVINGS -> CategoryIcon.SAVINGS
    }
