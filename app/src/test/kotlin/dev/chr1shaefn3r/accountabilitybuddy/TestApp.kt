package dev.chr1shaefn3r.accountabilitybuddy

import androidx.room.Room
import dev.chr1shaefn3r.accountabilitybuddy.buddies.application.Network
import dev.chr1shaefn3r.accountabilitybuddy.buddies.domain.DeliverySchedule
import dev.chr1shaefn3r.accountabilitybuddy.buddies.domain.InvitationStore
import dev.chr1shaefn3r.accountabilitybuddy.buddies.domain.PushAddress
import dev.chr1shaefn3r.accountabilitybuddy.buddies.domain.PushAddressProvider
import dev.chr1shaefn3r.accountabilitybuddy.buddies.domain.Relay
import dev.chr1shaefn3r.accountabilitybuddy.infrastructure.persistence.AppDatabase
import dev.chr1shaefn3r.accountabilitybuddy.infrastructure.persistence.RoomPairings
import dev.chr1shaefn3r.accountabilitybuddy.infrastructure.persistence.Vault
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The real app for user interface tests. Only what needs a real phone or the internet is
 * replaced: the Keystore, the push service, the relay and the job scheduler.
 */
class TestApp : AccountabilityBuddyApp() {
    val network = Network()
    val address = PushAddress("installation-id-of-this-phone")

    /** How far the test has moved the clock past noon. */
    var clockOffset: Duration = Duration.ZERO

    /** It is noon today unless a test moves the clock, so that no test depends on the time of day it runs at. */
    override val clock: Clock =
        object : Clock() {
            private val zone = ZoneId.systemDefault()
            private val noon =
                LocalDate
                    .now(zone)
                    .atTime(NOON, 0)
                    .atZone(zone)
                    .toInstant()

            override fun instant(): Instant = noon + clockOffset

            override fun getZone(): ZoneId = zone

            override fun withZone(zone: ZoneId): Clock = this
        }

    private val vault =
        object : Vault {
            override fun protect(secret: ByteArray): ByteArray = secret.reversedArray()

            override fun reveal(protectedSecret: ByteArray): ByteArray = protectedSecret.reversedArray()
        }
    private val testDatabase by lazy { Room.inMemoryDatabaseBuilder(this, AppDatabase::class.java).build() }

    /** The invitation the app currently shows as a QR code. */
    val invitations: InvitationStore by lazy { RoomPairings(testDatabase.pairings(), vault) }

    override fun createVault(): Vault = vault

    override fun createRelay(): Relay = Relay { to, wire -> network.send(to, wire) }

    override fun createAddressProvider(): PushAddressProvider = PushAddressProvider { address }

    override fun createDeliverySchedule(): DeliverySchedule =
        DeliverySchedule { background.launch { buddies.deliver() } }

    override fun createDatabase(): AppDatabase = testDatabase

    override fun scheduleBackgroundWork() = Unit

    /** Widgets are drawn through the job scheduler, which the tests do not run. */
    override fun keepWidgetsUpToDate() = Unit

    override fun onCreate() {
        super.onCreate()
        network.connect(address) { buddies.receive(it) }
    }

    private companion object {
        const val NOON = 12
    }
}
