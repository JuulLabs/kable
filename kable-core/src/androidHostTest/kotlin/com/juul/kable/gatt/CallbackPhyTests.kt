package com.juul.kable.gatt

import android.bluetooth.BluetoothDevice.PHY_LE_1M
import android.bluetooth.BluetoothDevice.PHY_LE_2M
import android.bluetooth.BluetoothDevice.PHY_LE_CODED
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGatt.GATT_FAILURE
import android.bluetooth.BluetoothGatt.GATT_SUCCESS
import android.os.Build
import com.juul.kable.AndroidPeripheral.ConnectionPhy
import com.juul.kable.ObservationEvent
import com.juul.kable.Phy
import com.juul.kable.State
import com.juul.kable.android.GattStatus
import com.juul.kable.logs.Logging
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.O])
class CallbackPhyTests {

    companion object {
        private const val UNKNOWN_PHY = 42
    }

    private val gatt = mockk<BluetoothGatt>()
    private val phy = MutableStateFlow<ConnectionPhy?>(null)
    private val callback = Callback(
        state = MutableStateFlow(State.Connecting.Services),
        mtu = MutableStateFlow(null),
        phy = phy,
        onCharacteristicChanged = MutableSharedFlow(),
        logging = Logging(),
        macAddress = "00:11:22:AA:BB:CC",
    )

    @Test
    fun onPhyUpdate_success_updatesPhyAndDeliversResponse() {
        callback.onPhyUpdate(gatt, PHY_LE_2M, PHY_LE_CODED, GATT_SUCCESS)

        assertEquals(ConnectionPhy(tx = Phy.Le2M, rx = Phy.LeCoded), phy.value)
        assertEquals(
            OnPhyUpdate(PHY_LE_2M, PHY_LE_CODED, GattStatus(GATT_SUCCESS)),
            callback.onPhyUpdate.tryReceive().getOrNull(),
        )
    }

    @Test
    fun onPhyUpdate_failure_deliversResponseWithoutUpdatingPhy() {
        callback.onPhyUpdate(gatt, PHY_LE_2M, PHY_LE_2M, GATT_FAILURE)

        assertNull(phy.value)
        assertEquals(
            OnPhyUpdate(PHY_LE_2M, PHY_LE_2M, GattStatus(GATT_FAILURE)),
            callback.onPhyUpdate.tryReceive().getOrNull(),
        )
    }

    @Test
    fun onPhyUpdate_unknownPhy_keepsPreviousPhy() {
        callback.onPhyUpdate(gatt, PHY_LE_1M, PHY_LE_1M, GATT_SUCCESS)
        callback.onPhyUpdate(gatt, UNKNOWN_PHY, PHY_LE_2M, GATT_SUCCESS)

        assertEquals(ConnectionPhy(tx = Phy.Le1M, rx = Phy.Le1M), phy.value)
    }

    @Test
    fun onPhyRead_success_updatesPhyAndDeliversResponse() {
        callback.onPhyRead(gatt, PHY_LE_1M, PHY_LE_2M, GATT_SUCCESS)

        assertEquals(ConnectionPhy(tx = Phy.Le1M, rx = Phy.Le2M), phy.value)
        assertEquals(
            OnPhyRead(PHY_LE_1M, PHY_LE_2M, GattStatus(GATT_SUCCESS)),
            callback.onPhyRead.tryReceive().getOrNull(),
        )
        assertNull(callback.onPhyUpdate.tryReceive().getOrNull())
    }
}
