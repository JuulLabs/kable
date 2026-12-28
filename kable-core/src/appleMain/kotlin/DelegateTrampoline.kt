@file:OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)

package com.juul.kable

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaque
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCClass
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.convert
import kotlinx.cinterop.cstr
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.interpretObjCPointer
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSUUID
import platform.darwin.NSObject
import platform.objc.OBJC_ASSOCIATION_RETAIN_NONATOMIC
import platform.objc.class_addMethod
import platform.objc.class_createInstance
import platform.objc.class_getInstanceMethod
import platform.objc.method_getTypeEncoding
import platform.objc.objc_getAssociatedObject
import platform.objc.objc_setAssociatedObject
import platform.posix.RTLD_DEFAULT
import platform.posix.dlsym
import platform.posix.size_t

private val delegateKey = NSSelectorFromString("kableDelegate")

/** Objective-C class (i.e. not known to the Kotlin runtime) that forwards all messages to its associated delegate. */
private val trampolineClass: ObjCClass by lazy {
    // Unique name, as an app may contain multiple Kotlin frameworks that each have their own copy of Kable.
    createObjCClass(name = "KableDelegateTrampoline-${NSUUID().UUIDString}").apply {
        overrideMethod(
            "respondsToSelector:",
            staticCFunction { self: COpaquePointer?, _: COpaquePointer?, selector: COpaquePointer? ->
                delegateOf(self).respondsToSelector(selector)
            }.reinterpret(),
        )
        overrideMethod(
            "forwardingTargetForSelector:",
            staticCFunction { self: COpaquePointer?, _: COpaquePointer?, _: COpaquePointer? ->
                interpretCPointer<COpaque>(delegateOf(self).objcPtr())
            }.reinterpret(),
        )
    }
}

/**
 * Wraps [delegate] in a plain Objective-C object that forwards all messages to [delegate].
 *
 * Core Bluetooth holds its delegates weakly. Loading a weak reference to a Kotlin object calls into the
 * Kotlin runtime while the Objective-C runtime holds a lock, which can deadlock with the garbage collector:
 * https://youtrack.jetbrains.com/issue/KT-80769
 *
 * The returned object holds a strong reference to [delegate]. As Core Bluetooth doesn't hold a strong
 * reference to the returned object, the caller must.
 */
internal fun <T : Any> delegateTrampoline(delegate: T): T = autoreleasepool {
    val trampoline = class_createInstance(trampolineClass, 0.convert())!!
    objc_setAssociatedObject(trampoline, delegateKey, delegate, OBJC_ASSOCIATION_RETAIN_NONATOMIC.convert())
    interpretObjCPointer(trampoline.objcPtr())
}

private fun delegateOf(trampoline: COpaquePointer?): NSObject =
    objc_getAssociatedObject(interpretObjCPointer<NSObject>(trampoline!!.rawValue), delegateKey) as NSObject

/**
 * Functions are looked up via [dlsym] because their `platform.objc` counterparts convert the class to a Kotlin
 * object, which sends a message to the class. That aborts the process when the class isn't registered yet.
 */
private fun createObjCClass(name: String): ObjCClass {
    val allocateClassPair = dlsym(RTLD_DEFAULT, "objc_allocateClassPair")!!
        .reinterpret<CFunction<(COpaquePointer?, CPointer<ByteVar>?, size_t) -> COpaquePointer?>>()
    val registerClassPair = dlsym(RTLD_DEFAULT, "objc_registerClassPair")!!
        .reinterpret<CFunction<(COpaquePointer?) -> Unit>>()

    val superclass = interpretCPointer<COpaque>(NSObject.`class`().objcPtr())
    val pointer = memScoped { allocateClassPair(superclass, name.cstr.ptr, 0.convert()) }!!
    registerClassPair(pointer)
    return interpretObjCPointer(pointer.rawValue)
}

private fun ObjCClass.overrideMethod(
    selector: String,
    implementation: CPointer<CFunction<() -> Unit>>,
) {
    val sel = NSSelectorFromString(selector)
    val types = method_getTypeEncoding(class_getInstanceMethod(NSObject.`class`(), sel))?.toKString()
    class_addMethod(this, sel, implementation, types)
}
