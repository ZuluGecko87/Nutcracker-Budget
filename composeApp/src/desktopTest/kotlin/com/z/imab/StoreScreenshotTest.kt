package com.z.imab

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.z.imab.data.BudgetStore
import com.z.imab.model.Account
import com.z.imab.model.AccountType
import com.z.imab.model.CategoryGoal
import com.z.imab.model.Frequency
import com.z.imab.model.GoalType
import com.z.imab.model.READY_TO_ASSIGN
import com.z.imab.model.ScheduledTransaction
import com.z.imab.model.Transaction
import com.z.imab.model.YearMonth
import com.z.imab.platform.PickedFile
import com.z.imab.platform.Pickers
import com.z.imab.platform.Storage
import com.z.imab.platform.SyncLocation
import com.z.imab.ui.App
import com.z.imab.ui.NavState
import com.z.imab.ui.Screen
import com.z.imab.ui.today
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/**
 * Phone screenshots for the store listings, made from sample data (run with -Pscreenshots):
 * 1080×1920 PNGs in composeApp/build/store-screenshots.
 */
class StoreScreenshotTest {
    private class MemStorage : Storage {
        val files = HashMap<String, String>()
        override val defaultDeviceName = "Phone"
        override suspend fun readLocal(name: String) = files[name]
        override suspend fun writeLocal(name: String, text: String) { files[name] = text }
        override suspend fun readSync(location: SyncLocation) = listOf("")
        override suspend fun writeSync(location: SyncLocation, text: String) {}
    }

    private object NoPickers : Pickers {
        override suspend fun pickImportFile(): PickedFile? = null
        override suspend fun createSyncFile(): SyncLocation? = null
        override suspend fun openSyncFile(): SyncLocation? = null
        override val syncHint = "hint"
        override suspend fun saveFile(suggestedName: String, text: String): String? = null
        override suspend fun pickArchive(): PickedFile? = null
    }

