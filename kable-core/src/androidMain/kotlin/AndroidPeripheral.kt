package com.juul.kable

import android.Manifest
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothStatusCodes
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.flow.StateFlow

@Deprecated(
    message = "Moved as nested class of `AndroidPeripheral`.",
    replaceWith = ReplaceWith("AndroidPeripheral.Priority"),
    level = DeprecationLevel.HIDDEN,
)
public typealias Priority = AndroidPeripheral.Priority

public interface AndroidPeripheral : Peripheral {

    public enum class Priority { Low, Balanced, High }

    public enum class Type {

        /** https://developer.android.com/reference/android/bluetooth/BluetoothDevice#DEVICE_TYPE_CLASSIC */
        Classic,

        /**
         * Low Energy - LE-only
         * https://developer.android.com/reference/android/bluetooth/BluetoothDevice#DEVICE_TYPE_LE
         */
        LowEnergy,

        /**
         * Dual Mode - BR/EDR/LE
         * https://developer.android.com/reference/android/bluetooth/BluetoothDevice#DEVICE_TYPE_DUAL
         */
        DualMode,

        /** https://developer.android.com/reference/android/bluetooth/BluetoothDevice#DEVICE_TYPE_UNKNOWN */
        Unknown,
    }

    /**
     * Represents possible write operation results, as defined by Android's
     * [WriteOperationReturnValues](https://cs.android.com/android/platform/superproject/main/+/b7a389a145ff443550e1a942bf713c60c2bd6a14:packages/modules/Bluetooth/framework/java/android/bluetooth/BluetoothGatt.java;l=1587-1593)
     * `IntDef`.
     */
    public enum class WriteResult {

        /**
         * Error code indicating that the Bluetooth Device specified is not connected, but is bonded.
         *
         * https://cs.android.com/android/platform/superproject/main/+/main:packages/modules/Bluetooth/framework/java/android/bluetooth/BluetoothStatusCodes.java;l=50
         */
        NotConnected,

        /**
         * A GATT writeCharacteristic request is not permitted on the remote device.
         *
         * See: [BluetoothStatusCodes.ERROR_GATT_WRITE_NOT_ALLOWED]
         * https://developer.android.com/reference/kotlin/android/bluetooth/BluetoothStatusCodes#error_gatt_write_not_allowed
         */
        WriteNotAllowed,

        /**
         * A GATT writeCharacteristic request is issued to a busy remote device.
         *
         * See: [BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY]
         * https://developer.android.com/reference/kotlin/android/bluetooth/BluetoothStatusCodes#error_gatt_write_request_busy
         */
        WriteRequestBusy,

        /**
         * Error code indicating that the caller does not have the [BLUETOOTH_CONNECT] permission.
         *
         * See: [BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION]
         * https://developer.android.com/reference/kotlin/android/bluetooth/BluetoothStatusCodes#error_missing_bluetooth_connect_permission
         */
        MissingBluetoothConnectPermission,

        /**
         * Error code indicating that the profile service is not bound. You can bind a profile service
         * by calling [BluetoothAdapter.getProfileProxy].
         *
         * See: [BluetoothStatusCodes.ERROR_PROFILE_SERVICE_NOT_BOUND]
         * https://developer.android.com/reference/kotlin/android/bluetooth/BluetoothStatusCodes#error_profile_service_not_bound
         */
        ProfileServiceNotBound,

        /**
         * Indicates that an unknown error has occurred.
         *
         * See: [BluetoothStatusCodes.ERROR_UNKNOWN]
         * https://developer.android.com/reference/kotlin/android/bluetooth/BluetoothStatusCodes#error_unknown
         */
        Unknown,
    }

    /**
     * Coding preference used when transmitting on [LE Coded PHY][Phy.LeCoded], as defined by
     * Android's `PHY_OPTION_*` constants on [BluetoothDevice]. Has no effect on other PHYs.
     */
    public enum class PhyOptions {

        /** No preferred coding (`PHY_OPTION_NO_PREFERRED`). */
        NoPreferred,

        /** Prefer S=2 coding (`PHY_OPTION_S2`). */
        S2,

        /** Prefer S=8 coding (`PHY_OPTION_S8`). */
        S8,
    }

    /** Transmitter ([tx]) and receiver ([rx]) PHY in use by a connection. */
    public data class ConnectionPhy(
        val tx: Phy,
        val rx: Phy,
    )

