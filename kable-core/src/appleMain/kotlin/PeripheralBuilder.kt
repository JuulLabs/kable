package com.juul.kable

import com.juul.kable.logs.Logging
import com.juul.kable.logs.LoggingBuilder
import kotlinx.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration

public actual class ServicesDiscoveredPeripheral internal constructor(
    private val peripheral: CoreBluetoothPeripheral,
) {

    @Throws(CancellationException::class, IOException::class, NotConnectedException::class)
    public actual suspend fun read(
        characteristic: Characteristic,
    ): ByteArray = peripheral.read(characteristic)

    @Throws(CancellationException::class, IOException::class, NotConnectedException::class)
    public actual suspend fun read(
        descriptor: Descriptor,
    ): ByteArray = peripheral.read(descriptor)

    @Throws(CancellationException::class, IOException::class, NotConnectedException::class)
    public actual suspend fun write(
        characteristic: Characteristic,
        data: ByteArray,
        writeType: WriteType,
    ) {
        peripheral.write(characteristic, data, writeType)
    }

    @Throws(CancellationException::class, IOException::class, NotConnectedException::class)
    public actual suspend fun write(
        descriptor: Descriptor,
        data: ByteArray,
    ) {
        peripheral.write(descriptor, data)
    }
}

public actual class PeripheralBuilder internal actual constructor() {

    internal var logging: Logging = Logging()
    public actual fun logging(init: LoggingBuilder) {
        val logging = Logging()
        logging.init()
        this.logging = logging
    }

    internal var onServicesDiscovered: ServicesDiscoveredAction = {}
    public actual fun onServicesDiscovered(action: ServicesDiscoveredAction) {
        onServicesDiscovered = action
    }

    internal var observationExceptionHandler: ObservationExceptionHandler = { cause -> throw cause }
    public actual fun observationExceptionHandler(handler: ObservationExceptionHandler) {
        observationExceptionHandler = handler
    }

    public actual var disconnectTimeout: Duration = defaultDisconnectTimeout

    public actual var forceCharacteristicEqualityByUuid: Boolean = false

    public actual var writeWithoutResponseTimeout: Duration = defaultWriteWithoutResponseTimeout

    /**
     * Whether the system brings up the classic Bluetooth profiles of the peripheral (e.g. HFP) when
     * connected over Bluetooth Low Energy, for a peripheral that supports Cross-Transport Key
     * Derivation. Only supported on iOS, ignored on other Apple platforms.
     *
     * See [CBConnectPeripheralOptionEnableTransportBridgingKey](https://developer.apple.com/documentation/corebluetooth/cbconnectperipheraloptionenabletransportbridgingkey)
     * for more details.
     */
    public var transportBridging: Boolean = false
}
