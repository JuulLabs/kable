package com.juul.kable

import platform.CoreBluetooth.CBConnectPeripheralOptionEnableTransportBridgingKey

internal actual fun transportBridgingConnectOptions(): Map<Any?, *>? =
    mapOf(CBConnectPeripheralOptionEnableTransportBridgingKey to true)
