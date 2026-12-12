package com.sportmatch.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sportmatch.domain.model.AppSettings
import com.sportmatch.domain.model.PrizeMode
import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.model.TournamentFormat
import com.sportmatch.domain.model.TournamentSport
import com.sportmatch.ui.component.CardTransferPayment
import com.sportmatch.ui.component.CurrencyField
import com.sportmatch.ui.component.DateTimeField
import com.sportmatch.ui.component.formatAmount
import com.sportmatch.ui.component.rememberReceiptState
import com.sportmatch.domain.model.ReceiptFile
import com.sportmatch.ui.theme.SportMatchColors
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

internal val TournamentSport.label: String
    get() = when (this) {
        TournamentSport.FOOTBALL -> "Мини-футбол"
        TournamentSport.BASKETBALL -> "Баскетбол"
        TournamentSport.VOLLEYBALL -> "Волейбол"
    }

internal val TournamentFormat.label: String
    get() = when (this) {
        TournamentFormat.LEAGUE -> "Лига"
        TournamentFormat.KNOCKOUT -> "Плей-офф"
        TournamentFormat.GROUPS_KNOCKOUT -> "Группы + плей-офф"
    }

internal val String.statusLabel: String
    get() = when (this) {
        "draft" -> "Набор команд"
        "active" -> "Идёт"
        "completed" -> "Завершён"
        else -> this
    }

