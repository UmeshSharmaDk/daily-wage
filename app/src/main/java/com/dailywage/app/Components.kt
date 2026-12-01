@file:OptIn(ExperimentalMaterial3Api::class)

package com.dailywage.app

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs

// ---- look ----

val AppColors = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E3A8A),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFF8FAFC),
    outlineVariant = Color(0xFFE2E8F0),
)
val PresentColor = Color(0xFF15803D)
val HalfColor = Color(0xFFB45309)
val AbsentColor = Color(0xFFB91C1C)
val MarkOptions = listOf(Triple(PRESENT, "Present", PresentColor), Triple(HALF, "Half day", HalfColor), Triple(ABSENT, "Absent", AbsentColor))

val ListPadding = PaddingValues(top = 4.dp, bottom = 96.dp) // room above the floating button

@Composable
fun cardColors() = CardDefaults.outlinedCardColors(containerColor = Color.White)

// ---- dates and money labels: every figure says what it covers ----

val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
val shortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")
val longDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
val monthName: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")

/** "19 Nov 2025 to 28 Nov 2026" from ISO dates, or "nothing recorded yet". */
fun period(days: Collection<String>): String {
    if (days.isEmpty()) return "nothing recorded yet"
    return "${LocalDate.parse(days.min()).format(longDay)} to ${LocalDate.parse(days.max()).format(longDay)}"
}

/** "1 Nov to 30 Nov 2026" for a "2026-11" month key. */
fun monthPeriod(month: String): String {
    val ym = YearMonth.parse(month)
    return "${ym.atDay(1).format(shortDay)} to ${ym.atEndOfMonth().format(longDay)}"
}

/** Every date a worker has a mark or a payment on. */
fun Worker.dates() = marks.keys + payments.map { it.date }

/** A negative balance means the worker was paid ahead of what they've earned. */
fun balanceLabel(b: Double) = if (b < 0) "Paid ahead" else "Balance due"
fun Double.balanceMoney() = abs(this).money()

fun pickDate(ctx: Context, date: LocalDate, onPick: (LocalDate) -> Unit) =
    DatePickerDialog(ctx, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) }, date.year, date.monthValue - 1, date.dayOfMonth).show()

// ---- building blocks ----

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, big: Boolean = false, color: Color = Color.Unspecified) {
    Column(modifier) {
        Muted(label)
        Text(value, style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun SectionTitle(text: String) {
    Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Avatar(name: String) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Text(initials, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** Small count tile: coloured number, label under it. */
@Composable
fun Tile(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    OutlinedCard(modifier, colors = cardColors()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
            Muted(label)
        }
    }
}

/** Present / Half day / Absent as one full-text switch. Tapping the chosen one again clears it. */
@Composable
fun MarkSelector(selected: String?, onMark: (String) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        MarkOptions.forEachIndexed { i, (m, label, color) ->
            SegmentedButton(
                selected = selected == m,
                onClick = { onMark(m) },
                shape = SegmentedButtonDefaults.itemShape(i, MarkOptions.size),
                modifier = Modifier.heightIn(min = 44.dp),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = color.copy(alpha = 0.12f),
                    activeContentColor = color,
                    activeBorderColor = color,
                ),
                icon = {},
            ) { Text(label, maxLines = 1) }
        }
    }
}

@Composable
fun MonthBar(month: YearMonth, onChange: (YearMonth) -> Unit) {
    val now = YearMonth.now()
    OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onChange(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
            Text(
                (if (month == now) "This month · " else "") + month.format(monthName),
                Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
            )
            IconButton({ onChange(month.plusMonths(1)) }, enabled = month < now) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month")
            }
        }
    }
}

@Composable
fun Page(
    title: String,
    back: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    fab: Pair<String, () -> Unit>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { if (back != null) IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (fab != null) ExtendedFloatingActionButton(
                onClick = fab.second,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(fab.first) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad -> Column(Modifier.padding(pad).padding(horizontal = 16.dp).fillMaxSize(), content = content) }
}

// ---- dialogs ----

/** The one filled button in a dialog. A disabled button shows why instead of its action. */
@Composable
fun PrimaryButton(action: String, disabledReason: String?, onClick: () -> Unit) {
    Button(onClick, Modifier.heightIn(min = 44.dp), enabled = disabledReason == null) { Text(disabledReason ?: action) }
}

@Composable
fun NameDialog(title: String, action: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { PrimaryButton(action, if (name.isBlank()) "Enter a name first" else null) { onOk(name.trim()) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun WorkerDialog(roles: List<Role>, initial: Worker?, onDismiss: () -> Unit, onOk: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var role by remember { mutableStateOf(initial?.role ?: roles.firstOrNull()?.name ?: "") }
    var open by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add worker" else "Edit worker") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                Spacer(Modifier.height(12.dp))
                Muted("Role")
                Box {
                    OutlinedButton({ open = true }, Modifier.heightIn(min = 44.dp)) {
                        Text(roles.find { it.name == role }?.let { "${it.name} · ${it.wage.money()}/day" } ?: "Choose role")
                    }
                    DropdownMenu(open, { open = false }) {
                        roles.forEach { r ->
                            DropdownMenuItem(text = { Text("${r.name} · ${r.wage.money()}/day") }, onClick = { role = r.name; open = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            val reason = when { name.isBlank() -> "Enter the worker's name first"; role.isEmpty() -> "Add a role first"; else -> null }
            PrimaryButton(if (initial == null) "Add worker" else "Save worker", reason) { onOk(name.trim(), role) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun RoleDialog(initial: Role?, taken: Set<String>, onDismiss: () -> Unit, onOk: (Role) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var wage by remember { mutableStateOf(initial?.wage?.fmt() ?: "") }
    val w = wage.toDoubleOrNull()
    val dup = name.trim() in taken
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add role" else "Edit role") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Role") }, singleLine = true,
                    isError = dup, supportingText = { if (dup) Text("Role already exists") })
                OutlinedTextField(wage, { wage = it }, label = { Text("Daily wage (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = {
            val reason = when {
                name.isBlank() -> "Name the role first"
                dup -> "That role already exists"
                w == null || w < 0 -> "Enter the daily wage first"
                else -> null
            }
            PrimaryButton(if (initial == null) "Add role" else "Save role", reason) { onOk(Role(name.trim(), w!!)) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun PaymentDialog(worker: Worker, roles: List<Role>, onDismiss: () -> Unit, onOk: (Payment) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    val ctx = LocalContext.current
    val a = amount.toDoubleOrNull()
    val bal = worker.balance(roles)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Payment to ${worker.name}") },
        text = {
            Column {
                Muted("${balanceLabel(bal)}: ${bal.balanceMoney()}")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (bal > 0) TextButton({ amount = bal.fmt() }) { Text("Pay full balance (${bal.money()})") }
                OutlinedButton({ pickDate(ctx, date) { date = it } }, Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                    Text("Date: ${date.format(dayFmt)}")
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            PrimaryButton("Save payment", if (a == null || a <= 0) "Enter the amount first" else null) {
                onOk(Payment(newId(), date.toString(), a!!, note.trim()))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(message: String, action: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(message) },
        confirmButton = { PrimaryButton(action, null, onOk) },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
