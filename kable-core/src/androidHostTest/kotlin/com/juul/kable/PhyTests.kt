package com.juul.kable

import android.bluetooth.BluetoothDevice.PHY_LE_1M
import android.bluetooth.BluetoothDevice.PHY_LE_1M_MASK
import android.bluetooth.BluetoothDevice.PHY_LE_2M
import android.bluetooth.BluetoothDevice.PHY_LE_2M_MASK
import android.bluetooth.BluetoothDevice.PHY_LE_CODED
import android.bluetooth.BluetoothDevice.PHY_LE_CODED_MASK
import android.bluetooth.BluetoothDevice.PHY_OPTION_NO_PREFERRED
import android.bluetooth.BluetoothDevice.PHY_OPTION_S2
import android.bluetooth.BluetoothDevice.PHY_OPTION_S8
import android.os.Build
import com.juul.kable.AndroidPeripheral.ConnectionPhy
import com.juul.kable.AndroidPeripheral.PhyOptions
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.O])
class PhyTests {

    @Test
    fun maskValue_mapsToPhyMask() {
        assertEquals(PHY_LE_1M_MASK, Phy.Le1M.maskValue)
        assertEquals(PHY_LE_2M_MASK, Phy.Le2M.maskValue)
        assertEquals(PHY_LE_CODED_MASK, Phy.LeCoded.maskValue)
    }

    @Test
    fun phyOptionsIntValue_mapsToPhyOption() {
        assertEquals(PHY_OPTION_NO_PREFERRED, PhyOptions.NoPreferred.intValue)
        assertEquals(PHY_OPTION_S2, PhyOptions.S2.intValue)
        assertEquals(PHY_OPTION_S8, PhyOptions.S8.intValue)
    }

    @Test
    fun phyFrom_knownValue_mapsToPhy() {
        assertEquals(Phy.Le1M, phyFrom(PHY_LE_1M))
        assertEquals(Phy.Le2M, phyFrom(PHY_LE_2M))
        assertEquals(Phy.LeCoded, phyFrom(PHY_LE_CODED))
    }

    @Test
    fun phyFrom_unknownValue_isNull() {
        assertNull(phyFrom(0))
        assertNull(phyFrom(4))
    }

    @Test
    fun connectionPhyFrom_eitherValueUnknown_isNull() {
        assertEquals(ConnectionPhy(tx = Phy.Le2M, rx = Phy.Le1M), connectionPhyFrom(PHY_LE_2M, PHY_LE_1M))
        assertNull(connectionPhyFrom(0, PHY_LE_2M))
        assertNull(connectionPhyFrom(PHY_LE_2M, 0))
    }
}
