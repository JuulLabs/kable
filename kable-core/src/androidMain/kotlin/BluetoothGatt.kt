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
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothStatusCodes.ERROR_GATT_WRITE_NOT_ALLOWED
import android.bluetooth.BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY
import android.bluetooth.BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION
import android.bluetooth.BluetoothStatusCodes.ERROR_PROFILE_SERVICE_NOT_BOUND
import android.bluetooth.BluetoothStatusCodes.SUCCESS
import android.os.Build
import com.juul.kable.AndroidPeripheral.ConnectionPhy
import com.juul.kable.AndroidPeripheral.PhyOptions
import com.juul.kable.AndroidPeripheral.WriteResult

internal fun BluetoothGatt.discoverServicesOrThrow() {
    if (!discoverServices()) {
        throw GattRequestRejectedException()
    }
}

internal fun BluetoothGatt.setCharacteristicNotificationOrThrow(
    characteristic: PlatformCharacteristic,
    enable: Boolean,
) {
    if (!setCharacteristicNotification(characteristic, enable)) {
        throw GattRequestRejectedException()
    }
}

internal fun BluetoothGatt.readCharacteristicOrThrow(
    characteristic: PlatformCharacteristic,
) {
    if (!readCharacteristic(characteristic)) {
        throw GattRequestRejectedException()
    }
}

internal fun BluetoothGatt.readDescriptorOrThrow(
    descriptor: PlatformDescriptor,
) {
    if (!readDescriptor(descriptor)) {
        throw GattRequestRejectedException()
    }
}

internal fun BluetoothGatt.readRemoteRssiOrThrow() {
    if (!readRemoteRssi()) {
        throw GattRequestRejectedException()
    }
}

@Suppress("DEPRECATION")
internal fun BluetoothGatt.writeCharacteristicOrThrow(
    characteristic: PlatformCharacteristic,
    data: ByteArray,
    writeType: Int,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val result = writeCharacteristic(characteristic, data, writeType)
        if (result != SUCCESS) {
            throw GattWriteException(writeResultFrom(result))
        }
    } else {
        characteristic.value = data
        characteristic.writeType = writeType
        if (!writeCharacteristic(characteristic)) {
            throw GattWriteException(WriteResult.Unknown)
        }
    }
}

@Suppress("DEPRECATION")
internal fun BluetoothGatt.writeDescriptorOrThrow(
    descriptor: PlatformDescriptor,
    data: ByteArray,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val result = writeDescriptor(descriptor, data)
        if (result != SUCCESS) {
            throw GattWriteException(writeResultFrom(result))
        }
    } else {
        descriptor.value = data
        if (!writeDescriptor(descriptor)) {
            throw GattRequestRejectedException()
        }
    }
}

/**
 * Possible return value of [BluetoothGatt.writeCharacteristic] or [BluetoothGatt.writeDescriptor],
 * yet marked as `@hide` in Android source:
 * https://cs.android.com/android/platform/superproject/main/+/b7a389a145ff443550e1a942bf713c60c2bd6a14:packages/modules/Bluetooth/framework/java/android/bluetooth/BluetoothStatusCodes.java;l=45-50
 */
private const val ERROR_DEVICE_NOT_CONNECTED = 4

private fun writeResultFrom(value: Int): WriteResult = when (value) {
    ERROR_DEVICE_NOT_CONNECTED -> WriteResult.NotConnected
    ERROR_GATT_WRITE_NOT_ALLOWED -> WriteResult.WriteNotAllowed
    ERROR_GATT_WRITE_REQUEST_BUSY -> WriteResult.WriteRequestBusy
    ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION -> WriteResult.MissingBluetoothConnectPermission
    ERROR_PROFILE_SERVICE_NOT_BOUND -> WriteResult.ProfileServiceNotBound
    else -> WriteResult.Unknown
}

/** Maps [Phy] to the corresponding `BluetoothDevice.PHY_LE_*_MASK` (for preferred PHY requests). */
internal val Phy.maskValue: Int
    get() = when (this) {
        Phy.Le1M -> PHY_LE_1M_MASK
        Phy.Le2M -> PHY_LE_2M_MASK
        Phy.LeCoded -> PHY_LE_CODED_MASK
    }

internal val PhyOptions.intValue: Int
    get() = when (this) {
        PhyOptions.NoPreferred -> PHY_OPTION_NO_PREFERRED
        PhyOptions.S2 -> PHY_OPTION_S2
        PhyOptions.S8 -> PHY_OPTION_S8
    }

/**
 * Maps a `BluetoothDevice.PHY_LE_*` value (as reported by `BluetoothGattCallback.onPhyUpdate` and
 * `onPhyRead`) to [Phy], or `null` if the value is not a known PHY.
 */
internal fun phyFrom(value: Int): Phy? = when (value) {
    PHY_LE_1M -> Phy.Le1M
    PHY_LE_2M -> Phy.Le2M
    PHY_LE_CODED -> Phy.LeCoded
    else -> null
}

/** Returns [ConnectionPhy] for the specified `BluetoothDevice.PHY_LE_*` values, or `null` if either is unknown. */
internal fun connectionPhyFrom(txPhy: Int, rxPhy: Int): ConnectionPhy? {
    val tx = phyFrom(txPhy) ?: return null
    val rx = phyFrom(rxPhy) ?: return null
    return ConnectionPhy(tx, rx)
}
