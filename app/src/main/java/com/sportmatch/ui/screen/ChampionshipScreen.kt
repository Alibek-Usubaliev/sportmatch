package com.sportmatch.ui.screen

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sportmatch.domain.model.PlayoffRound
import com.sportmatch.domain.model.PrizeMode
import com.sportmatch.domain.model.Tournament
import com.sportmatch.domain.model.TournamentFormat
import com.sportmatch.domain.model.TournamentMatch
import com.sportmatch.domain.model.TournamentRegistration
import com.sportmatch.domain.model.TournamentSport
import com.sportmatch.domain.model.TournamentStatus
import com.sportmatch.domain.tournament.TournamentEngine
import com.sportmatch.ui.component.formatAmount
import com.sportmatch.ui.theme.SportMatchColors
import com.sportmatch.ui.viewmodel.ChampionshipViewModel
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

private enum class ChampTab(val label: String) {
    TABLE("Таблица"),
    MATCHES("Матчи"),
    PLAYOFF("Плей-офф")
}

private data class ScoreTarget(
    val matchId: String,
    val teamA: String,
    val teamB: String,
    val scoreA: Int?,
    val scoreB: Int?,
    val playoff: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChampionshipScreen(
    createRequested: Boolean = false,
    onCreateRequestConsumed: () -> Unit = {},
    onNotOwnerCreateRequested: () -> Unit = {},
    onRequireAuth: () -> Unit = {}
) {
    val viewModel: ChampionshipViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var selectedId by remember { mutableStateOf<String?>(null) }
    var sportFilter by remember { mutableStateOf<TournamentSport?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Tournament?>(null) }
    var showRegister by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var registerSlot by remember { mutableStateOf<Int?>(null) }
    var scoreTarget by remember { mutableStateOf<ScoreTarget?>(null) }
    var scoreSubmitted by remember { mutableStateOf(false) }

    LaunchedEffect(state.creationCompleted) {
        if (state.creationCompleted) {
            showForm = false
            editing = null
            viewModel.consumeCreationCompleted()
        }
    }
    LaunchedEffect(createRequested, state.isOwner) {
        if (createRequested) {
            onCreateRequestConsumed()
            if (state.isOwner) {
                viewModel.clearError()
                editing = null
                showForm = true
            } else {
                onNotOwnerCreateRequested()
            }
        }
    }
    LaunchedEffect(state.registrationCompleted) {
        if (state.registrationCompleted) {
            showRegister = false
            viewModel.consumeRegistrationCompleted()
        }
    }
    LaunchedEffect(state.deletionCompleted) {
        if (state.deletionCompleted) {
            showDeleteConfirmation = false
            selectedId = null
            viewModel.consumeDeletionCompleted()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(state.isScheduling) {
        if (!state.isScheduling && scoreSubmitted) {
            scoreSubmitted = false
            scoreTarget = null
        }
    }

    val tournaments = state.tournaments.filter { sportFilter == null || it.sportType == sportFilter }
    val selected = tournaments.firstOrNull { it.id == selectedId } ?: tournaments.firstOrNull()
    var tab by remember(selected?.id) {
        mutableStateOf(if (selected?.format == TournamentFormat.KNOCKOUT) ChampTab.PLAYOFF else ChampTab.TABLE)
    }

    Scaffold { padding ->
        if (state.isCheckingOwner) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.tournaments.map { it.sportType }.distinct().size > 1) {
                item(key = "sports") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = sportFilter == null,
                            onClick = { sportFilter = null },
                            label = { Text("Все") }
                        )
                        TournamentSport.values().forEach { sport ->
                            FilterChip(
                                selected = sportFilter == sport,
                                onClick = { sportFilter = sport },
                                label = { Text(sport.label) }
                            )
                        }
                    }
                }
            }

            state.error?.let { error ->
                item(key = "error") {
                    Column {
                        Text(text = error, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::loadOwnerAccess) { Text("Повторить") }
                    }
                }
            }

            when {
                state.isLoading && state.tournaments.isEmpty() -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                selected == null -> item(key = "empty") {
                    Text("Турниров пока нет.", style = MaterialTheme.typography.bodyLarge)
                }
                else -> {
                    if (tournaments.size > 1) {
                        item(key = "selector") {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tournaments.forEach { item ->
                                    val chosen = item.id == selected.id
                                    Surface(
                                        modifier = Modifier.clickable { selectedId = item.id },
                                        shape = CircleShape,
                                        color = if (chosen) SportMatchColors.Ink else Color.White,
                                        border = if (chosen) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                                    ) {
                                        Text(
                                            item.title,
                                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                                            color = if (chosen) Color.White else SportMatchColors.Ink,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "header-${selected.id}") {
                        TournamentHeader(
                            tournament = selected,
                            isOwner = state.isOwner,
                            isAuthenticated = state.isAuthenticated,
                            registration = state.myRegistrations.firstOrNull {
                                it.tournamentId == selected.id && !it.isRejected
                            },
                            isScheduling = state.isScheduling,
                            onEdit = {
                                viewModel.clearError()
                                editing = selected
                                showForm = true
                            },
                            onDelete = { showDeleteConfirmation = true },
                            isDeleting = state.isDeleting,
                            onRegister = {
                                if (state.isAuthenticated) {
                                    viewModel.clearError()
                                    registerSlot = null
                                    showRegister = true
                                } else {
                                    onRequireAuth()
                                }
                            },
                            onStart = { viewModel.startTournament(selected) },
                            onStartPlayoff = { viewModel.startPlayoffStage(selected) }
                        )
                    }

                    if (selected.status == TournamentStatus.DRAFT) {
                        item(key = "slots-${selected.id}") {
                            val canPick = state.myRegistrations.none { it.tournamentId == selected.id && !it.isRejected } &&
                                !selected.isRegistrationDeadlinePassed
                            SlotsGrid(selected, canPick = canPick) { slotNumber ->
                                if (state.isAuthenticated) {
                                    viewModel.clearError()
                                    registerSlot = slotNumber
                                    showRegister = true
                                } else {
                                    onRequireAuth()
                                }
                            }
                        }
                    }

                    item(key = "team-rosters-${selected.id}") {
                        TeamRostersSection(selected, state.visibleRegistrations)
                    }

                    item(key = "tabs-${selected.id}") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFEDEAF2),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ChampTab.values().forEach { option ->
                                    Surface(
                                        modifier = Modifier.weight(1f).clickable { tab = option },
                                        color = if (tab == option) Color.White else Color.Transparent,
                                        shape = RoundedCornerShape(20.dp),
                                        shadowElevation = if (tab == option) 1.dp else 0.dp
                                    ) {
                                        Text(
                                            option.label,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            color = if (tab == option) SportMatchColors.Ink else SportMatchColors.Muted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (tab) {
                        ChampTab.TABLE -> tableTab(selected)
                        ChampTab.MATCHES -> matchesTab(selected, state.isOwner) { match ->
                            scoreTarget = ScoreTarget(
                                match.id, match.teamA.orEmpty(), match.teamB.orEmpty(),
                                match.scoreA, match.scoreB, playoff = false
                            )
                        }
                        ChampTab.PLAYOFF -> playoffTab(selected, state.isOwner) { match ->
                            scoreTarget = ScoreTarget(
                                match.id, match.teamA.orEmpty(), match.teamB.orEmpty(),
                                match.scoreA, match.scoreB, playoff = true
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.isOwner && showForm) {
        TournamentFormDialog(
            tournament = editing,
            defaultCurrency = state.ownerSettings?.currency ?: "сом",
            isSaving = state.isCreating,
            error = state.error,
            onDismiss = {
                if (!state.isCreating) {
                    showForm = false
                    editing = null
                    viewModel.clearError()
                }
            },
            onSave = { tournament ->
                if (editing == null) viewModel.createTournament(tournament)
                else viewModel.updateTournament(tournament)
            }
        )
    }

    if (state.isOwner && showDeleteConfirmation && selected != null) {
        AlertDialog(
            onDismissRequest = {
                if (!state.isDeleting) showDeleteConfirmation = false
            },
            title = { Text("Удалить турнир?") },
            text = { Text("Турнир «${selected.title}» и его заявки будут удалены без возможности восстановления.") },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteTournament(selected) },
                    enabled = !state.isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (state.isDeleting) "Удаление…" else "Удалить")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { showDeleteConfirmation = false },
                    enabled = !state.isDeleting
                ) {
                    Text("Отмена")
                }
            }
        )
    }

    val registerTarget = selected
    if (showRegister && registerTarget != null) {
        RegisterTeamDialog(
            tournament = registerTarget,
            initialSlot = registerSlot,
            settings = state.ownerSettings,
            captainId = state.captainId.orEmpty(),
            isRegistering = state.isRegistering,
            error = state.error,
            onDismiss = {
                if (!state.isRegistering) {
                    showRegister = false
                    viewModel.clearError()
                }
            },
            onRetrySettings = { viewModel.loadTournaments() },
            onSubmit = { slotNumber, name, players, receipt ->
                viewModel.registerTeam(registerTarget, slotNumber, name, players, receipt)
            }
        )
    }

    val target = scoreTarget
    if (state.isOwner && target != null && selected != null) {
        ScoreDialog(
            teamA = target.teamA,
            teamB = target.teamB,
            initialA = target.scoreA,
            initialB = target.scoreB,
            playoff = target.playoff,
            isSaving = state.isScheduling,
            onDismiss = { scoreTarget = null },
            onSave = { a, b ->
                scoreSubmitted = true
                if (target.playoff) viewModel.savePlayoffScore(selected, target.matchId, a, b)
                else viewModel.saveLeagueScore(selected, target.matchId, a, b)
            }
        )
    }
}

@Composable
private fun TournamentHeader(
    tournament: Tournament,
    isOwner: Boolean,
    isAuthenticated: Boolean,
    registration: TournamentRegistration?,
    isScheduling: Boolean,
    isDeleting: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRegister: () -> Unit,
    onStart: () -> Unit,
    onStartPlayoff: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card),
        shape = RoundedCornerShape(32.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(tournament.status.statusLabel, Color(0xFFECFDF5), SportMatchColors.EmeraldDark, dot = true)
                        StatusPill(tournament.format.label, Color(0xFFF1F5F9), SportMatchColors.Muted)
                    }
                    StatusPill(
                        "Взнос: ${formatAmount(tournament.entryFee, tournament.currency)}",
                        Color(0xFFFFFBEB),
                        Color(0xFF92400E)
                    )
                    Text(
                        tournament.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (tournament.venue.isNotBlank()) {
                        Text("📍 ${tournament.venue}", color = SportMatchColors.Muted)
                    }
                }
                if (isOwner) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = onEdit) { Text("✏️ Изменить") }
                        OutlinedButton(
                            onClick = onDelete,
                            enabled = !isDeleting,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Удалить")
                        }
                    }
                }
            }

            PrizeBlock(tournament)

            run {
                val label: String
                val enabled: Boolean
                when {
                    registration?.isApproved == true -> {
                        label = "✅ Команда «${registration.teamName}» принята"; enabled = false
                    }
                    registration != null -> {
                        label = "⏳ Заявка «${registration.teamName}» на проверке у владельца"; enabled = false
                    }
                    !isAuthenticated -> {
                        label = "Войти, чтобы записать команду"; enabled = true
                    }
                    tournament.status != TournamentStatus.DRAFT -> {
                        label = "Набор команд закрыт"; enabled = false
                    }
                    tournament.isRegistrationDeadlinePassed -> {
                        label = "Регистрация завершена"; enabled = false
                    }
                    !tournament.isRegistrationOpen || tournament.teamSlots.orEmpty().let { slots ->
                        slots.isNotEmpty() && slots.none { it.isFree }
                    } -> {
                        label = "Все места заняты"; enabled = false
                    }
                    else -> {
                        label = "📝 Записаться на турнир (Команда + Состав • ${formatAmount(tournament.entryFee, tournament.currency)})"
                        enabled = true
                    }
                }
                Button(
                    onClick = onRegister,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Text(label, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                }
                if (!enabled && registration == null && tournament.isRegistrationDeadlinePassed) {
                    Text(
                        "Приём заявок завершился ${tournament.registrationDeadline.toTournamentDateTime()}. " +
                            "Владелец может изменить дату в настройках турнира.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SportMatchColors.Muted
                    )
                }
            }

            Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        InfoCell(
                            "Участников",
                            tournament.teamSlots.orEmpty().count { !it.teamName.isNullOrBlank() }.toString(),
                            Modifier.weight(1f)
                        )
                        InfoCell("Старт", tournament.startDate.toTournamentDate(), Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        InfoCell(
                            "На проверке",
                            tournament.teamSlots.orEmpty().count { it.reserved && it.teamName.isNullOrBlank() }.toString(),
                            Modifier.weight(1f)
                        )
                        InfoCell(
                            "Свободно",
                            tournament.teamSlots.orEmpty().count { it.isFree }.toString(),
                            Modifier.weight(1f)
                        )
                    }
                }
            }
            Text(
                "Регистрация до ${tournament.registrationDeadline.toTournamentDateTime()} • Площадок: ${tournament.courtsCount}",
                style = MaterialTheme.typography.bodySmall,
                color = SportMatchColors.Muted
            )

            if (isOwner && tournament.status == TournamentStatus.DRAFT) {
                Button(
                    onClick = onStart,
                    enabled = tournament.teamNames.size >= 2 && !isScheduling,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (tournament.teamNames.size >= (tournament.teamsCount ?: Int.MAX_VALUE)) {
                            "Запустить турнир и сформировать пары"
                        } else {
                            "Запустить турнир сейчас (${tournament.teamNames.size} из ${tournament.teamsCount})"
                        }
                    )
                }
            }
            if (isOwner && TournamentEngine.canStartPlayoffStage(tournament)) {
                Button(onClick = onStartPlayoff, enabled = !isScheduling, modifier = Modifier.fillMaxWidth()) {
                    Text("Сформировать плей-офф по таблице")
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, background: Color, foreground: Color, dot: Boolean = false) {
    Surface(color = background, shape = CircleShape) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(foreground, CircleShape)
                )
            }
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = foreground,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = SportMatchColors.Muted)
        Text(value, fontWeight = FontWeight.Bold)
    }
}

