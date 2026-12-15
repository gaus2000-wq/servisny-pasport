package ru.pavel.servispasport

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WorkCategory(val title: String) {
    OIL_FILTERS("Масло и фильтры"),
    ENGINE("Двигатель / ГРМ"),
    CHASSIS("Ходовая / приводы"),
    BRAKES("Тормоза"),
    ELECTRICS("Электрика / климат"),
    WHEELS("Шины / колёса"),
    OTHER("Другое")
}

data class CarProfile(
    val id: Long,
    val model: String,          // Марка и модель (например, Mitsubishi L200)
    val vin: String,            // VIN-номер
    val purchaseDate: String,   // Дата покупки
    val purchaseMileage: Int    // Пробег при покупке (км)
)

data class ServiceRecord(
    val id: Long,
    val carId: Long,
    val createdDate: String,    // Автоматическая системная дата (неизменяемая)
    val mileage: Int,           // Пробег на момент работ (км)
    val category: WorkCategory = WorkCategory.OTHER,
    val description: String,    // Описание выполненных работ
    val partNumber: String = "",// Артикул запчасти (по желанию)
    val cost: Int = 0,          // Стоимость (по желанию)
    val isSelfService: Boolean = true, // true = Сам, false = Автосервис
    val serviceName: String = ""       // Название СТО (если не сам)
)

data class PasportData(
    val darkTheme: Boolean = false,
    val selectedCarId: Long? = null,
    val cars: List<CarProfile> = emptyList(),
    val records: List<ServiceRecord> = emptyList()
)

object PasportDate {
    private val fmt = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())

    fun systemToday(): String = fmt.format(Date())
}
