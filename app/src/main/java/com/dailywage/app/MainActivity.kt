@file:OptIn(ExperimentalMaterial3Api::class)

package com.dailywage.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(File(filesDir, "data.json")) { assets.open("seed.json").bufferedReader().readText() }
        setContent { MaterialTheme(colorScheme = AppColors) { App(store) } }
    }
}

sealed interface Screen {
    data object Works : Screen
    data object Overview : Screen
    data object Roles : Screen
    data class WorkPage(val id: String) : Screen
    data class WorkerPage(val workId: String, val workerId: String) : Screen
}

@Composable
fun App(s: Store) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Works) }
    val go: (Screen) -> Unit = { stack.add(it) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(stack.size > 1, back)
    val ctx = LocalContext.current
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    LaunchedEffect(Unit) { update = Updater.check(ctx) } // once per launch
    when (val c = stack.last()) {
        Screen.Works -> WorksScreen(s, go, update)
        Screen.Overview -> OverviewScreen(s, back, go)
        Screen.Roles -> RolesScreen(s, back)
        is Screen.WorkPage -> WorkScreen(s, c.id, back, go)
        is Screen.WorkerPage -> WorkerScreen(s, c.workId, c.workerId, back)
    }
}

// ---- works list ----

@Composable
fun WorksScreen(s: Store, go: (Screen) -> Unit, update: Updater.Release?) {
    var adding by remember { mutableStateOf(false) }
    val month = LocalDate.now().toString().take(7)
    Page("Works", back = null, actions = { TextButton({ go(Screen.Roles) }) { Text("Roles & wages") } }, fab = "Add work" to { adding = true }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            if (update != null) item { UpdateBanner(update) }
            if (s.works.isEmpty()) item { Empty("No works yet. Tap Add work to start one.") }
            else item {
                val bal = s.works.sumOf { it.balance(s.roles) }
                OutlinedCard(Modifier.fillMaxWidth().clickable { go(Screen.Overview) }, colors = cardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Stat("${balanceLabel(bal)} · all works", bal.balanceMoney(), big = true)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Stat("Earned", s.works.sumOf { it.earned(s.roles) }.money(), Modifier.weight(1f))
                            Stat("Paid", s.works.sumOf { it.paid() }.money(), Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Open complete overview", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            items(s.works, key = { it.id }) { w ->
                val bal = w.balance(s.roles)
                OutlinedCard(Modifier.fillMaxWidth().clickable { go(Screen.WorkPage(w.id)) }, colors = cardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(w.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Muted("${w.workers.size} workers")
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Stat(balanceLabel(bal), bal.balanceMoney(), Modifier.weight(1f))
                            Stat("Earned · ${YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMM"))}", w.earned(s.roles, month).money(), Modifier.weight(1f))
                        }
                        Muted("Earned ${w.earned(s.roles).money()} · Paid ${w.paid().money()} · ${period(w.workers.flatMap { it.dates() })}")
                    }
                }
            }
        }
    }
    if (adding) NameDialog("New work", "Add work", "", { adding = false }) { s.saveWorks(s.works + Work(newId(), it)); adding = false }
}

// ---- complete overview across every work ----

