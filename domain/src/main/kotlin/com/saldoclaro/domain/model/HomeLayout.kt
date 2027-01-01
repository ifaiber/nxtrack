package com.saldoclaro.domain.model

enum class HomeSection(val label: String) {
    BALANCE("Saldo total"),
    ACCOUNTS("Cuentas"),
    CASH_FLOW("Flujo del mes"),
    CATEGORIES("Distribución por categoría"),
    BUDGETS("Presupuestos")
}

data class HomeLayout(
    val order: List<HomeSection> = HomeSection.entries,
    val hidden: Set<HomeSection> = emptySet(),
) {
    val visible: List<HomeSection> get() = order.filterNot(hidden::contains)

    companion object {
        fun fromStored(order: String?, hidden: String?): HomeLayout {
            val savedOrder = order.orEmpty().split(',').mapNotNull(::section).distinct()
            val savedHidden = hidden.orEmpty().split(',').mapNotNull(::section).toSet()
            return HomeLayout(savedOrder + HomeSection.entries.filterNot(savedOrder::contains), savedHidden)
        }

        private fun section(name: String): HomeSection? = HomeSection.entries.find { it.name == name }
    }
}
