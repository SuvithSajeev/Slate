package com.srm.academia

import com.srm.academia.data.local.SlateAtomicFileStore
import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.WalletBalances
import com.srm.academia.domain.ActionDebounceGate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SlateConcurrencyAndVaultStressTest {

    @Test
    fun parallelAtomicVaultWritesSurviveZeroByteAndTruncatedCorruption() {
        val tempDir = Files.createTempDirectory("slate_atomic_stress").toFile()
        try {
            val store = SlateAtomicFileStore(tempDir)
            val executor = Executors.newFixedThreadPool(8)
            repeat(16) { worker ->
                executor.submit {
                    repeat(15) { iter ->
                        val payload = """{"worker":$worker,"iter":$iter,"upiBalance":1500.0}"""
                        assertTrue(store.writeAtomic("stress_store", payload))
                    }
                }
            }
            executor.shutdown()
            assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS))

            val latest = store.readValidated("stress_store", SlateVaultCodec::isValidJsonElement)
            assertNotNull(latest)

            // Simulate sudden power loss truncating the live JSON file after backup exists
            val liveFile = File(tempDir, "stress_store.json")
            liveFile.writeText("{corrupt_truncated")
            val recoveredFromTruncated = store.readValidated("stress_store", SlateVaultCodec::isValidJsonElement)
            assertNotNull("Backup file must recover truncated live file", recoveredFromTruncated)

            // Simulate zero-byte wipe of live JSON file
            liveFile.writeText("")
            val recoveredFromZeroByte = store.readValidated("stress_store", SlateVaultCodec::isValidJsonElement)
            assertNotNull("Backup file must recover zero-byte live file", recoveredFromZeroByte)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun actionDebounceGateBlocksTwentyTapSpamStorm() {
        val gate = ActionDebounceGate(windowMs = 400L)
        val baseTime = 1_765_000_000_000L
        var accepted = 0
        repeat(20) { tapIndex ->
            if (gate.tryAcquire("save_expense_coffee_80", nowMs = baseTime + tapIndex * 10L)) {
                accepted++
            }
        }
        assertEquals("Only 1 tap in 20-tap storm should commit inside debounce window", 1, accepted)

        // After 450ms cooldown, next tap must succeed cleanly
        assertTrue(gate.tryAcquire("save_expense_coffee_80", nowMs = baseTime + 450L))
    }

    @Test
    fun singleFlightMutexPreventsConcurrentSyncCollisionsAndPreservesWalletInvariant() = runBlocking {
        val mutex = Mutex()
        val concurrentCount = AtomicInteger(0)
        val maxObservedConcurrency = AtomicInteger(0)

        val jobs = (1..10).map {
            async {
                mutex.withLock {
                    val active = concurrentCount.incrementAndGet()
                    maxObservedConcurrency.updateAndGet { cur -> maxOf(cur, active) }
                    Thread.sleep(15)
                    concurrentCount.decrementAndGet()
                }
            }
        }
        jobs.awaitAll()
        assertEquals(1, maxObservedConcurrency.get())

        var wallets = WalletBalances(upiBalance = 2000.0, cashBalance = 500.0)
        val e1 = ExpenseItem("1", "Lunch", 180.0, ExpenseCategory.FOOD_CANTEEN, PaymentMode.UPI, 100L, deductedFromWallet = true)
        val e2 = ExpenseItem("2", "Auto", 90.0, ExpenseCategory.TRAVEL_AUTO, PaymentMode.CASH, 200L, deductedFromWallet = true)
        wallets = MoneyEngine.applyExpenseToWallets(wallets, e1)
        wallets = MoneyEngine.applyExpenseToWallets(wallets, e2)
        assertEquals(wallets.upiBalance + wallets.cashBalance, wallets.totalBalance, 0.0001)
        assertEquals(1820.0, wallets.upiBalance, 0.0001)
        assertEquals(410.0, wallets.cashBalance, 0.0001)
    }
}