@Composable
fun OverviewScreen(s: Store, back: () -> Unit, go: (Screen) -> Unit) {
    var month by remember { mutableStateOf<YearMonth?>(null) } // null = all time
    val p = month?.toString() ?: ""
    val all = s.works.flatMap { w -> w.workers.map { w to it } }
    val workers = all.map { it.second }
    val periodLabel = month?.let { monthPeriod(it.toString()) } ?: period(workers.flatMap { it.dates() })
    val bal = s.works.sumOf { it.balance(s.roles) }

    Page("Complete overview", back) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(month == null, { month = null }, SegmentedButtonDefaults.itemShape(0, 2), Modifier.heightIn(min = 44.dp)) { Text("All time") }
                    SegmentedButton(month != null, { if (month == null) month = YearMonth.now() }, SegmentedButtonDefaults.itemShape(1, 2), Modifier.heightIn(min = 44.dp)) { Text("By month") }
                }
            }
            month?.let { m -> item { MonthBar(m) { month = it } } }
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Stat("${balanceLabel(bal)} · all works, all time", bal.balanceMoney(), big = true)
                        Spacer(Modifier.height(12.dp))
                        Muted(periodLabel)
                        Row {
                            Stat("Earned", s.works.sumOf { it.earned(s.roles, p) }.money(), Modifier.weight(1f))
                            Stat("Paid", s.works.sumOf { it.paid(p) }.money(), Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile(workers.sumOf { it.count(PRESENT, p) }.toString(), "Present", PresentColor, Modifier.weight(1f))
                    Tile(workers.sumOf { it.count(HALF, p) }.toString(), "Half day", HalfColor, Modifier.weight(1f))
                    Tile(workers.sumOf { it.count(ABSENT, p) }.toString(), "Absent", AbsentColor, Modifier.weight(1f))
                    Tile(workers.size.toString(), "Workers", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
            }
            item { SectionTitle("Works") }
            items(s.works, key = { it.id }) { w ->
                val wb = w.balance(s.roles)
                OutlinedCard(Modifier.fillMaxWidth().clickable { go(Screen.WorkPage(w.id)) }, colors = cardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(w.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Stat("Earned", w.earned(s.roles, p).money(), Modifier.weight(1f))
                            Stat("Paid", w.paid(p).money(), Modifier.weight(1f))
                            Stat(balanceLabel(wb), wb.balanceMoney(), Modifier.weight(1f))
                        }
                    }
                }
            }
            item { SectionTitle("Balance due by worker") }
            items(all.sortedByDescending { it.second.balance(s.roles) }, key = { it.second.id }) { (w, k) ->
                val kb = k.balance(s.roles)
                OutlinedCard(Modifier.fillMaxWidth().clickable { go(Screen.WorkerPage(w.id, k.id)) }, colors = cardColors()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(k.name)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(k.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Muted("${w.name} · Earned ${k.wage(s.roles, p).money()} · Paid ${k.paid(p).money()}")
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Muted(balanceLabel(kb))
                            Text(kb.balanceMoney(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// ---- one work: daily attendance ----

@Composable
fun WorkScreen(s: Store, id: String, back: () -> Unit, go: (Screen) -> Unit) {
    val work = s.works.find { it.id == id } ?: return
    var date by remember { mutableStateOf(LocalDate.now()) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val day = date.toString()
    val month = day.take(7)
    val today = work.workers.mapNotNull { it.marks[day] }
    val bal = work.balance(s.roles)

    Page(work.name, back, actions = {
        IconButton({ renaming = true }) { Icon(Icons.Default.Edit, "Rename work") }
        IconButton({ deleting = true }) { Icon(Icons.Default.Delete, "Delete work") }
    }, fab = "Add worker" to { adding = true }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Stat("${balanceLabel(bal)} · ${period(work.workers.flatMap { it.dates() })}", bal.balanceMoney(), big = true)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Stat("Earned", work.earned(s.roles).money(), Modifier.weight(1f))
                            Stat("Paid", work.paid().money(), Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Stat(monthPeriod(month), work.earned(s.roles, month).money(), Modifier.weight(1f))
                            Stat("Marked on ${date.format(shortDay)}",
                                "${today.count { it == PRESENT }} P · ${today.count { it == HALF }} H · ${today.count { it == ABSENT }} A",
                                Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
                    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ date = date.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day") }
                        TextButton({ pickDate(ctx, date) { date = it } }, Modifier.weight(1f)) {
                            Text(date.format(dayFmt), style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton({ date = date.plusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day") }
                    }
                }
            }
            if (work.workers.isEmpty()) item { Empty("No workers yet. Tap Add worker.") }
            else item {
                val left = work.workers.size - today.size
                OutlinedButton(
                    { s.updateWork(id) { w -> w.copy(workers = w.workers.map { if (it.marks[day] == null) it.mark(day, PRESENT) else it }) } },
                    Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    enabled = left > 0,
                ) { Text(if (left > 0) "Mark the other $left present" else "Everyone is marked for this day") }
            }
            items(work.workers, key = { it.id }) { k ->
                WorkerCard(k, s.roles, day, month, open = { go(Screen.WorkerPage(id, k.id)) }) { m ->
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
    if (deleting) ConfirmDialog("Delete ${work.name} with all its attendance and payments?", "Delete work", { deleting = false }) {
        s.saveWorks(s.works.filter { it.id != id }); back()
    }
}

@Composable
fun WorkerCard(k: Worker, roles: List<Role>, day: String, month: String, open: () -> Unit, onMark: (String) -> Unit) {
    val rate = roles.find { it.name == k.role }?.wage ?: 0.0
    val bal = k.balance(roles)
    OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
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
                    Muted(balanceLabel(bal))
                    Text(bal.balanceMoney(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            Muted("Earned ${k.wage(roles).money()} · Paid ${k.paid().money()} · ${k.days(month).fmt()} days in ${YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMM"))}")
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

// ---- one worker: month sheet and payments ----

private val dayNum = DateTimeFormatter.ofPattern("dd")
private val weekday = DateTimeFormatter.ofPattern("EEE")

@Composable
fun WorkerScreen(s: Store, workId: String, workerId: String, back: () -> Unit) {
    val k = s.works.find { it.id == workId }?.workers?.find { it.id == workerId } ?: return
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Payment?>(null) }
    val rate = s.roles.find { it.name == k.role }?.wage ?: 0.0
    val m = month.toString()
    val bal = k.balance(s.roles)
    val today = LocalDate.now()
    val days = (1..month.lengthOfMonth()).map { month.atDay(it) }.filter { !it.isAfter(today) }
    val monthPayments = k.payments.filter { it.date.startsWith(m) }.sortedByDescending { it.date }

    Page(k.name, back, actions = {
        IconButton({ editing = true }) { Icon(Icons.Default.Edit, "Edit worker") }
        IconButton({ deleting = true }) { Icon(Icons.Default.Delete, "Delete worker") }
    }, fab = "Record payment" to { paying = true }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
                    Column(Modifier.padding(16.dp)) {
                        Stat("${balanceLabel(bal)} · ${period(k.dates())}", bal.balanceMoney(), big = true)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Stat("Earned", k.wage(s.roles).money(), Modifier.weight(1f))
                            Stat("Paid", k.paid().money(), Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Muted("${k.role} · ${rate.money()}/day · ${k.days().fmt()} days worked in all")
                    }
                }
            }
            item { MonthBar(month) { month = it } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile(k.count(PRESENT, m).toString(), "Present", PresentColor, Modifier.weight(1f))
                    Tile(k.count(HALF, m).toString(), "Half day", HalfColor, Modifier.weight(1f))
                    Tile(k.count(ABSENT, m).toString(), "Absent", AbsentColor, Modifier.weight(1f))
                }
            }
            item {
                OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
                    Row(Modifier.padding(16.dp)) {
                        Stat("Earned · ${monthPeriod(m)}", k.wage(s.roles, m).money(), Modifier.weight(1f))
                        Stat("Paid in ${month.format(DateTimeFormatter.ofPattern("MMM"))}", k.paid(m).money())
                    }
                }
            }

            item { SectionTitle("Payments in ${month.format(monthName)}") }
            if (monthPayments.isEmpty()) item { Muted("No payments this month. Tap Record payment to add one.") }
            items(monthPayments, key = { it.id }) { pay ->
                OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors()) {
                    Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(LocalDate.parse(pay.date).format(dayFmt), style = MaterialTheme.typography.titleSmall)
                            if (pay.note.isNotEmpty()) Muted(pay.note)
                        }
                        Text(pay.amount.money(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        IconButton({ removing = pay }) { Icon(Icons.Default.Delete, "Delete payment") }
                    }
                }
            }

            item { SectionTitle("Attendance") }
            if (days.isEmpty()) item { Muted("This month hasn't started yet.") }
            else item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Muted("Date", Modifier.width(56.dp))
                    Muted("Tap P, H or A", Modifier.weight(1f))
                    Muted("Paid")
                }
            }
            items(days, key = { it.toString() }) { d ->
                val key = d.toString()
                val paidDay = k.payments.filter { it.date == key }.sumOf { it.amount }
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(56.dp)) {
                            Text(d.format(dayNum), style = MaterialTheme.typography.titleMedium)
                            Muted(d.format(weekday))
                        }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MarkOptions.forEach { (mark, _, color) ->
                                MarkCircle(mark, color, k.marks[key] == mark) {
                                    s.updateWorker(workId, workerId) { it.mark(key, if (it.marks[key] == mark) null else mark) }
                                }
                            }
                        }
                        if (paidDay > 0) Text(paidDay.money(), fontWeight = FontWeight.SemiBold) else Muted("–")
                    }
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                }
            }
        }
    }

    if (paying) PaymentDialog(k, s.roles, { paying = false }) { pay ->
        s.updateWorker(workId, workerId) { it.copy(payments = it.payments + pay) }; paying = false
    }
    removing?.let { pay ->
        ConfirmDialog("Delete the ${pay.amount.money()} payment of ${LocalDate.parse(pay.date).format(longDay)}?", "Delete payment", { removing = null }) {
            s.updateWorker(workId, workerId) { it.copy(payments = it.payments.filter { p -> p.id != pay.id }) }; removing = null
        }
    }
    if (editing) WorkerDialog(s.roles, k, { editing = false }) { n, r ->
        s.updateWorker(workId, workerId) { it.copy(name = n, role = r) }; editing = false
    }
    if (deleting) ConfirmDialog("Delete ${k.name} with their attendance and payments?", "Delete worker", { deleting = false }) {
        s.updateWork(workId) { w -> w.copy(workers = w.workers.filter { it.id != workerId }) }; back()
    }
}

// ---- roles ----

@Composable
fun RolesScreen(s: Store, back: () -> Unit) {
    var editing by remember { mutableStateOf<Role?>(null) }
    var adding by remember { mutableStateOf(false) }
    Page("Roles & daily wages", back, fab = "Add role" to { adding = true }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = ListPadding) {
            items(s.roles, key = { it.name }) { r ->
                val count = s.works.sumOf { w -> w.workers.count { it.role == r.name } }
                OutlinedCard(Modifier.fillMaxWidth().clickable { editing = r }, colors = cardColors()) {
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

// ---- self-update ----

@Composable
fun UpdateBanner(r: Updater.Release) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    OutlinedCard(Modifier.fillMaxWidth(), colors = cardColors(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)) {
        Column(Modifier.padding(16.dp)) {
            Text("Update available", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Muted("Version ${r.versionName}, build ${r.versionCode}. Your attendance and payments stay as they are.")
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = AbsentColor) }
            Spacer(Modifier.height(8.dp))
            val p = progress
            if (p != null) {
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                Muted("Downloading ${(p * 100).toInt()}%")
            } else Button({
                error = null
                progress = 0f
                scope.launch { error = Updater.install(ctx, r) { progress = it }; progress = null }
            }, Modifier.heightIn(min = 44.dp)) { Text("Update now") }
        }
    }
}
