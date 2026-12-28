@file:OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)

package com.juul.kable.test

import com.juul.kable.CentralManagerDelegate
import com.juul.kable.delegateTrampoline
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreBluetooth.CBCentralManagerDelegateProtocol
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSXMLParser
import platform.Foundation.NSXMLParserDelegateProtocol
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.darwin.NSObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DelegateTrampolineTest {

    @Test
    fun trampoline_respondsToSameSelectorsAsDelegate() {
        val trampoline = delegateTrampoline<CBCentralManagerDelegateProtocol>(CentralManagerDelegate())

        // Implemented by `CentralManagerDelegate`.
        assertTrue { trampoline.respondsToSelector(NSSelectorFromString("centralManagerDidUpdateState:")) }
        assertTrue { trampoline.respondsToSelector(NSSelectorFromString("centralManager:willRestoreState:")) }
        // Not implemented by `CentralManagerDelegate`.
        assertFalse {
            trampoline.respondsToSelector(
                NSSelectorFromString("centralManager:connectionEventDidOccur:forPeripheral:"),
            )
        }
    }

    @Test
    fun trampoline_asDelegate_forwardsCallbacks() {
        val elements = mutableListOf<String>()
        val delegate = object : NSObject(), NSXMLParserDelegateProtocol {
            override fun parser(
                parser: NSXMLParser,
                didStartElement: String,
                namespaceURI: String?,
                qualifiedName: String?,
                attributes: Map<Any?, *>,
            ) {
                elements += didStartElement
            }
        }
        val trampoline = delegateTrampoline<NSXMLParserDelegateProtocol>(delegate)

        val xml = NSString.create(string = "<a><b/></a>").dataUsingEncoding(NSUTF8StringEncoding)!!
        val parser = NSXMLParser(data = xml)
        parser.delegate = trampoline

        assertTrue { parser.parse() }
        assertEquals(listOf("a", "b"), elements)
    }
}
