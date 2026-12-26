package ru.pavel.servispasport

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object PasportStorage {
    private const val FILE_NAME = "servisny_pasport_db.json"
	
fun parseAnyImport(raw: String, current: PasportData): PasportData {
        val text = raw.trim()
        if (text.startsWith("{")) return fromJson(text)
        var mdl = ""; var vCode = ""; var pNum = ""; var bDate = ""; var bKm = 0
        val rows = mutableListOf<Triple<Int, String, String>>()
        for (ln in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            when {
                ln.startsWith("Автомобиль:") -> mdl = ln.substringAfter(":").trim()
                ln.startsWith("VIN:") -> vCode = ln.substringAfter(":").trim().uppercase()
                ln.startsWith("Госномер:") -> pNum = ln.substringAfter(":").trim().uppercase()
                ln.startsWith("Дата покупки:") -> bDate = ln.substringAfter(":").trim()
                ln.startsWith("Пробег при покупке:") -> bKm = ln.substringAfter(":").filter { it.isDigit() }.toIntOrNull() ?: 0
                ln.contains("|") && ln.contains("км") -> {
                    val p = ln.split("|").map { it.trim() }
                    val kmVal = p.getOrNull(0)?.filter { it.isDigit() }?.toIntOrNull() ?: 0
                    if (p.size >= 3 && kmVal > 0) rows.add(Triple(kmVal, p[1], p.drop(2).joinToString(" | ")))
                }
            }
        }
        require(mdl.isNotBlank() || rows.isNotEmpty())
        val normP = pNum.replace(" ", "")
        val match = current.cars.find {
            (vCode.isNotBlank() && it.vin.equals(vCode, true)) ||
            (vCode.isBlank() && normP.isNotBlank() && it.plateNumber.replace(" ", "").equals(normP, true)) ||
            (vCode.isBlank() && normP.isBlank() && it.model.equals(mdl, true))
        }
        val cid = match?.id ?: System.currentTimeMillis()
        val carObj = CarProfile(cid, mdl.ifBlank { match?.model ?: "Авто" }, vCode.ifBlank { match?.vin ?: "" }, bDate.ifBlank { match?.purchaseDate ?: "" }, if (bKm > 0) bKm else (match?.purchaseMileage ?: 0), pNum.ifBlank { match?.plateNumber ?: "" })
        val recs = rows.mapIndexed { idx, (km, dt, rest) ->
            val dPos = rest.lastIndexOf("—")
            val lSide = if (dPos > 0) rest.substring(0, dPos).trim() else rest
            val rSide = if (dPos > 0) rest.substring(dPos + 1).trim() else "Сам"
            val costV = Regex("""\((\d+)\s*руб\.\)""").find(rSide)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val who = rSide.replace(Regex("""\(\d+\s*руб\.\)"""), "").trim()
            val self = who.equals("Сам", true) || who.isBlank()
            val part = Regex("""\[арт\.\s*([^\]]+)\]""").find(lSide)?.groupValues?.get(1)?.trim() ?: ""
            val desc = lSide.replace(Regex("""\[арт\.\s*[^\]]+\]"""), "").trim()
            val low = desc.lowercase()
            val cat = when {
                "масл" in low || "фильтр" in low -> WorkCategory.OIL_FILTERS
                "грм" in low || "ремен" in low || "двиг" in low -> WorkCategory.ENGINE
                "тормоз" in low || "колод" in low || "диск" in low -> WorkCategory.BRAKES
                "рессор" in low || "аморт" in low || "шрус" in low || "шаров" in low || "подшип" in low -> WorkCategory.CHASSIS
                "аккум" in low || "свеч" in low || "генерат" in low || "ламп" in low -> WorkCategory.ELECTRICS
                "шин" in low || "колес" in low || "резин" in low -> WorkCategory.WHEELS
                else -> WorkCategory.OTHER
            }
            ServiceRecord(cid + idx + 1L, cid, dt, km, cat, desc, part, costV, self, if (self) "" else who)
        }
        val nextCars = if (match != null) current.cars.map { if (it.id == cid) carObj else it } else current.cars + carObj
        return current.copy(selectedCarId = cid, cars = nextCars, records = current.records.filterNot { it.carId == cid } + recs)
    }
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