private fun String?.toTournamentDateTime(): String {
    if (this.isNullOrBlank()) return "—"
    return try {
        OffsetDateTime.parse(this)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
    } catch (_: DateTimeParseException) {
        this
    }
}

private fun String?.toTournamentDate(): String {
    if (this.isNullOrBlank()) return "—"
    return try {
        OffsetDateTime.parse(this)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
    } catch (_: DateTimeParseException) {
        this
    }
}

private fun prizeText(value: String?, currency: String): String = when {
    value.isNullOrBlank() -> "—"
    value.any(Char::isLetter) -> value
    else -> "$value $currency"
}

@Composable
private fun PrizeBlock(tournament: Tournament) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val topPrizes = listOf(tournament.prize1st, tournament.prize2nd, tournament.prize3rd)
            val total = topPrizes.mapNotNull { prize ->
                prize?.filter(Char::isDigit)?.toDoubleOrNull()
            }.takeIf { it.size == 3 }?.sum()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🏆 ПРИЗОВОЙ ФОНД ТУРНИРА", style = MaterialTheme.typography.titleSmall)
                Text(
                    total?.let { formatAmount(it, tournament.currency) }
                        ?: prizeText(tournament.prizeTotal, tournament.currency),
                    style = MaterialTheme.typography.titleMedium,
                    color = SportMatchColors.EmeraldDark,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            if (tournament.prizeMode == PrizeMode.TOP3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "🥇 1 место" to tournament.prize1st,
                        "🥈 2 место" to tournament.prize2nd,
                        "🥉 3 место" to tournament.prize3rd
                    ).forEach { (label, value) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = Color.White,
                            shape = RoundedCornerShape(18.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD1FAE5))
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium)
                                Text(
                                    prizeText(value, tournament.currency),
                                    fontWeight = FontWeight.Bold,
                                    color = SportMatchColors.EmeraldDark
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Победителю / общий фонд:")
                    Text(prizeText(tournament.prizeTotal, tournament.currency), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SlotsGrid(tournament: Tournament, canPick: Boolean, onPick: (Int) -> Unit) {
    val slots = tournament.teamSlots.orEmpty()
    if (slots.isEmpty()) return
    val half = (slots.size + 1) / 2
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("СЛОТЫ КОМАНД", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = SportMatchColors.Muted)
        if (canPick && tournament.isRegistrationOpen) {
            Text(
                "Нажмите на свободный слот, чтобы заявить команду.",
                style = MaterialTheme.typography.bodySmall,
                color = SportMatchColors.EmeraldDark
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(slots.take(half), slots.drop(half)).forEach { column ->
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    column.forEach { slot ->
                        val name = slot.teamName?.takeIf { it.isNotBlank() }
                        val pending = name == null && slot.reserved
                        val pendingName = slot.pendingTeam?.takeIf { it.isNotBlank() }
                        val pickable = slot.isFree && canPick && tournament.isRegistrationOpen
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = pickable) { onPick(slot.number) },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = when {
                                    name != null -> Color(0xFFD1FAE5)
                                    pending -> Color(0xFFFFFBEB)
                                    else -> SportMatchColors.Card
                                }
                            )
                        ) {
                            Text(
                                text = "${slot.number}. " + when {
                                    name != null -> name
                                    pending -> "${pendingName ?: "Заявка"} — на проверке"
                                    else -> "Свободно"
                                },
                                modifier = Modifier.padding(14.dp),
                                fontWeight = if (slot.isFree) FontWeight.Normal else FontWeight.Bold,
                                color = when {
                                    name != null -> SportMatchColors.Ink
                                    pending -> Color(0xFF92400E)
                                    pickable -> SportMatchColors.EmeraldDark
                                    else -> SportMatchColors.Muted
                                },
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamRostersSection(
    tournament: Tournament,
    registrations: List<TournamentRegistration>
) {
    val tournamentId = tournament.id ?: return
    val approved = registrations.filter {
        it.tournamentId == tournamentId && it.isApproved && it.squadPlayers.isNotEmpty()
    }
    if (approved.isEmpty()) return

    val registrationsById = approved.associateBy { it.id }
    val usedRegistrationIds = mutableSetOf<String>()
    val orderedRegistrations = buildList {
        tournament.teamSlots.orEmpty().forEach { slot ->
            val teamName = slot.teamName?.takeIf(String::isNotBlank) ?: return@forEach
            val registration = slot.registrationId?.let(registrationsById::get)
                ?: approved.firstOrNull {
                    it.id !in usedRegistrationIds && it.teamName.equals(teamName, ignoreCase = true)
                }
            if (registration != null && usedRegistrationIds.add(registration.id)) {
                add(registration)
            }
        }
        approved.filterNot { it.id in usedRegistrationIds }
            .sortedBy { it.slotNumber ?: Int.MAX_VALUE }
            .forEach(::add)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "СОСТАВЫ КОМАНД",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = SportMatchColors.Muted
        )
        orderedRegistrations.forEach { registration ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(registration.teamName, fontWeight = FontWeight.Bold)
                    Text(
                        registration.squadPlayers.joinToString(", "),
                        color = SportMatchColors.Muted
                    )
                }
            }
        }
    }
}

private fun LazyListScope.tableTab(tournament: Tournament) {
    item(key = "table") {
        if (tournament.format == TournamentFormat.KNOCKOUT) {
            Text(
                "В формате «Плей-офф» турнирная таблица не ведётся. Смотрите сетку на вкладке «Плей-офф».",
                color = SportMatchColors.Muted
            )
            return@item
        }
        val teams = tournament.teamNames
        if (teams.isEmpty()) {
            Text("Команды ещё не заявлены.", color = SportMatchColors.Muted)
            return@item
        }
        val standings = TournamentEngine.standings(teams, tournament.matches)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ТУРНИРНАЯ ТАБЛИЦА", fontWeight = FontWeight.ExtraBold)
                    if (tournament.format == TournamentFormat.GROUPS_KNOCKOUT) {
                        Text("Топ-4 → Плей-офф", color = SportMatchColors.EmeraldDark, fontWeight = FontWeight.Bold)
                    }
                }
                TableRow(listOf("№", "КОМАНДА", "И", "В", "Н", "П", "РМ", "О"), header = true)
                standings.forEachIndexed { index, row ->
                    val diff = row.goalDifference
                    TableRow(
                        listOf(
                            "${index + 1}", row.team, "${row.played}", "${row.wins}", "${row.draws}",
                            "${row.losses}", if (diff > 0) "+$diff" else "$diff", "${row.points}"
                        ),
                        header = false,
                        highlight = index < 4 && tournament.format == TournamentFormat.GROUPS_KNOCKOUT
                    )
                }
            }
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean, highlight: Boolean = false) {
    val weights = listOf(0.6f, 3f, 0.8f, 0.8f, 0.8f, 0.8f, 1.2f, 0.9f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (header) Color(0xFFF8FAFC) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        cells.forEachIndexed { index, text ->
            val color = when {
                header -> SportMatchColors.Muted
                index == 3 -> SportMatchColors.EmeraldDark
                index == 5 -> Color(0xFFE11D48)
                index == 0 || index == 2 || index == 4 || index == 6 -> SportMatchColors.Muted
                else -> SportMatchColors.Ink
            }
            if (index == 0 && !header) {
                Box(
                    modifier = Modifier.weight(weights[0]),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(
                                if (highlight) SportMatchColors.Emerald else Color(0xFFE2E8F0),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text,
                            color = if (highlight) Color.White else SportMatchColors.Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            } else {
                Text(
                    text = text,
                    modifier = Modifier.weight(weights[index]),
                    textAlign = if (index == 1) TextAlign.Start else TextAlign.Center,
                    fontSize = if (header) 11.sp else 14.sp,
                    fontWeight = if (header || index == 1 || index == 7) FontWeight.Bold else FontWeight.Medium,
                    color = color,
                    maxLines = 1
                )
            }
        }
    }
}

private fun LazyListScope.matchesTab(
    tournament: Tournament,
    isOwner: Boolean,
    onMatchClick: (TournamentMatch) -> Unit
) {
    if (tournament.matches.isEmpty()) {
        item(key = "matches-empty") {
            Text(
                if (tournament.format == TournamentFormat.KNOCKOUT) {
                    "В формате «Плей-офф» матчи смотрите на вкладке «Плей-офф»."
                } else {
                    "Расписание появится после запуска турнира."
                },
                color = SportMatchColors.Muted
            )
        }
        return
    }
    if (isOwner && tournament.status == TournamentStatus.ACTIVE) {
        item(key = "matches-hint") {
            Text(
                "Нажмите на матч, чтобы ввести счёт. Таблица пересчитается автоматически.",
                style = MaterialTheme.typography.bodySmall,
                color = SportMatchColors.EmeraldDark
            )
        }
    }
    items(tournament.matches, key = { "match-${it.id}" }) { match ->
        MatchCard(
            match = match,
            clickable = isOwner && tournament.status == TournamentStatus.ACTIVE,
            onClick = { onMatchClick(match) }
        )
    }
}

private fun LazyListScope.playoffTab(
    tournament: Tournament,
    isOwner: Boolean,
    onMatchClick: (TournamentMatch) -> Unit
) {
    val rounds: List<PlayoffRound>? = tournament.playoffBracket
    if (rounds == null) {
        item(key = "playoff-empty") {
            Text(
                if (tournament.format == TournamentFormat.GROUPS_KNOCKOUT) {
                    "Плей-офф формируется после завершения всех матчей группового этапа."
                } else {
                    "Сетка появится после запуска турнира."
                },
                color = SportMatchColors.Muted
            )
        }
        return
    }
    TournamentEngine.champion(rounds)?.let { champion ->
        item(key = "champion") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFFD1FAE5))
            ) {
                Text(
                    "🏆 Чемпион: $champion",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
    rounds.forEach { round ->
        item(key = "round-${round.name}") {
            Text(
                round.name.uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = SportMatchColors.Muted
            )
        }
        items(round.matches, key = { "po-${it.id}" }) { match ->
            MatchCard(
                match = match,
                clickable = isOwner && tournament.status == TournamentStatus.ACTIVE &&
                    !match.bye && match.teamA != null && match.teamB != null,
                onClick = { onMatchClick(match) }
            )
        }
    }
}

@Composable
private fun MatchCard(match: TournamentMatch, clickable: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().let { if (clickable) it.clickable(onClick = onClick) else it },
        colors = CardDefaults.cardColors(containerColor = SportMatchColors.Card)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(match.round, style = MaterialTheme.typography.labelLarge, color = SportMatchColors.Muted)
                Text(
                    if (match.scoreA != null && match.scoreB != null) "Завершён" else "Ожидается",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (match.scoreA != null && match.scoreB != null) SportMatchColors.Muted
                    else Color(0xFFB45309),
                    fontWeight = FontWeight.Bold
                )
            }
            if (match.bye) {
                Text("${match.teamA} проходит дальше без соперника", fontWeight = FontWeight.Bold)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        match.teamA ?: "Ожидается",
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                        fontWeight = FontWeight.Bold
                    )
                    val hasScore = match.scoreA != null && match.scoreB != null
                    Surface(
                        color = if (hasScore) SportMatchColors.Ink else Color(0xFFEDEAF2),
                        shape = CircleShape
                    ) {
                        Text(
                            if (hasScore) "${match.scoreA} : ${match.scoreB}" else "— : —",
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (hasScore) Color.White else SportMatchColors.Muted
                        )
                    }
                    Text(
                        match.teamB ?: "Ожидается",
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
