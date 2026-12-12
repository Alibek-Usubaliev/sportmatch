package com.sportmatch.ui.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sportmatch.data.ReceiptStorage
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.ui.theme.SportMatchColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Stable
class ReceiptState {
    var uri by mutableStateOf<Uri?>(null)
    var bytes by mutableStateOf<ByteArray?>(null)
    var contentType by mutableStateOf("image/jpeg")
    var error by mutableStateOf<String?>(null)

    val isAttached: Boolean get() = bytes != null

    fun toFile(): ReceiptFile? = bytes?.let { ReceiptFile(it, contentType) }
}

@Composable
fun rememberReceiptState(): ReceiptState = remember { ReceiptState() }

@Composable
fun CardTransferPayment(
    amountLabel: String,
    amountText: String,
    cardNumber: String,
    recipient: String,
    receipt: ReceiptState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cardLabel: String = "Карта получателя",
    attachLabel: String = "Прикрепить чек об оплате",
    payerId: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val type = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }
                    when {
                        !type.startsWith("image/") -> receipt.error = "Выберите изображение чека."
                        bytes == null || bytes.isEmpty() -> receipt.error = "Не удалось прочитать файл чека."
                        bytes.size > ReceiptStorage.MAX_BYTES -> receipt.error = "Файл чека слишком большой (максимум 8 МБ)."
                        else -> {
                            receipt.uri = uri
                            receipt.bytes = bytes
                            receipt.contentType = type
                            receipt.error = null
                        }
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    receipt.error = "Не удалось прочитать файл чека."
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Способ оплаты: Перевод на карту",
            style = MaterialTheme.typography.labelLarge,
            color = SportMatchColors.Muted
        )
        Surface(color = SportMatchColors.Input, shape = RoundedCornerShape(28.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(amountLabel, color = SportMatchColors.Muted, fontWeight = FontWeight.SemiBold)
                    Text(
                        amountText,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                androidx.compose.material3.HorizontalDivider(color = Color(0xFFD7D3E0))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(cardLabel, color = SportMatchColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = cardNumber,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (recipient.isNotBlank()) {
                            Text(
                                "Получатель: $recipient",
                                color = SportMatchColors.Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Номер карты", cardNumber))
                            Toast.makeText(context, "Номер карты скопирован", Toast.LENGTH_SHORT).show()
                        },
                        enabled = enabled && cardNumber.isNotBlank(),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text("Скопировать", fontWeight = FontWeight.ExtraBold)
                    }
                }
                if (!payerId.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "При оплате за участие в игре, укажите свой ID из приложение",
                                color = SportMatchColors.Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "ID игрока: $payerId",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("ID игрока", payerId))
                                Toast.makeText(context, "ID игрока скопирован", Toast.LENGTH_SHORT).show()
                            },
                            enabled = enabled,
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 12.dp,
                                vertical = 10.dp
                            )
                        ) {
                            Text("Копировать ID", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .dashedBorder(Color(0xFFCBD5E1), 24.dp)
                .clickable(enabled = enabled) { picker.launch("image/*") }
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (receipt.isAttached) "✅ Чек прикреплён" else "📎 $attachLabel",
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Bold,
                color = SportMatchColors.Ink
            )
            Text(
                if (receipt.isAttached) "Заменить" else "Выбрать",
                color = SportMatchColors.Ink,
                fontWeight = FontWeight.Bold,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
            )
        }
        receipt.uri?.let { uri ->
            AsyncImage(
                model = uri,
                contentDescription = "Предпросмотр чека",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
            )
        }
        receipt.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