@Composable
fun TournamentFormDialog(
    tournament: Tournament?,
    defaultCurrency: String,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (Tournament) -> Unit
) {
    val key = tournament?.id
    var title by remember(key) { mutableStateOf(tournament?.title.orEmpty()) }
    var venue by remember(key) { mutableStateOf(tournament?.venue.orEmpty()) }
    var sport by remember(key) { mutableStateOf(tournament?.sportType ?: TournamentSport.FOOTBALL) }
    var format by remember(key) { mutableStateOf(tournament?.format ?: TournamentFormat.KNOCKOUT) }
    var courts by remember(key) { mutableStateOf(tournament?.courtsCount?.toString() ?: "1") }
    var matchDuration by remember(key) { mutableStateOf(tournament?.matchDurationMin?.toString() ?: "20") }
    var breakDuration by remember(key) { mutableStateOf(tournament?.breakDurationMin?.toString() ?: "5") }
    var teamsCount by remember(key) { mutableStateOf(tournament?.teamsCount ?: 8) }
    var currency by remember(key) { mutableStateOf(tournament?.currency ?: defaultCurrency) }
    var entryFee by remember(key) {
        mutableStateOf(tournament?.entryFee?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "0")
    }
    var prizeMode by remember(key) { mutableStateOf(tournament?.prizeMode ?: PrizeMode.TOP3) }
    var prize1 by remember(key) { mutableStateOf(tournament?.prize1st.orEmpty()) }
    var prize2 by remember(key) { mutableStateOf(tournament?.prize2nd.orEmpty()) }
    var prize3 by remember(key) { mutableStateOf(tournament?.prize3rd.orEmpty()) }
    var prizeTotal by remember(key) { mutableStateOf(tournament?.prizeTotal.orEmpty()) }
    val initialStart = remember(key) {
        tournament?.startDate.toLocalDateTimeOrNull()
            ?: LocalDateTime.now().plusDays(1).withHour(19).withMinute(0).withSecond(0).withNano(0)
    }
    var startDateTime by remember(key) { mutableStateOf(initialStart) }
    var registrationDeadline by remember(key) {
        mutableStateOf(
            tournament?.registrationDeadline.toLocalDateTimeOrNull()
                ?: initialStart.minusHours(1)
        )
    }
    var formatMenuExpanded by remember { mutableStateOf(false) }
    val locked = tournament?.isLocked == true

    val courtsValue = courts.toIntOrNull()
    val matchDurationValue = matchDuration.toIntOrNull()
    val breakDurationValue = breakDuration.toIntOrNull()
    val entryFeeValue = entryFee.replace(',', '.').toDoubleOrNull()
    val deadlineValid = registrationDeadline.isBefore(startDateTime)
    val isValid = title.isNotBlank() && currency.isNotBlank() &&
        courtsValue != null && courtsValue > 0 &&
        matchDurationValue != null && matchDurationValue > 0 &&
        breakDurationValue != null && breakDurationValue >= 0 &&
        entryFeeValue != null && entryFeeValue >= 0 && deadlineValid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SportMatchColors.Card,
        title = { Text(if (tournament == null) "Новый чемпионат" else "Редактировать турнир") },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название турнира *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = venue,
                    onValueChange = { venue = it },
                    label = { Text("Название площадки") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Вид спорта")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TournamentSport.values().forEach { option ->
                        FilterChip(
                            selected = sport == option,
                            onClick = { sport = option },
                            label = { Text(option.label) }
                        )
                    }
                }

                Text("Формат")
                Column {
                    OutlinedButton(
                        onClick = { formatMenuExpanded = true },
                        enabled = !locked,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(format.label) }
                    DropdownMenu(expanded = formatMenuExpanded, onDismissRequest = { formatMenuExpanded = false }) {
                        TournamentFormat.values().forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    format = option
                                    formatMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Количество команд")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(2, 4, 8, 16, 32).forEach { option ->
                        FilterChip(
                            selected = teamsCount == option,
                            onClick = { teamsCount = option },
                            enabled = !locked,
                            label = { Text(option.toString()) }
                        )
                    }
                }
                if (locked) {
                    Text(
                        "Формат и количество команд нельзя изменить: уже есть заявки, расписание или результаты.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SportMatchColors.Muted
                    )
                }

                CurrencyField(
                    value = currency,
                    onValueChange = { currency = it },
                    label = "Валюта турнира (взнос и призы)"
                )
                OutlinedTextField(
                    value = entryFee,
                    onValueChange = { input ->
                        if (input.matches(Regex("^\\d{0,9}([.,]\\d{0,2})?$"))) entryFee = input
                    },
                    label = { Text("Взнос с команды") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Призовой фонд")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = prizeMode == PrizeMode.TOP3,
                        onClick = { prizeMode = PrizeMode.TOP3 },
                        label = { Text("1, 2 и 3 место") }
                    )
                    FilterChip(
                        selected = prizeMode == PrizeMode.SINGLE,
                        onClick = { prizeMode = PrizeMode.SINGLE },
                        label = { Text("Общий / за 1 место") }
                    )
                }
                if (prizeMode == PrizeMode.TOP3) {
                    PrizeField("🥇 1 место", prize1) { prize1 = it }
                    PrizeField("🥈 2 место", prize2) { prize2 = it }
                    PrizeField("🥉 3 место", prize3) { prize3 = it }
                } else {
                    PrizeField("Общий фонд / приз за 1 место", prizeTotal) { prizeTotal = it }
                }

                NumberField("Количество площадок", courts) { courts = it }
                NumberField("Длительность матча, мин", matchDuration) { matchDuration = it }
                NumberField("Перерыв, мин", breakDuration) { breakDuration = it }

                DateTimeField(
                    label = "Дата и время начала турнира",
                    value = startDateTime,
                    onValueChange = { startDateTime = it },
                    modifier = Modifier.fillMaxWidth()
                )
                DateTimeField(
                    label = "Окончание регистрации команд",
                    value = registrationDeadline,
                    onValueChange = { registrationDeadline = it },
                    modifier = Modifier.fillMaxWidth()
                )
                if (!deadlineValid) {
                    Text(
                        "Регистрация должна закрываться до начала турнира.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isValid && !isSaving,
                onClick = {
                    val startDateValue = startDateTime.atZone(ZoneId.systemDefault())
                        ?.toOffsetDateTime()
                        ?.toString()
                    val registrationDeadlineValue = registrationDeadline
                        .atZone(ZoneId.systemDefault())
                        .toOffsetDateTime()
                        .toString()
                    onSave(
                        (tournament ?: Tournament(
                            title = title.trim(),
                            sportType = sport,
                            format = format,
                            courtsCount = courtsValue!!,
                            matchDurationMin = matchDurationValue!!,
                            breakDurationMin = breakDurationValue!!
                        )).copy(
                            title = title.trim(),
                            venue = venue.trim(),
                            sportType = sport,
                            format = format,
                            courtsCount = courtsValue!!,
                            matchDurationMin = matchDurationValue!!,
                            breakDurationMin = breakDurationValue!!,
                            startDate = startDateValue,
                            registrationDeadline = registrationDeadlineValue,
                            teamsCount = teamsCount,
                            currency = currency.trim(),
                            entryFee = entryFeeValue!!,
                            prizeMode = prizeMode,
                            prize1st = prize1.trim().ifEmpty { null }.takeIf { prizeMode == PrizeMode.TOP3 },
                            prize2nd = prize2.trim().ifEmpty { null }.takeIf { prizeMode == PrizeMode.TOP3 },
                            prize3rd = prize3.trim().ifEmpty { null }.takeIf { prizeMode == PrizeMode.TOP3 },
                            prizeTotal = prizeTotal.trim().ifEmpty { null }.takeIf { prizeMode == PrizeMode.SINGLE }
                        )
                    )
                }
            ) {
                if (isSaving) CircularProgressIndicator() else Text(if (tournament == null) "Создать" else "Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Отмена") }
        }
    )

}

