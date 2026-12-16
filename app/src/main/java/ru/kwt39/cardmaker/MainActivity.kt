package ru.kwt39.cardmaker

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val darkColors = darkColorScheme(
                primary = Color(0xFF00E5A0),
                onPrimary = Color(0xFF0D1117),
                background = Color(0xFF0D1117),
                surface = Color(0xFF161B22),
                onBackground = Color(0xFFF0F6FC),
                onSurface = Color(0xFFF0F6FC)
            )
            MaterialTheme(colorScheme = darkColors) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CardMakerScreen()
                }
            }
        }
    }
}

data class CategoryPreset(val name: String, val labels: List<String>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardMakerScreen() {
    val context = LocalContext.current

    val presets = remember {
        listOf(
            CategoryPreset("АКБ / Сборка", listOf("Напряжение", "Ёмкость", "Ток разряда", "Ячейки")),
            CategoryPreset("Ячейки Li-ion", listOf("Ёмкость", "Ток разряда", "Сопротивление", "Формат")),
            CategoryPreset("LiFePO4", listOf("Ёмкость", "Номинал", "Ресурс", "Ток BMS")),
            CategoryPreset("Электротранспорт", listOf("Совместимость", "Напряжение", "Ёмкость", "Гарантия")),
            CategoryPreset("Инструмент", listOf("Платформа", "Напряжение", "Ёмкость", "Элементы"))
        )
    }

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var title by remember { mutableStateOf("") }
    var spec1Label by remember { mutableStateOf("Напряжение") }
    var spec1Val by remember { mutableStateOf("") }
    var spec2Label by remember { mutableStateOf("Ёмкость") }
    var spec2Val by remember { mutableStateOf("") }
    var spec3Label by remember { mutableStateOf("Ток разряда") }
    var spec3Val by remember { mutableStateOf("") }
    var spec4Label by remember { mutableStateOf("Ячейки") }
    var spec4Val by remember { mutableStateOf("") }

    var photoScale by remember { mutableFloatStateOf(1f) }
    var photoOffsetX by remember { mutableFloatStateOf(0f) }
    var photoOffsetY by remember { mutableFloatStateOf(0f) }

    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && tempCameraUri != null) {
            sourceBitmap = CardGenerator.loadCorrectedBitmap(context, tempCameraUri!!)
            photoScale = 1f; photoOffsetX = 0f; photoOffsetY = 0f
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && tempCameraUri != null) {
            cameraLauncher.launch(tempCameraUri!!)
        } else {
            Toast.makeText(context, "Нет доступа к камере", Toast.LENGTH_SHORT).show()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            sourceBitmap = CardGenerator.loadCorrectedBitmap(context, uri)
            photoScale = 1f; photoOffsetX = 0f; photoOffsetY = 0f
        }
    }

    fun launchCamera() {
        val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        tempCameraUri = uri
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) cameraLauncher.launch(uri) else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val previewBitmap by remember(
        sourceBitmap, title, spec1Label, spec1Val, spec2Label, spec2Val,
        spec3Label, spec3Val, spec4Label, spec4Val, photoScale, photoOffsetX, photoOffsetY
    ) {
        derivedStateOf {
            CardGenerator.generateCard(
                sourcePhoto = sourceBitmap,
                title = title,
                specs = listOf(
                    SpecItem(spec1Label, spec1Val),
                    SpecItem(spec2Label, spec2Val),
                    SpecItem(spec3Label, spec3Val),
                    SpecItem(spec4Label, spec4Val)
                ),
                photoScale = photoScale,
                photoOffsetX = photoOffsetX,
                photoOffsetY = photoOffsetY
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "39 kWt • Card Studio",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00E5A0)
            )
            Text(
                text = "1200×900 (4:3)",
                fontSize = 12.sp,
                color = Color(0xFF8B949E)
            )
        }

        // Живое превью карточки 4:3 с поддержкой зума и сдвига пальцем
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF26303D), RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        photoScale = (photoScale * zoom).coerceIn(0.8f, 3.0f)
                        photoOffsetX = (photoOffsetX + pan.x / size.width).coerceIn(-0.6f, 0.6f)
                        photoOffsetY = (photoOffsetY + pan.y / size.height).coerceIn(-0.6f, 0.6f)
                    }
                }
        ) {
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Превью карточки",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }

        // Кнопки фото и сброса кадра
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { launchCamera() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0), contentColor = Color(0xFF0D1117))
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Камера", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Галерея")
            }
            IconButton(
                onClick = { photoScale = 1f; photoOffsetX = 0f; photoOffsetY = 0f },
                modifier = Modifier.background(Color(0xFF161B22), RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Сброс позиции", tint = Color(0xFF8B949E))
            }
        }

        // Быстрые пресеты под ассортимент 39kWt
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = {
                        spec1Label = preset.labels[0]
                        spec2Label = preset.labels[1]
                        spec3Label = preset.labels[2]
                        spec4Label = preset.labels[3]
                    },
                    label = { Text(preset.name, fontSize = 12.sp) }
                )
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Название товара (заголовок)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        SpecInputRow(spec1Label, { spec1Label = it }, spec1Val, { spec1Val = it }, "1")
        SpecInputRow(spec2Label, { spec2Label = it }, spec2Val, { spec2Val = it }, "2")
        SpecInputRow(spec3Label, { spec3Label = it }, spec3Val, { spec3Val = it }, "3")
        SpecInputRow(spec4Label, { spec4Label = it }, spec4Val, { spec4Val = it }, "4 (необяз.)")

        // Сохранение в галерею и отправка
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val saved = CardGenerator.saveToGallery(context, previewBitmap, title)
                    val msg = if (saved != null) "Сохранено в Pictures/39kWt_Cards" else "Ошибка сохранения"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.weight(1.3f).height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0), contentColor = Color(0xFF0D1117))
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Сохранить 1200×900", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { CardGenerator.shareBitmap(context, previewBitmap) },
                modifier = Modifier.weight(0.7f).height(50.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Поделиться")
            }
        }
    }
}

@Composable
fun SpecInputRow(
    label: String,
    onLabelChange: (String) -> Unit,
    value: String,
    onValueChange: (String) -> Unit,
    num: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = onLabelChange,
            label = { Text("Параметр $num") },
            singleLine = true,
            modifier = Modifier.weight(0.45f)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text("Значение") },
            singleLine = true,
            modifier = Modifier.weight(0.55f)
        )
    }
}
