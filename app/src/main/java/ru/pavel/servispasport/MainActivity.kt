package ru.pavel.servispasport

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ServisnyPasportApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServisnyPasportApp() {
    val context = LocalContext.current
    var data by remember { mutableStateOf(PasportStorage.load(context)) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddRecord by remember { mutableStateOf(false) }
    var showGarageDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingVoice by remember { mutableStateOf<((String) -> Unit)?>(null) }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (text.isNotBlank()) pendingVoice?.invoke(text)
        }
        pendingVoice = null
    }

    val startVoice: ((String) -> Unit) -> Unit = { cb ->
        pendingVoice = cb
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            }
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Голосовой ввод недоступен", Toast.LENGTH_SHORT).show()
        }
    }

    val updateData: (PasportData) -> Unit = { newData ->
        data = newData
        PasportStorage.save(context, newData)
    }
val selectedCar = data.cars.find { it.id == data.selectedCarId } ?: data.cars.firstOrNull()
    val carRecords = remember(data.records, selectedCar?.id, searchQuery) {
        data.records.filter { r ->
            r.carId == selectedCar?.id && (
                searchQuery.isBlank() ||
                r.description.contains(searchQuery, ignoreCase = true) ||
                r.partNumber.contains(searchQuery, ignoreCase = true) ||
                r.mileage.toString().contains(searchQuery) ||
                r.category.title.contains(searchQuery, ignoreCase = true)
            )
        }.sortedByDescending { it.mileage }
    }

    val colors = if (data.darkTheme) darkColorScheme() else lightColorScheme()

    MaterialTheme(colorScheme = colors) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Сервисный паспорт", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = { showGarageDialog = true }) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = "Гараж")
                        }
                        IconButton(onClick = { showExportDialog = true }) {
                            Icon(Icons.Default.Share, contentDescription = "Паспорт и перенос")
                        }
                        IconButton(onClick = { updateData(data.copy(darkTheme = !data.darkTheme)) }) {
                            Icon(
                                imageVector = if (data.darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Тема"
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                if (selectedCar != null) {
                    FloatingActionButton(onClick = { showAddRecord = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Новая запись")
                    }
                }
            }
        ) { pad ->
            Column(modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 12.dp)) {
                if (data.cars.size > 1) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(data.cars, key = { it.id }) { car ->
                            FilterChip(
                                selected = car.id == selectedCar?.id,
                                onClick = { updateData(data.copy(selectedCarId = car.id)) },
                                label = { Text(car.model) }
                            )
                        }
                    }
                }

                selectedCar?.let { car ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(car.model, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val idInfo = listOfNotNull(
                            car.plateNumber.takeIf { it.isNotBlank() }?.let { "Госномер: $it" },
                            car.vin.takeIf { it.isNotBlank() }?.let { "VIN: $it" }
                                   ).joinToString(" • ")
                       if (idInfo.isNotBlank()) Text(idInfo, style = MaterialTheme.typography.bodySmall)
                            val maxKm = carRecords.maxOfOrNull { it.mileage } ?: car.purchaseMileage
                            Text(
                                "Покупка: ${car.purchaseDate} (${car.purchaseMileage} км) • Последний пробег: $maxKm км",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (selectedCar == null) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Добро пожаловать в Сервисный паспорт!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Добавьте свой автомобиль в гараж или загрузите сохранённую резервную копию с другого телефона.", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { showGarageDialog = true }) {
                                    Text("Добавить авто")
                                }
                                OutlinedButton(onClick = { showExportDialog = true }) {
                                    Text("Загрузить базу")
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    singleLine = true,
                    label = { Text("Поиск по работам, артикулу или пробегу") },
                    trailingIcon = {
                        IconButton(onClick = { startVoice { searchQuery = it } }) {
                            Icon(Icons.Default.Mic, contentDescription = "Голос")
                        }
                    }
                )

       LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(carRecords, key = { it.id }) { rec ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${rec.mileage} км",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(rec.createdDate, style = MaterialTheme.typography.labelMedium)
                                }
                                Text(rec.description, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                val who = if (rec.isSelfService) "Выполнено: Сам" else "СТО: ${rec.serviceName.ifBlank { "Автосервис" }}"
                                val extra = buildList {
                                    add(rec.category.title)
                                    add(who)
                                    if (rec.partNumber.isNotBlank()) add("Арт: ${rec.partNumber}")
                                    if (rec.cost > 0) add("${rec.cost} ₽")
                                }.joinToString(" • ")
                                Text(extra, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item {
                        Text(
                            text = "Разработчик: просто Паша",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        
 if (showAddRecord && selectedCar != null) {
            val fixedDate = remember { PasportDate.systemToday() }
            var mileageText by remember { mutableStateOf("") }
            var category by remember { mutableStateOf(WorkCategory.OIL_FILTERS) }
            var desc by remember { mutableStateOf("") }
            var partNum by remember { mutableStateOf("") }
            var costText by remember { mutableStateOf("") }
            var isSelf by remember { mutableStateOf(true) }
            var stoName by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = { showAddRecord = false },
                title = { Text("Новая запись • $fixedDate") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Системная дата: $fixedDate (фиксируется паспортом)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        OutlinedTextField(value = mileageText, onValueChange = { mileageText = it }, label = { Text("Пробег (км)") }, singleLine = true)
                        OutlinedButton(onClick = {
                            val next = (category.ordinal + 1) % WorkCategory.values().size
                            category = WorkCategory.values()[next]
                        }) { Text("Категория: ${category.title}") }
                        OutlinedTextField(
                            value = desc,
                            onValueChange = { desc = it },
                            label = { Text("Что сделано") },
                            trailingIcon = { IconButton(onClick = { startVoice { desc = it } }) { Icon(Icons.Default.Mic, contentDescription = "Голос") } }
                        )
                        OutlinedTextField(value = partNum, onValueChange = { partNum = it }, label = { Text("Артикул запчасти (если есть)") }, singleLine = true)
                        OutlinedTextField(value = costText, onValueChange = { costText = it }, label = { Text("Стоимость (руб., необязательно)") }, singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = isSelf, onCheckedChange = { isSelf = it })
                            Text(if (isSelf) "Делал сам" else "Автосервис (СТО)")
                        }
                        if (!isSelf) {
                            OutlinedTextField(value = stoName, onValueChange = { stoName = it }, label = { Text("Название автосервиса") }, singleLine = true)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val km = mileageText.trim().toIntOrNull() ?: 0
                        if (km > 0 && desc.isNotBlank()) {
                            val rec = ServiceRecord(
                                id = System.currentTimeMillis(),
                                carId = selectedCar.id,
                                createdDate = fixedDate,
                                mileage = km,
                                category = category,
                                description = desc.trim(),
                                partNumber = partNum.trim(),
                                cost = costText.trim().toIntOrNull() ?: 0,
                                isSelfService = isSelf,
                                serviceName = if (isSelf) "" else stoName.trim()
                            )
                            updateData(data.copy(records = listOf(rec) + data.records))
                            showAddRecord = false
                        }
                    }) { Text("Записать") }
                },
                dismissButton = { TextButton(onClick = { showAddRecord = false }) { Text("Отмена") } }
            )
        }

        if (showGarageDialog) {
        var model by remember { mutableStateOf("") }
        var vin by remember { mutableStateOf("") }
        var plate by remember { mutableStateOf("") }
        var buyDate by remember { mutableStateOf(PasportDate.systemToday()) }
        var buyKm by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = { showGarageDialog = false },
                title = { Text("Гараж (${data.cars.size} авто)") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.cars.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    updateData(data.copy(selectedCarId = c.id))
                                    showGarageDialog = false
                                }, modifier = Modifier.weight(1f)) { Text(c.model) }
                                if (data.cars.size > 1) {
                                    IconButton(onClick = {
                                        val leftCars = data.cars.filterNot { it.id == c.id }
                                        val leftRecs = data.records.filterNot { it.carId == c.id }
                                        updateData(data.copy(cars = leftCars, records = leftRecs, selectedCarId = leftCars.firstOrNull()?.id))
                                    }) { Icon(Icons.Default.Delete, contentDescription = "Удалить") }
                                }
                            }
                        }
                        HorizontalDivider()
                        Text("Добавить машину:", style = MaterialTheme.typography.labelMedium)
                        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Модель (например, ВАЗ-2101)") }, singleLine = true)
                        OutlinedTextField(value = vin, onValueChange = { vin = it }, label = { Text("VIN-номер") }, singleLine = true)
                        OutlinedTextField(value = plate, onValueChange = { plate = it }, label = { Text("Госномер") }, singleLine = true)
                        OutlinedTextField(value = buyDate, onValueChange = { buyDate = it }, label = { Text("Дата покупки") }, singleLine = true)
                        OutlinedTextField(value = buyKm, onValueChange = { buyKm = it }, label = { Text("Пробег при покупке (км)") }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (model.isNotBlank()) {
                            val newCar = CarProfile(
                                id = System.currentTimeMillis(),
                                model = model.trim(),
                                vin = vin.trim().uppercase(),
                                purchaseDate = buyDate.trim(),
                                purchaseMileage = buyKm.trim().toIntOrNull() ?: 0,
                                plateNumber = plate.trim().uppercase()
                            )
                            updateData(data.copy(cars = data.cars + newCar, selectedCarId = newCar.id))
                            showGarageDialog = false
                        }
                    }) { Text("Добавить авто") }
                },
                dismissButton = { TextButton(onClick = { showGarageDialog = false }) { Text("Закрыть") } }
            )
        }

        if (showExportDialog) {
            var includeCost by remember { mutableStateOf(false) }
            var importJson by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showExportDialog = false },
                title = { Text("Экспорт и перенос паспорта") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedCar != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = includeCost, onCheckedChange = { includeCost = it })
                                Text("Включить цены в отчёт")
                            }
                            Button(onClick = {
                                val allCarRecords = data.records
                                    .filter { it.carId == selectedCar.id }
                                    .sortedByDescending { it.mileage }
                                val rep = PasportStorage.formatReadableReport(selectedCar, allCarRecords, includeCost)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("ServisnyPasport", rep))
                                Toast.makeText(context, "Паспорт для покупателя скопирован", Toast.LENGTH_SHORT).show()
                            }) { Text("Скопировать паспорт (текст)") }
                            OutlinedButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("ServisnyPasportBackup", PasportStorage.toJson(data)))
                                Toast.makeText(context, "Полная база скопирована", Toast.LENGTH_SHORT).show()
                            }) { Text("Копировать базу для переноса") }
                        }
                        OutlinedTextField(
                            value = importJson,
                            onValueChange = { importJson = it },
                            modifier = Modifier.fillMaxWidth().height(90.dp),
                            label = { Text("Вставить базу с другого телефона") }
                        )
                    }
                },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val imported = PasportStorage.parseAnyImport(importJson, data)
                        updateData(imported)
                        showExportDialog = false
                        Toast.makeText(context, "Паспорт загружен", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        Toast.makeText(context, "Неверный формат", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Загрузить") }
            },
                dismissButton = { TextButton(onClick = { showExportDialog = false }) { Text("Закрыть") } }
            )
        }
    }
}