private fun String?.toLocalDateTimeOrNull(): LocalDateTime? {
    if (this == null) return null
    return try {
        OffsetDateTime.parse(this).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
    } catch (_: DateTimeParseException) {
        try {
            LocalDateTime.parse(this)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

@Composable
private fun PrizeField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> if (input.length <= 24) onValueChange(input) },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> if (input.length <= 4 && input.all(Char::isDigit)) onValueChange(input) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterTeamDialog(
    tournament: Tournament,
    initialSlot: Int?,
    settings: AppSettings?,
    captainId: String,
    isRegistering: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onRetrySettings: () -> Unit,
    onSubmit: (slotNumber: Int?, teamName: String, players: List<String>, receipt: ReceiptFile?) -> Unit
) {
    val context = LocalContext.current
    val slots = tournament.teamSlots.orEmpty()
    val firstFree = slots.firstOrNull { it.isFree }?.number
    var selectedSlot by remember { mutableStateOf(initialSlot?.takeIf { n -> slots.any { it.number == n && it.isFree } } ?: firstFree) }
    var teamName by remember { mutableStateOf("") }
    var playersText by remember { mutableStateOf("") }
    val receipt = rememberReceiptState()
    val players = playersText.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val needsPayment = tournament.entryFee > 0
    val needsSlot = slots.isNotEmpty()
    val missing = when {
        teamName.isBlank() -> "Введите название команды"
        players.isEmpty() -> "Укажите хотя бы одного игрока в составе"
        captainId.isBlank() -> "Не удалось определить ID капитана. Перезагрузите экран."
        needsSlot && selectedSlot == null -> "Нет свободных слотов"
        needsPayment && settings == null -> "Не загружены реквизиты владельца"
        needsPayment && !receipt.isAttached -> "Прикрепите чек об оплате взноса"
        else -> null
    }
    val canSubmit = missing == null && !isRegistering
    val payLabel = if (needsPayment) {
        "Оплатить ${formatAmount(tournament.entryFee, tournament.currency)} и заявить команду"
    } else {
        "Заявить команду"
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isRegistering) onDismiss() },
        containerColor = SportMatchColors.Card,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Регистрация команды",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "${tournament.title} • Взнос: ${formatAmount(tournament.entryFee, tournament.currency)}",
                        color = SportMatchColors.Muted
                    )
                }
                androidx.compose.material3.IconButton(onClick = onDismiss, enabled = !isRegistering) {
                    Surface(shape = CircleShape, color = Color(0xFFF1F5F9)) {
                        Text("✕", modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (needsSlot) {
                Text("Слот в турнире", fontWeight = FontWeight.Bold, color = SportMatchColors.Muted)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    slots.forEach { slot ->
                        val chosen = selectedSlot == slot.number
                        Surface(
                            modifier = Modifier.clickable(enabled = slot.isFree && !isRegistering) {
                                selectedSlot = slot.number
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = when {
                                chosen -> SportMatchColors.Emerald
                                slot.isFree -> SportMatchColors.Input
                                else -> Color(0xFFE2E8F0)
                            }
                        ) {
                            Text(
                                if (slot.isFree) "${slot.number}" else "${slot.number} • занят",
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                color = when {
                                    chosen -> Color.White
                                    slot.isFree -> SportMatchColors.Ink
                                    else -> Color(0xFF94A3B8)
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Text("Название команды", fontWeight = FontWeight.Bold, color = SportMatchColors.Muted)
            RoundedField(
                value = teamName,
                onValueChange = { if (it.length <= 40) teamName = it },
                placeholder = "Например: FC Туран Ош",
                singleLine = true
            )
            Text(
                "Состав игроков (через запятую или с новой строки)",
                fontWeight = FontWeight.Bold,
                color = SportMatchColors.Muted
            )
            RoundedField(
                value = playersText,
                onValueChange = { playersText = it },
                placeholder = "Имя Фамилия, Имя Фамилия…",
                singleLine = false
            )
            Text("Игроков в составе: ${players.size}", style = MaterialTheme.typography.bodySmall, color = SportMatchColors.Muted)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ID капитана команды",
                        fontWeight = FontWeight.Bold,
                        color = SportMatchColors.Muted
                    )
                    Text(captainId, fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                            as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("ID капитана", captainId))
                        Toast.makeText(context, "ID капитана скопирован", Toast.LENGTH_SHORT).show()
                    },
                    enabled = captainId.isNotBlank() && !isRegistering
                ) {
                    Text("Копировать ID")
                }
            }

            if (needsPayment) {
                if (settings == null) {
                    Text("Не удалось загрузить реквизиты владельца.", color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onRetrySettings) { Text("Повторить") }
                } else {
                    CardTransferPayment(
                        amountLabel = "Взнос за участие:",
                        amountText = formatAmount(tournament.entryFee, tournament.currency),
                        cardNumber = settings.cardNumber,
                        recipient = settings.cardHolder,
                        receipt = receipt,
                        enabled = !isRegistering,
                        cardLabel = "Карта владельца турнира",
                        attachLabel = "Прикрепить чек оплаты взноса"
                    )
                }
            }
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error)

            Button(
                enabled = canSubmit,
                onClick = {
                    onSubmit(
                        selectedSlot.takeIf { needsSlot },
                        teamName.trim(),
                        players,
                        if (needsPayment) receipt.toFile() else null
                    )
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                if (isRegistering) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 3.dp)
                } else {
                    Text(payLabel, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (missing != null && !isRegistering) {
                Text(missing, color = SportMatchColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RoundedField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean
) {
    androidx.compose.material3.TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        shape = RoundedCornerShape(24.dp),
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedContainerColor = SportMatchColors.Input,
            unfocusedContainerColor = SportMatchColors.Input,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun ScoreDialog(
    teamA: String,
    teamB: String,
    initialA: Int?,
    initialB: Int?,
    playoff: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit
) {
    var a by remember { mutableStateOf(initialA?.toString() ?: "0") }
    var b by remember { mutableStateOf(initialB?.toString() ?: "0") }
    val scoreA = a.toIntOrNull()
    val scoreB = b.toIntOrNull()
    val tie = playoff && scoreA != null && scoreA == scoreB

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = SportMatchColors.Card,
        title = { Text("Счёт матча") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = a,
                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) a = it },
                    label = { Text(teamA) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = b,
                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) b = it },
                    label = { Text(teamB) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (tie) {
                    Text("В плей-офф ничья невозможна.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = scoreA != null && scoreB != null && !tie && !isSaving,
                onClick = { onSave(scoreA!!, scoreB!!) }
            ) {
                if (isSaving) CircularProgressIndicator() else Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Отмена") }
        }
    )
}
