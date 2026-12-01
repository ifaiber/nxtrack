package com.saldoclaro.core

enum class CategoryIcon(val label: String) {
    GENERAL("General"), FOOD("Comida"), HOME("Hogar"), SHOPPING("Compras"),
    TRANSPORT("Transporte"), HEALTH("Salud"), LEISURE("Ocio"), MONEY("Dinero"),
    BANK("Banco"), CASH("Efectivo"), CARD("Tarjeta"), SAVINGS("Ahorros"),
    WALLET("Billetera"), INSURANCE("Seguro"), INVESTMENT("Inversión"), EMERGENCY("Emergencia"),
    RESTAURANT("Restaurante"), COFFEE("Café"), GROCERIES("Mercado"), UTILITIES("Servicios"),
    PHARMACY("Farmacia"), EDUCATION("Educación"), SUBSCRIPTION("Suscripción"), PHONE("Telefonía"),
    CAR("Carro"), PUBLIC_TRANSIT("Transporte público"), FUEL("Combustible"), TRAVEL("Viajes"),
    MAINTENANCE("Mantenimiento"), WORK("Trabajo"), FAMILY("Familia"), GIFTS("Regalos")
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
