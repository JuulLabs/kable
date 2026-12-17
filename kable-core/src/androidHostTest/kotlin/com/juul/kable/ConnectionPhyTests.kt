package com.juul.kable

import android.bluetooth.BluetoothDevice.PHY_LE_1M
import android.bluetooth.BluetoothDevice.PHY_LE_2M
import android.bluetooth.BluetoothDevice.PHY_LE_2M_MASK
import android.bluetooth.BluetoothDevice.PHY_OPTION_NO_PREFERRED
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGatt.GATT_FAILURE
import android.bluetooth.BluetoothGatt.GATT_SUCCESS
import android.os.Build
import com.juul.kable.AndroidPeripheral.ConnectionPhy
import com.juul.kable.android.GattStatus
import com.juul.kable.gatt.Callback
import com.juul.kable.gatt.OnPhyRead
import com.juul.kable.gatt.OnPhyUpdate
import com.juul.kable.gatt.Response.OnReadRemoteRssi
import com.juul.kable.logs.Logging
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineStart.UNDISPATCHED
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.O])
class ConnectionPhyTests {

    private val state = MutableStateFlow<State>(State.Connecting.Services)
    private val phy = MutableStateFlow<ConnectionPhy?>(null)
    private val callback = Callback(
        state = state,
        mtu = MutableStateFlow(null),
        phy = phy,
        onCharacteristicChanged = MutableSharedFlow(),
        logging = Logging(),
        macAddress = "00:11:22:AA:BB:CC",
    )
    private val gatt = mockk<BluetoothGatt>(relaxed = true)

    private fun TestScope.connection(): Connection {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val threading = mockk<Threading>(relaxed = true) {
            every { this@mockk.dispatcher } returns dispatcher
        }
        // Not a child of `backgroundScope`, so that a connection failure (e.g. disconnect) doesn't fail the test.
        val job = Job()
        backgroundScope.coroutineContext.job.invokeOnCompletion { job.cancel() }
        return Connection(
            parentContext = backgroundScope.coroutineContext + dispatcher + job,
            gatt = gatt,
            threading = threading,
            callback = callback,
            services = MutableStateFlow(null),
            disconnectTimeout = 1.seconds,
            logging = Logging(),
        )
    }

    @Test
    fun setPreferredPhy_requestsPhyAndReturnsUpdate() = runTest {
        every { gatt.setPreferredPhy(any(), any(), any()) } answers {
            callback.onPhyUpdate(gatt, PHY_LE_2M, PHY_LE_2M, GATT_SUCCESS)
        }

        val response = connection().setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)

        verify(exactly = 1) { gatt.setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED) }
        assertEquals(OnPhyUpdate(PHY_LE_2M, PHY_LE_2M, GattStatus(GATT_SUCCESS)), response)
        assertEquals(ConnectionPhy(tx = Phy.Le2M, rx = Phy.Le2M), phy.value)
    }

    @Test
    fun setPreferredPhy_peripheralRejects2M_returnsPhyInUse() = runTest {
        every { gatt.setPreferredPhy(any(), any(), any()) } answers {
            callback.onPhyUpdate(gatt, PHY_LE_1M, PHY_LE_1M, GATT_SUCCESS)
        }

        val response = connection().setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)

        assertEquals(OnPhyUpdate(PHY_LE_1M, PHY_LE_1M, GattStatus(GATT_SUCCESS)), response)
    }

    @Test
    fun setPreferredPhy_failureStatus_throwsGattStatusException() = runTest {
        every { gatt.setPreferredPhy(any(), any(), any()) } answers {
            callback.onPhyUpdate(gatt, PHY_LE_1M, PHY_LE_1M, GATT_FAILURE)
        }

        val exception = assertFailsWith<GattStatusException> {
            connection().setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)
        }
        assertEquals(GATT_FAILURE, exception.status)
    }

    @Test
    fun setPreferredPhy_staleUpdateBeforeRequest_isDiscarded() = runTest {
        val connection = connection()

        // Peripheral initiated PHY update, received prior to (and unrelated to) the request.
        callback.onPhyUpdate(gatt, PHY_LE_1M, PHY_LE_1M, GATT_SUCCESS)

        val request = async(start = UNDISPATCHED) {
            connection.setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)
        }
        assertFalse(request.isCompleted)

        callback.onPhyUpdate(gatt, PHY_LE_2M, PHY_LE_2M, GATT_SUCCESS)
        assertEquals(OnPhyUpdate(PHY_LE_2M, PHY_LE_2M, GattStatus(GATT_SUCCESS)), request.await())
    }

    @Test
    fun setPreferredPhy_cancelledWhileAwaitingUpdate_doesNotConsumeNextUpdate() = runTest {
        val connection = connection()

        // e.g. caller gave up via `withTimeout` because the update never arrived.
        val cancelled = async(start = UNDISPATCHED) {
            connection.setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)
        }
        cancelled.cancelAndJoin()

        val request = async(start = UNDISPATCHED) {
            connection.setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)
        }
        callback.onPhyUpdate(gatt, PHY_LE_2M, PHY_LE_2M, GATT_SUCCESS)
        runCurrent()

        assertTrue(request.isCompleted)
        assertEquals(OnPhyUpdate(PHY_LE_2M, PHY_LE_2M, GattStatus(GATT_SUCCESS)), request.await())
    }

    @Test
    fun setPreferredPhy_awaitingUpdate_doesNotBlockGattOperations() = runTest {
        val connection = connection()
        every { gatt.readRemoteRssi() } answers {
            callback.onReadRemoteRssi(gatt, -50, GATT_SUCCESS)
            true
        }

        val request = async(start = UNDISPATCHED) {
            connection.setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)
        }
        val rssi = connection.execute<OnReadRemoteRssi> { readRemoteRssi() }.rssi

        assertEquals(-50, rssi)
        assertFalse(request.isCompleted)
        request.cancel()
    }

    @Test
    fun setPreferredPhy_disconnectWhileAwaitingUpdate_throwsNotConnectedException() = runTest {
        val connection = connection()

        val request = async(start = UNDISPATCHED) {
            runCatching {
                connection.setPreferredPhy(PHY_LE_2M_MASK, PHY_LE_2M_MASK, PHY_OPTION_NO_PREFERRED)
            }
        }
        state.value = State.Disconnected()

        assertEquals(NotConnectedException::class, request.await().exceptionOrNull()?.let { it::class })
    }

    @Test
    fun readPhy_returnsPhyInUse() = runTest {
        every { gatt.readPhy() } answers {
            callback.onPhyRead(gatt, PHY_LE_1M, PHY_LE_2M, GATT_SUCCESS)
        }

        val response = connection().readPhy()

        verify(exactly = 1) { gatt.readPhy() }
        assertEquals(OnPhyRead(PHY_LE_1M, PHY_LE_2M, GattStatus(GATT_SUCCESS)), response)
        assertEquals(ConnectionPhy(tx = Phy.Le1M, rx = Phy.Le2M), phy.value)
    }
}
