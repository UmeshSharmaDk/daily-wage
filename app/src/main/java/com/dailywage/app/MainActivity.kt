@file:OptIn(ExperimentalMaterial3Api::class)

package com.dailywage.app

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(File(filesDir, "data.json")) { assets.open("seed.json").bufferedReader().readText() }
        setContent { MaterialTheme(colorScheme = Colors) { App(store) } }
    }
}

// One flat accent for primary actions; status colours only mark attendance.
private val Colors = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E3A8A),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFF8FAFC),
    surfaceContainerLow = Color.White,
    outlineVariant = Color(0xFFE2E8F0),
)
private val PresentColor = Color(0xFF15803D)
private val HalfColor = Color(0xFFB45309)
private val AbsentColor = Color(0xFFB91C1C)
private val MarkOptions = listOf(Triple(PRESENT, "Present", PresentColor), Triple(HALF, "Half day", HalfColor), Triple(ABSENT, "Absent", AbsentColor))

sealed interface Screen {
    data object Works : Screen
    data object Roles : Screen
    data class WorkPage(val id: String) : Screen
    data class WorkerPage(val workId: String, val workerId: String) : Screen
}

@Composable
fun App(s: Store) {
    var screen by remember { mutableStateOf<Screen>(Screen.Works) }
    BackHandler(screen != Screen.Works) {
        screen = (screen as? Screen.WorkerPage)?.let { Screen.WorkPage(it.workId) } ?: Screen.Works
    }
    when (val c = screen) {
        Screen.Works -> WorksScreen(s, open = { screen = Screen.WorkPage(it) }, roles = { screen = Screen.Roles })
        Screen.Roles -> RolesScreen(s) { screen = Screen.Works }
        is Screen.WorkPage -> WorkScreen(s, c.id, back = { screen = Screen.Works }) { screen = Screen.WorkerPage(c.id, it) }
        is Screen.WorkerPage -> WorkerScreen(s, c.workId, c.workerId) { screen = Screen.WorkPage(c.workId) }
    }
}

// ---- period labels: every figure says what dates it covers ----

private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val shortDay = DateTimeFormatter.ofPattern("d MMM")
private val longDay = DateTimeFormatter.ofPattern("d MMM yyyy")

/** "19 Nov 2025 to 28 Nov 2026" from ISO dates, or "no days marked yet". */
fun period(days: Collection<String>): String {
    if (days.isEmpty()) return "no days marked yet"
    return "${LocalDate.parse(days.min()).format(longDay)} to ${LocalDate.parse(days.max()).format(longDay)}"
}

/** "1 Nov to 30 Nov 2026" for a "2026-11" month key. */
fun monthPeriod(month: String): String {
    val ym = YearMonth.parse(month)
    return "${ym.atDay(1).format(shortDay)} to ${ym.atEndOfMonth().format(longDay)}"
}

// ---- screens ----

@Composable
fun WorksScreen(s: Store, open: (String) -> Unit, roles: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val month = LocalDate.now().toString().take(7)
    Page("Works", back = null, actions = { TextButton(roles) { Text("Roles & wages") } }, fab = "Add work" to { adding = true }) {
        if (s.works.isEmpty()) Empty("No works yet. Tap Add work to start one.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            items(s.works, key = { it.id }) { w ->
                OutlinedCard(Modifier.fillMaxWidth().clickable { open(w.id) }, colors = CardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(w.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Muted("${w.workers.size} workers")
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Stat("Total payable", w.payable(s.roles).money(), big = true, modifier = Modifier.weight(1f))
                            Stat(monthPeriod(month), w.payable(s.roles, month).money())
                        }
                        Muted(period(w.workers.flatMap { it.marks.keys }))
                    }
                }
            }
        }
    }
    if (adding) NameDialog("New work", "Add work", "", { adding = false }) { s.saveWorks(s.works + Work(newId(), it)); adding = false }
}

@Composable
fun WorkScreen(s: Store, id: String, back: () -> Unit, openWorker: (String) -> Unit) {
    val work = s.works.find { it.id == id } ?: return
    var date by remember { mutableStateOf(LocalDate.now()) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val day = date.toString()
    val month = day.take(7)
    val today = work.workers.mapNotNull { it.marks[day] }

    Page(work.name, back, actions = {
        IconButton({ renaming = true }) { Icon(Icons.Default.Edit, "Rename work") }
        IconButton({ deleting = true }) { Icon(Icons.Default.Delete, "Delete work") }
    }, fab = "Add worker" to { adding = true }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = CardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Stat("Total payable · ${period(work.workers.flatMap { it.marks.keys })}", work.payable(s.roles).money(), big = true)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Stat(monthPeriod(month), work.payable(s.roles, month).money(), modifier = Modifier.weight(1f))
                            Stat("Marked on ${date.format(shortDay)}",
                                "${today.count { it == PRESENT }} P · ${today.count { it == HALF }} H · ${today.count { it == ABSENT }} A")
                        }
                    }
                }
            }
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = CardColors()) {
                    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ date = date.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day") }
                        TextButton({
                            DatePickerDialog(ctx, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) },
                                date.year, date.monthValue - 1, date.dayOfMonth).show()
                        }, Modifier.weight(1f)) { Text(date.format(dayFmt), style = MaterialTheme.typography.titleMedium) }
                        IconButton({ date = date.plusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day") }
                    }
                }
            }
            if (work.workers.isNotEmpty()) item {
                OutlinedButton(
                    { s.updateWork(id) { w -> w.copy(workers = w.workers.map { if (it.marks[day] == null) it.mark(day, PRESENT) else it }) } },
                    Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    enabled = today.size < work.workers.size,
                ) { Text(if (today.size < work.workers.size) "Mark everyone else present" else "Everyone is marked for this day") }
            } else item { Empty("No workers yet. Tap Add worker.") }
            items(work.workers, key = { it.id }) { k ->
                WorkerCard(k, s.roles, day, month, open = { openWorker(k.id) }) { m ->
                    s.updateWorker(id, k.id) { it.mark(day, if (it.marks[day] == m) null else m) }
                }
            }
        }
    }

    if (adding) WorkerDialog(s.roles, null, { adding = false }) { name, role ->
        s.updateWork(id) { it.copy(workers = it.workers + Worker(newId(), name, role)) }; adding = false
    }
    if (renaming) NameDialog("Rename work", "Rename work", work.name, { renaming = false }) { n ->
        s.updateWork(id) { it.copy(name = n) }; renaming = false
    }
    if (deleting) ConfirmDialog("Delete ${work.name} and all its attendance?", "Delete work", { deleting = false }) {
        s.saveWorks(s.works.filter { it.id != id }); back()
    }
}