    /**
     * Get the type of the peripheral.
     *
     * Per [Making Android BLE work — part 1: Clearing the cache](https://medium.com/@martijn.van.welie/making-android-ble-work-part-1-a736dcd53b02#42d8),
     * when [type] is [Unknown][Type.Unknown], a scan should be performed before [connect].
     *
     * For apps targeting [R][Build.VERSION_CODES.R] or lower, [type] requires the
     * [BLUETOOTH][Manifest.permission.BLUETOOTH] permission which can be gained with a simple
     * `<uses-permission>` manifest tag.
     *
     * For apps targeting [S][Build.VERSION_CODES.S] or or higher, [type] requires the
     * [BLUETOOTH_CONNECT][Manifest.permission.BLUETOOTH_CONNECT] permission which can be gained
     * with `Activity.requestPermissions(String[], int)`.
     */
    @get:RequiresPermission(
        anyOf = ["android.permission.BLUETOOTH", "android.permission.BLUETOOTH_CONNECT"],
    )
    public val type: Type

    /**
     * Returns the hardware address of this [AndroidPeripheral].
     *
     * For example, "00:11:22:AA:BB:CC".
     */
    public val address: String

    public fun requestConnectionPriority(priority: Priority): Boolean

    /**
     * Clears Android's cached GATT database for this peripheral, so that the next service discovery reads the
     * services from the remote device instead of the cache. Useful when a peripheral changes its attribute table
     * (e.g. after a firmware update) without the stack noticing.
     *
     * Services already discovered for the current connection are unaffected: [disconnect] and [connect] again to
     * discover the fresh attribute table.
     *
     * Invokes the hidden `BluetoothGatt.refresh()` via reflection, so may stop working on a future Android release.
     *
     * @return `true` if the cache refresh was requested, `false` if the platform declined it or the hidden API was
     * unavailable.
     * @throws NotConnectedException if invoked without an established [connection][connect].
     */
    @ExperimentalKableApi
    public fun refreshGattCache(): Boolean

    /**
     * @see Peripheral.write
     * @throws NotConnectedException if invoked without an established [connection][connect].
     * @throws GattWriteException if underlying [BluetoothGatt] write operation call fails.
     */
    override suspend fun write(
        characteristic: Characteristic,
        data: ByteArray,
        writeType: WriteType,
    )

    /**
     * @see Peripheral.write
     * @throws NotConnectedException if invoked without an established [connection][connect].
     * @throws GattWriteException if underlying [BluetoothGatt] write operation call fails.
     */
    override suspend fun write(descriptor: Descriptor, data: ByteArray)

    /**
     * [StateFlow] of the most recently negotiated MTU. The MTU will change upon a successful
     * request to change the MTU (as configured via the [PeripheralBuilder.mtu] property), or if the
     * peripheral initiates an MTU change. [StateFlow]'s `value` will be `null` until MTU is
     * negotiated.
     */
    public val mtu: StateFlow<Int?>

    /**
     * [StateFlow] of the most recently reported PHY of the connection. Updated upon a successful
     * [setPreferredPhy] or [readPhy], or when the PHY changes (e.g. a change initiated by the
     * peripheral). [StateFlow]'s `value` will be `null` until the PHY is reported.
     */
    @ExperimentalKableApi
    public val phy: StateFlow<ConnectionPhy?>

    /**
     * Requests the preferred transmitter ([tx]) and receiver ([rx]) PHY for the current connection,
     * e.g. [LE 2M][Phy.Le2M] for higher throughput. Suspends until the PHY update completes, and
     * returns the PHY in use afterwards.
     *
     * The request is only a preference: the remote peripheral (or either Bluetooth controller) may
     * not support, or may reject, the requested PHY, in which case the returned [ConnectionPhy]
     * will differ from the requested one.
     *
     * Some Android Bluetooth stacks have been reported to not deliver a PHY update callback in
     * some situations, so callers should wrap this call in a `withTimeout`. Other operations (e.g.
     * reads and writes) are not blocked while waiting for the PHY update.
     *
     * @param options coding preference when [tx] or [rx] is [LE Coded][Phy.LeCoded].
     * @throws NotConnectedException if invoked without an established [connection][connect].
     * @throws GattStatusException if the PHY update failed.
     */
    @ExperimentalKableApi
    @RequiresApi(Build.VERSION_CODES.O)
    public suspend fun setPreferredPhy(
        tx: Phy,
        rx: Phy,
        options: PhyOptions = PhyOptions.NoPreferred,
    ): ConnectionPhy

    /**
     * Reads the transmitter and receiver PHY currently in use by the connection.
     *
     * Callers should wrap this call in a `withTimeout` (see [setPreferredPhy] for details).
     *
     * @throws NotConnectedException if invoked without an established [connection][connect].
     * @throws GattStatusException if reading the PHY failed.
     */
    @ExperimentalKableApi
    @RequiresApi(Build.VERSION_CODES.O)
    public suspend fun readPhy(): ConnectionPhy

    /**
     * This is an internal API and may be removed from a future release. If you are using it, please
     * open an issue and report your use case.
     */
    @InternalKableApi
    public val bluetoothDevice: BluetoothDevice
}
