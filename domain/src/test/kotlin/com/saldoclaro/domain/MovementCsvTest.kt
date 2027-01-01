package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.MovementCsvLabels
import com.saldoclaro.domain.rules.movementsCsv
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class MovementCsvTest {
    private val day = LocalDate.of(2026, 3, 9).toEpochDay()
    private val bank = Account(id = 1, name = "Banco", type = AccountType.BANK, currency = CurrencyCode.COP, openingMinor = 0)
    private val dollars = Account(id = 2, name = "Ahorro", type = AccountType.SAVINGS, currency = CurrencyCode.USD, openingMinor = 0)
    private val categories = listOf(
        Category("food", "Comida", MovementType.EXPENSE, CategoryIcon.FOOD),
        Category("out", "Fuera", MovementType.EXPENSE, CategoryIcon.FOOD, parentId = "food"),
        Category("coffee", "Café", MovementType.EXPENSE, CategoryIcon.COFFEE, parentId = "out"),
    )
    private val labels = MovementCsvLabels(
        listOf("Fecha", "Hora", "Tipo", "Cuenta", "Moneda", "Importe", "Categoría", "Subcategoría", "Destino",
            "Importe recibido", "Moneda recibida", "Nota", "Cuotas"),
    ) { it.label }
    private val header = "Fecha;Hora;Tipo;Cuenta;Moneda;Importe;Categoría;Subcategoría;Destino;" +
        "Importe recibido;Moneda recibida;Nota;Cuotas\r\n"

    private fun expense(amount: Long = 1_000, note: String = "", id: Long = 1) =
        Movement(id = id, type = MovementType.EXPENSE, accountId = 1, amountMinor = amount, day = day, note = note)

    private fun rows(vararg movements: Movement, decimal: Char = ','): String =
        FinanceSnapshot(listOf(bank, dollars), movements.toList(), categories = categories)
            .movementsCsv(labels, decimal).substringAfter("\r\n")

    @Test
    fun emptyHistoryHasOnlyTheHeader() {
        assertEquals(header, FinanceSnapshot().movementsCsv(labels, ','))
        assertEquals(header.replace(';', ','), FinanceSnapshot().movementsCsv(labels, '.'))
    }

    @Test
    fun rowsCarryDateTimeSignedAmountAndCategoryPath() {
        val coffee = expense(amount = 5).copy(category = "food", subcategory = "coffee", minuteOfDay = 545)
        assertEquals("2026-03-09;09:05;Gasto;Banco;COP;-0,05;Comida;Fuera › Café;;;;;\r\n", rows(coffee))
        assertEquals("2026-03-09,09:05,Gasto,Banco,COP,-0.05,Comida,Fuera › Café,,,,,\r\n", rows(coffee, decimal = '.'))

        val income = expense(amount = 123_456_750).copy(type = MovementType.INCOME)
        assertEquals("2026-03-09;;Ingreso;Banco;COP;1234567,50;;;;;;;\r\n", rows(income))
    }

    @Test
    fun separatorsQuotesAndLineBreaksAreQuoted() {
        assertEquals(
            "2026-03-09;;Gasto;Banco;COP;-10,00;;;;;;\"pan; \"\"leche\"\"\nhuevos\";\r\n",
            rows(expense(note = "pan; \"leche\"\nhuevos")),
        )
        assertEquals("2026-03-09;;Gasto;Banco;COP;-10,00;;;;;;pan, leche;\r\n", rows(expense(note = "pan, leche")))
        assertEquals("2026-03-09,,Gasto,Banco,COP,-10.00,,,,,,\"pan, leche\",\r\n",
            rows(expense(note = "pan, leche"), decimal = '.'))
    }

    @Test
    fun textThatReadsAsAFormulaIsNeutralized() {
        listOf("=1+1", "+57", "-5", "@cmd", "\tx").forEach {
            assertEquals("2026-03-09;;Gasto;Banco;COP;-10,00;;;;;;'$it;\r\n", rows(expense(note = it)))
        }
        assertEquals("2026-03-09;;Gasto;Banco;COP;-10,00;;;;;;\"'\r=1\";\r\n", rows(expense(note = "\r=1")))

        val external = expense().copy(type = MovementType.TRANSFER, externalRecipient = "=HYPERLINK(\"x\")")
        assertEquals("2026-03-09;;Transferencia;Banco;COP;-10,00;;;\"'=HYPERLINK(\"\"x\"\")\";;;;\r\n", rows(external))
    }

    @Test
    fun transfersShowTheDestinationOrTheExternalRecipient() {
        val exchange = expense(amount = 400_000_00).copy(type = MovementType.TRANSFER, destinationId = 2, receivedMinor = 100_50)
        assertEquals("2026-03-09;;Transferencia;Banco;COP;-400000,00;;;Ahorro;100,50;USD;;\r\n", rows(exchange))

        val external = expense().copy(type = MovementType.TRANSFER, externalRecipient = "Ana")
        assertEquals("2026-03-09;;Transferencia;Banco;COP;-10,00;;;Ana;;;;\r\n", rows(external))
    }

    @Test
    fun installmentsHaveTheirOwnColumn() {
        assertEquals("2026-03-09;;Gasto;Banco;COP;-10,00;;;;;;;12\r\n", rows(expense().copy(installments = 12)))
    }

    @Test
    fun oldestMovementsComeFirst() {
        val notes = rows(
            expense(note = "d", id = 4).copy(day = day + 1),
            expense(note = "c", id = 3).copy(minuteOfDay = 600),
            expense(note = "b", id = 2),
            expense(note = "a", id = 1),
        ).trim().split("\r\n").map { it.split(';')[11] }

        assertEquals(listOf("a", "b", "c", "d"), notes)
    }
}