@Composable
fun WorkerCard(k: Worker, roles: List<Role>, day: String, month: String, open: () -> Unit, onMark: (String) -> Unit) {
    val rate = roles.find { it.name == k.role }?.wage ?: 0.0
    OutlinedCard(Modifier.fillMaxWidth(), colors = CardColors()) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = open).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(k.name)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(k.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Muted("${k.role} · ${rate.money()}/day")
                }
                Column(horizontalAlignment = Alignment.End) {
                    Muted("Payable")
                    Text(k.wage(roles).money(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            Muted("${k.days().fmt()} days in all · ${k.days(month).fmt()} days, ${k.wage(roles, month).money()} in ${YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMM"))}")
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                MarkOptions.forEachIndexed { i, (m, label, color) ->
                    SegmentedButton(
                        selected = k.marks[day] == m,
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
    }
}

@Composable
fun WorkerScreen(s: Store, workId: String, workerId: String, back: () -> Unit) {
    val k = s.works.find { it.id == workId }?.workers?.find { it.id == workerId } ?: return
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val rate = s.roles.find { it.name == k.role }?.wage ?: 0.0
    val months = k.marks.keys.map { it.take(7) }.distinct().sortedDescending()

    Page(k.name, back, actions = {
        IconButton({ editing = true }) { Icon(Icons.Default.Edit, "Edit worker") }
        IconButton({ deleting = true }) { Icon(Icons.Default.Delete, "Delete worker") }
    }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = CardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Stat("Total payable · ${period(k.marks.keys)}", k.wage(s.roles).money(), big = true)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Stat("Days worked", k.days().fmt(), modifier = Modifier.weight(1f))
                            Stat("Rate · ${k.role}", "${rate.money()}/day")
                        }
                        Spacer(Modifier.height(8.dp))
                        Muted("Present ${k.count(PRESENT)} · Half day ${k.count(HALF)} · Absent ${k.count(ABSENT)}")
                    }
                }
            }
            if (months.isEmpty()) item { Empty("No attendance marked yet.") }
            items(months) { m ->
                OutlinedCard(Modifier.fillMaxWidth(), colors = CardColors()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(monthPeriod(m), style = MaterialTheme.typography.titleMedium)
                            Muted("Present ${k.count(PRESENT, m)} · Half ${k.count(HALF, m)} · Absent ${k.count(ABSENT, m)}")
                        }
                        Text(k.wage(s.roles, m).money(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (editing) WorkerDialog(s.roles, k, { editing = false }) { n, r ->
        s.updateWorker(workId, workerId) { it.copy(name = n, role = r) }; editing = false
    }
    if (deleting) ConfirmDialog("Delete ${k.name} and their attendance?", "Delete worker", { deleting = false }) {
        s.updateWork(workId) { w -> w.copy(workers = w.workers.filter { it.id != workerId }) }; back()
    }
}

@Composable
fun RolesScreen(s: Store, back: () -> Unit) {
    var editing by remember { mutableStateOf<Role?>(null) }
    var adding by remember { mutableStateOf(false) }
    Page("Roles & daily wages", back, fab = "Add role" to { adding = true }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            items(s.roles, key = { it.name }) { r ->
                val count = s.works.sumOf { w -> w.workers.count { it.role == r.name } }
                OutlinedCard(Modifier.fillMaxWidth().clickable { editing = r }, colors = CardColors()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Muted("$count workers")
                        }
                        Text("${r.wage.money()}/day", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
    val names = s.roles.map { it.name }.toSet()
    if (adding) RoleDialog(null, names, { adding = false }) { s.saveRole(null, it); adding = false }
    editing?.let { r -> RoleDialog(r, names - r.name, { editing = null }) { s.saveRole(r.name, it); editing = null } }
}

// ---- shared pieces ----

private val ListPadding = PaddingValues(top = 4.dp, bottom = 96.dp) // room above the floating button

@Composable
private fun CardColors() = CardDefaults.outlinedCardColors(containerColor = Color.White)

@Composable
fun Stat(label: String, value: String, big: Boolean = false, modifier: Modifier = Modifier) {
    Column(modifier) {
        Muted(label)
        Text(value, style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Avatar(name: String) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Text(initials, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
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
fun ConfirmDialog(message: String, action: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(message) },
        confirmButton = { PrimaryButton(action, null, onOk) },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** The one filled button in a dialog. A disabled button shows why instead of its action. */
@Composable
fun PrimaryButton(action: String, disabledReason: String?, onClick: () -> Unit) {
    Button(onClick, Modifier.heightIn(min = 44.dp), enabled = disabledReason == null) { Text(disabledReason ?: action) }
}
