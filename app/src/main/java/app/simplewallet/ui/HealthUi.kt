package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Health
import app.simplewallet.core.HealthIssue
import app.simplewallet.core.HealthKind

/** "Check my data" (core Health.check), for the Home card and the list in Settings › Backup & about. */
@Composable
fun rememberHealth(vm: WalletViewModel): List<HealthIssue> {
    val d = vm.data
    val today = vm.today
    val l = vm.ledger
    return remember(d, today) { try { Health.check(d, today, l) } catch (e: Exception) { emptyList() } }
}

/** What looks off, in one line. */
fun healthTitle(i: HealthIssue, fmt: Fmt): String = when (i.kind) {
    HealthKind.OVER_SET_ASIDE -> tr("%1\$s: %2\$s more set aside than is there", i.name, fmt.small(i.cents))
    HealthKind.LOST_GOAL_MONEY -> tr("%1\$s: %2\$s set aside for a goal that no longer exists", i.name, fmt.small(i.cents))
    HealthKind.CASH_COUNT -> if (i.savedOnly) tr("%1\$s: %2\$s counted as set aside, the app has %3\$s", i.name, fmt.small(i.cents), fmt.small(i.other))
        else tr("%1\$s: the counted bills and coins make %2\$s, the balance says %3\$s", i.name, fmt.small(i.cents), fmt.small(i.other))
    HealthKind.OWED_ORPHAN -> tr("%1\$s owes you %2\$s, but the %3\$s payment it came from was deleted", i.name, fmt.small(i.cents), i.note)
}

/** Why it can happen, in one short line. */
private fun healthWhy(i: HealthIssue): String = when (i.kind) {
    HealthKind.OVER_SET_ASIDE -> tr("Its goals hold more than the account has, so its free money is below 0.")
    HealthKind.LOST_GOAL_MONEY -> tr("The goal was deleted, but its money stayed set aside.")
    HealthKind.CASH_COUNT -> tr("An entry from before the count may have been changed or deleted.")
    HealthKind.OWED_ORPHAN -> tr("Their part of a payment that no longer exists.")
}

/** The one-tap repair's button. */
private fun healthFix(i: HealthIssue, fmt: Fmt): String = when (i.kind) {
    HealthKind.OVER_SET_ASIDE, HealthKind.LOST_GOAL_MONEY -> tr("Release %1\$s", fmt.small(i.cents))
    HealthKind.CASH_COUNT -> tr("Use %1\$s", fmt.small(i.cents))
    HealthKind.OWED_ORPHAN -> tr("Close it")
}

/** What the repair did, for the message with Undo. */
private fun healthDone(i: HealthIssue, fmt: Fmt): String = when (i.kind) {
    HealthKind.OVER_SET_ASIDE, HealthKind.LOST_GOAL_MONEY -> tr("Released %1\$s in %2\$s", fmt.small(i.cents), i.name)
    HealthKind.CASH_COUNT -> tr("%1\$s follows your count", i.name)
    HealthKind.OWED_ORPHAN -> tr("Closed · %1\$s", i.name)
}

private fun countText(n: Int): String = if (n == 1) tr("1 thing in your data looks off") else tr("%1\$s things in your data look off", n)

/** Home: shown only when something looks off and wasn't put off with Not now. See them opens the list. */
@Composable
fun HealthHomeCard(vm: WalletViewModel, ui: Ui, fmt: Fmt, issues: List<HealthIssue>) {
    val p = P
    val shown = Health.quiet(issues, vm.data.settings.healthIgnored)
    if (shown.isEmpty()) return
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("shield", p.warnSoft, p.warn, 40.dp, 20.dp, 12.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                EvenText(countText(shown.size), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Found when the app checked itself today"), color = p.muted, fontSize = 12.sp, maxLines = 2)
            }
        }
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            shown.take(3).forEach { i -> Text("· " + healthTitle(i, fmt), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("See them"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) { ui.openPage(Page.SET_BACKUP) }
            // Not now: these stay off Home; a new or changed problem shows again. The list in Settings keeps them.
            SoftButton(tr("Not now"), Modifier.weight(1f)) { vm.remember { it.copy(settings = it.settings.copy(healthIgnored = issues.map { i -> i.key }.toSet())) } }
        }
    }
}

/** Settings › Backup & about: the Check my data row, and each problem with its one-tap repair (Undo in the message). */
@Composable
fun HealthSettingsCard(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val issues = rememberHealth(vm)
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("shield", p.accSoft, p.acc, 36.dp, 18.dp, 10.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    EvenText(tr("Check my data"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.found(tr("Check my data")))
                    EvenText(when (issues.size) {
                        0 -> tr("Checked just now · nothing looks off")
                        1 -> tr("Checked just now · 1 thing found")
                        else -> tr("Checked just now · %1\$s things found", issues.size)
                    }, color = p.muted, fontSize = 12.sp)
                }
                // The check runs by itself on every change; Check says the result again.
                TextButtonSmall(trAs("health.check", "Check")) { vm.showToast(if (issues.isEmpty()) tr("Nothing looks off") else countText(issues.size)) }
            }
            EvenText(tr("Looks for numbers that can't be right, like goals holding more than their account has."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
            issues.forEach { i ->
                Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip(when (i.kind) { HealthKind.CASH_COUNT -> "cash"; HealthKind.OWED_ORPHAN -> "user"; else -> "flag" }, p.warnSoft, p.warn, 32.dp, 16.dp, 10.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        EvenText(healthTitle(i, fmt), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        EvenText(healthWhy(i), color = p.muted, fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val fix = @Composable { m: Modifier ->
                                SoftButton(healthFix(i, fmt), m, bg = p.accSoft, fg = p.acc, height = 40.dp) {
                                    vm.update(healthDone(i, fmt)) { Health.repair(it, i, vm.today) }
                                }
                            }
                            if (i.kind == HealthKind.CASH_COUNT) {
                                fix(Modifier.weight(1f))
                                SoftButton(tr("Count again"), Modifier.weight(1f), height = 40.dp) { ui.accountOpen = i.accountId }
                            } else fix(Modifier)
                        }
                    }
                }
            }
        }
    }
}