private fun Modifier.dashedBorder(color: Color, radius: androidx.compose.ui.unit.Dp): Modifier =
    drawBehind {
        drawRoundRect(
            color = color,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
            )
        )
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Валюта",
    enabled: Boolean = true
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= 16) onValueChange(it) },
            label = { Text(label) },
            singleLine = true,
            enabled = enabled,
            isError = value.isBlank(),
            supportingText = { Text("Введите любую валюту или выберите ниже") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("сом", "₽", "$", "₸").forEach { symbol ->
                AssistChip(
                    onClick = { onValueChange(symbol) },
                    enabled = enabled,
                    label = { Text(symbol) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContrastDatePickerDialog(
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    )
    val ink = SportMatchColors.Ink
    val colors = DatePickerDefaults.colors(
        containerColor = Color.White,
        titleContentColor = ink,
        headlineContentColor = ink,
        weekdayContentColor = ink,
        subheadContentColor = ink,
        navigationContentColor = ink,
        yearContentColor = ink,
        currentYearContentColor = ink,
        selectedYearContentColor = ink,
        selectedYearContainerColor = SportMatchColors.Emerald,
        dayContentColor = ink,
        selectedDayContentColor = ink,
        selectedDayContainerColor = SportMatchColors.Emerald,
        todayContentColor = ink,
        todayDateBorderColor = ink,
        disabledDayContentColor = Color.DarkGray
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = colors,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let {
                    onConfirm(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
            }) { Text("Выбрать", color = ink) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = ink) }
        }
    ) {
        DatePicker(state = pickerState, colors = colors)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContrastTimePickerDialog(
    initial: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    val ink = SportMatchColors.Ink
    val light = Color(0xFFE2E8F0)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text("Выбрать", color = ink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = ink) }
        },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = light,
                    clockDialSelectedContentColor = ink,
                    clockDialUnselectedContentColor = ink,
                    selectorColor = SportMatchColors.Emerald,
                    timeSelectorSelectedContainerColor = SportMatchColors.Emerald,
                    timeSelectorUnselectedContainerColor = light,
                    timeSelectorSelectedContentColor = ink,
                    timeSelectorUnselectedContentColor = ink
                )
            )
        }
    )
}

private val displayFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

@Composable
fun DateTimeField(
    label: String,
    value: LocalDateTime,
    onValueChange: (LocalDateTime) -> Unit,
    modifier: Modifier = Modifier
) {
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = SportMatchColors.Muted)
        OutlinedButton(
            onClick = { showDate = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📅 ${value.format(displayFormatter)}")
        }
    }

    if (showDate) {
        ContrastDatePickerDialog(
            initial = value.toLocalDate(),
            onDismiss = { showDate = false },
            onConfirm = {
                pickedDate = it
                showDate = false
                showTime = true
            }
        )
    }
    if (showTime) {
        ContrastTimePickerDialog(
            initial = value.toLocalTime(),
            onDismiss = { showTime = false },
            onConfirm = { time ->
                onValueChange(LocalDateTime.of(pickedDate ?: value.toLocalDate(), time))
                showTime = false
            }
        )
    }
}

private sealed interface ReceiptLoad {
    object Loading : ReceiptLoad
    object Failed : ReceiptLoad
    class Loaded(val image: ImageBitmap) : ReceiptLoad
}

@Composable
fun ReceiptImage(
    path: String?,
    loader: suspend (String) -> ByteArray?,
    modifier: Modifier = Modifier
) {
    if (path.isNullOrBlank()) {
        Text("Чек не прикреплён", color = MaterialTheme.colorScheme.error, modifier = modifier)
        return
    }
    val state by produceState<ReceiptLoad>(ReceiptLoad.Loading, path) {
        val bytes = loader(path)
        value = if (bytes == null) {
            ReceiptLoad.Failed
        } else {
            val image = withContext(Dispatchers.Default) { decodeScaled(bytes)?.asImageBitmap() }
            if (image == null) ReceiptLoad.Failed else ReceiptLoad.Loaded(image)
        }
    }
    when (val current = state) {
        ReceiptLoad.Loading -> CircularProgressIndicator(modifier = modifier)
        ReceiptLoad.Failed -> Text("Не удалось загрузить чек", color = MaterialTheme.colorScheme.error, modifier = modifier)
        is ReceiptLoad.Loaded -> Image(
            bitmap = current.image,
            contentDescription = "Чек об оплате",
            contentScale = ContentScale.Fit,
            modifier = modifier.fillMaxWidth().heightIn(max = 320.dp)
        )
    }
}

private fun decodeScaled(bytes: ByteArray, maxSide: Int = 1600): android.graphics.Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
    return BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample }
    )
}
