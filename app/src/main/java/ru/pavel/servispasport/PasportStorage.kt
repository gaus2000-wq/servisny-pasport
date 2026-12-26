package ru.pavel.servispasport

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object PasportStorage {
    private const val FILE_NAME = "servisny_pasport_db.json"

    fun load(context: Context): PasportData {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) {
            val initial = createInitialData()
            save(context, initial)
            return initial
        }
        return try {
            fromJson(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            createInitialData()
        }
    }

    fun save(context: Context, data: PasportData) {
        val file = File(context.filesDir, FILE_NAME)
        file.writeText(toJson(data), Charsets.UTF_8)
    }

    fun toJson(data: PasportData): String {
        val root = JSONObject()
        root.put("darkTheme", data.darkTheme)
        if (data.selectedCarId != null) root.put("selectedCarId", data.selectedCarId)

        val carsArr = JSONArray()
        data.cars.forEach { c ->
            val o = JSONObject()
            o.put("id", c.id)
            o.put("model", c.model)
            o.put("vin", c.vin)
            o.put("purchaseDate", c.purchaseDate)
            o.put("purchaseMileage", c.purchaseMileage)
			o.put("plateNumber", c.plateNumber)
            carsArr.put(o)
        }
        root.put("cars", carsArr)

        val recArr = JSONArray()
        data.records.forEach { r ->
            val o = JSONObject()
            o.put("id", r.id)
            o.put("carId", r.carId)
            o.put("createdDate", r.createdDate)
            o.put("mileage", r.mileage)
            o.put("category", r.category.name)
            o.put("description", r.description)
            o.put("partNumber", r.partNumber)
            o.put("cost", r.cost)
            o.put("isSelfService", r.isSelfService)
            o.put("serviceName", r.serviceName)
            recArr.put(o)
        }
        root.put("records", recArr)
        return root.toString(2)
    }
	fun fromJson(raw: String): PasportData {
        val root = JSONObject(raw)
        val darkTheme = root.optBoolean("darkTheme", false)
        val selectedCarId = if (root.has("selectedCarId")) root.getLong("selectedCarId") else null

        val cars = mutableListOf<CarProfile>()
        val carsArr = root.optJSONArray("cars") ?: JSONArray()
        for (i in 0 until carsArr.length()) {
            val o = carsArr.getJSONObject(i)
            cars.add(
                CarProfile(
                    id = o.getLong("id"),
                    model = o.getString("model"),
                    vin = o.optString("vin", ""),
                    purchaseDate = o.optString("purchaseDate", ""),
                    purchaseMileage = o.optInt("purchaseMileage", 0)
                )
            )
        }

        val records = mutableListOf<ServiceRecord>()
        val recArr = root.optJSONArray("records") ?: JSONArray()
        for (i in 0 until recArr.length()) {
            val o = recArr.getJSONObject(i)
            val catName = o.optString("category", WorkCategory.OTHER.name)
            val cat = try { WorkCategory.valueOf(catName) } catch (_: Exception) { WorkCategory.OTHER }
            records.add(
                ServiceRecord(
                    id = o.getLong("id"),
                    carId = o.getLong("carId"),
                    createdDate = o.optString("createdDate", ""),
                    mileage = o.optInt("mileage", 0),
                    category = cat,
                    description = o.optString("description", ""),
                    partNumber = o.optString("partNumber", ""),
                    cost = o.optInt("cost", 0),
                    isSelfService = o.optBoolean("isSelfService", true),
                    serviceName = o.optString("serviceName", "")
                )
            )
        }
        return PasportData(darkTheme, selectedCarId ?: cars.firstOrNull()?.id, cars, records)
    }

    fun formatReadableReport(car: CarProfile, records: List<ServiceRecord>, includeCost: Boolean): String {
        val sb = StringBuilder()
        sb.appendLine("СЕРВИСНЫЙ ПАСПОРТ АВТОМОБИЛЯ")
        sb.appendLine("Автомобиль: ${car.model}")
        if (car.vin.isNotBlank()) sb.appendLine("VIN: ${car.vin}")
	    if (car.plateNumber.isNotBlank()) sb.appendLine("Госномер: ${car.plateNumber}")
        if (car.purchaseDate.isNotBlank()) sb.appendLine("Дата покупки: ${car.purchaseDate}")
        sb.appendLine("Пробег при покупке: ${car.purchaseMileage} км")
        sb.appendLine("----------------------------------------")
        records.sortedBy { it.mileage }.forEach { r ->
            val who = if (r.isSelfService) "Сам" else r.serviceName.ifBlank { "Автосервис" }
            val part = if (r.partNumber.isNotBlank()) " [арт. ${r.partNumber}]" else ""
            val price = if (includeCost && r.cost > 0) " (${r.cost} руб.)" else ""
            sb.appendLine("${r.mileage} км | ${r.createdDate} | ${r.description}$part — $who$price")
        }
        return sb.toString()
    }

    fun createInitialData(): PasportData {
        return PasportData(
            darkTheme = false,
            selectedCarId = null,
            cars = emptyList(),
            records = emptyList()
        )
    }
}