    @Test
    fun renderStoreScreens() {
        if (System.getProperty("imab.screenshots") == null) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val store = BudgetStore(MemStorage(), scope)
        runBlocking { store.start() }
        val b = store.budget
        val now = today()
        val month = YearMonth.of(now)
        val start = (month - 3).firstDay.minus(1, DateTimeUnit.DAY)
        b.saveAccount(Account("chk", "Everyday Checking"), 245000, start)
        b.saveAccount(Account("sav", "High-Yield Savings", AccountType.SAVINGS), 820000, start)
        b.saveAccount(Account("cc", "Visa Rewards", AccountType.CREDIT_CARD), 0, start)
        b.saveAccount(Account("car", "Car Loan", AccountType.LOAN, onBudget = false), -1_240_000, start)

        var n = 0
        fun txn(acct: String, date: LocalDate, amount: Long, payee: String, cat: String?, cleared: Boolean = true) {
            if (date > now) return
            b.saveTransaction(Transaction("t${n++}", acct, date, amount, payee, categoryId = cat, cleared = cleared))
        }
        // Three full months of history, then this month so far.
        for (back in 3 downTo 0) {
            val m = month - back
            val d = { day: Int -> m.firstDay.plus(day - 1, DateTimeUnit.DAY) }
            txn("chk", d(1), 262000, "Acme Payroll", READY_TO_ASSIGN)
            txn("chk", d(15), 262000, "Acme Payroll", READY_TO_ASSIGN)
            txn("chk", d(1), -165000, "Parkview Apartments", "seed-rent-mortgage")
            txn("chk", d(6), -(9400 + back * 730L), "City Power & Light", "seed-electric")
            txn("chk", d(8), -6500, "FiberNet", "seed-internet")
            txn("cc", d(9), -4500, "Mobile Plus", "seed-phone")
            txn("chk", d(12), -14200, "Safe Auto Insurance", "seed-insurance")
            txn("cc", d(3), -(11840 + back * 410L), "Kroger", "seed-groceries")
            txn("cc", d(10), -(9365 - back * 220L), "Trader Joe's", "seed-groceries")
            txn("cc", d(17), -(13410 + back * 150L), "Costco", "seed-groceries")
            txn("cc", d(5), -4825, "Shell", "seed-transportation")
            txn("cc", d(19), -5160, "Shell", "seed-transportation")
            txn("cc", d(7), -(3895 + back * 300L), "Thai Garden", "seed-dining-out")
            txn("cc", d(14), -2210, "Blue Bottle Coffee", "seed-dining-out")
            txn("cc", d(11), -1599, "Streamflix", "seed-entertainment")
            txn("cc", d(13), -(6420 + back * 900L), "Target", "seed-household")
            // Pay the card and the car loan from checking (transfers, so no category needed).
            if (d(20) <= now) b.saveTransaction(Transaction("t${n++}", "chk", d(20), -34500, transferAccountId = "cc", cleared = true))
            if (d(21) <= now) b.saveTransaction(Transaction("t${n++}", "chk", d(21), -38000, transferAccountId = "car", cleared = true))
            // Assign this month's paychecks.
            b.setAssigned(m, "seed-rent-mortgage", 165000)
            b.setAssigned(m, "seed-electric", 12000)
            b.setAssigned(m, "seed-internet", 6500)
            b.setAssigned(m, "seed-phone", 4500)
            b.setAssigned(m, "seed-insurance", 14200)
            b.setAssigned(m, "seed-groceries", 40000)
            b.setAssigned(m, "seed-transportation", 12000)
            b.setAssigned(m, "seed-dining-out", 8000)
            b.setAssigned(m, "seed-entertainment", 3000)
            b.setAssigned(m, "seed-household", 10000)
            b.setAssigned(m, "seed-medical", 5000)
            b.setAssigned(m, "seed-emergency-fund", 30000)
            b.setAssigned(m, "seed-car-replacement", 15000)
            b.setAssigned(m, "seed-vacation", 25000)
            b.setAssigned(m, "seed-gifts", 5000)
        }

        b.saveCategory(b.data.categories.getValue("seed-emergency-fund").copy(goal = CategoryGoal(1_000_000, monthly = 30000)))
        b.saveCategory(b.data.categories.getValue("seed-vacation").copy(goal = CategoryGoal(300000, targetDate = month.plus(6).firstDay)))
        b.saveCategory(b.data.categories.getValue("seed-car-replacement").copy(goal = CategoryGoal(800000, monthly = 15000)))
        b.saveCategory(b.data.categories.getValue("seed-rent-mortgage").copy(goal = CategoryGoal(165000, type = GoalType.MONTHLY_SPENDING)))
        b.saveCategory(b.data.categories.getValue("seed-groceries").copy(goal = CategoryGoal(45000, type = GoalType.MONTHLY_SPENDING)))
        b.saveCategory(b.data.categories.getValue("seed-dining-out").copy(goal = CategoryGoal(10000, type = GoalType.MONTHLY_SPENDING)))
        b.saveCategory(b.data.categories.getValue("seed-gifts").copy(goal = CategoryGoal(60000, targetDate = month.plus(1).firstDay)))
        b.saveScheduled(ScheduledTransaction("s1", "chk", month.plus(1).firstDay, month.plus(1).firstDay, Frequency.MONTHLY, -165000, "Parkview Apartments", categoryId = "seed-rent-mortgage"))

        // Put the money already in the bank toward savings, leaving a little to assign this month.
        val extra = com.z.imab.budget.BudgetMath.compute(b.data, month).readyToAssign - 41250
        b.setAssigned(month - 3, "seed-emergency-fund", 30000 + extra)
        store.setEncryptionReminder(false)

        val nav = NavState()
        val out = File("build/store-screenshots").apply { mkdirs() }
        // 1080×1920 at 2.625× is a 411×731 dp phone, 9:16 as Play wants.
        fun shot(name: String, splash: Boolean = false) {
            val scene = ImageComposeScene(1080, 1920, Density(2.625f)) { App(store, NoPickers, nav, showSplash = splash, showTutorial = false) }
            for (ms in 0L until 1_400L step 100L) scene.render(ms * 1_000_000)
            val img = scene.render(1_400_000_000)
            File(out, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
        store.setTheme("light")
        nav.go(Screen.Budget); shot("1-budget")
        nav.go(Screen.Goals); shot("2-goals")
        nav.go(Screen.Accounts); shot("3-accounts")
        nav.openAccount("chk"); shot("4-register")
        nav.go(Screen.Reports); shot("5-reports")
        shot("6-splash", splash = true)
        scope.cancel()
    }
}
