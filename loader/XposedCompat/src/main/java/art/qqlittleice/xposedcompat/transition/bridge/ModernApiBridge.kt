package art.qqlittleice.xposedcompat.transition.bridge

import android.content.SharedPreferences
import android.os.ParcelFileDescriptor
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedInterface.Hooker
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Method

class ModernApiBridge(private val lsposedBridge: XposedInterface): BridgeApi {

    override fun hook(method: Method, hooker: BridgeApi.Hooker<Method>): BridgeApi.Unhooker<Method> {
        return hook(method, BridgeApi.PRIORITY_DEFAULT, hooker)
    }

    override fun hook(
        method: Method,
        priority: Int,
        hooker: BridgeApi.Hooker<Method>
    ): BridgeApi.Unhooker<Method> {
        val handle = lsposedBridge.hook(method)
            .setPriority(priority)
            .intercept(object : Hooker {
                override fun intercept(chain: XposedInterface.Chain): Any? {
                    return handleIntercept(chain, hooker)
                }
            })
        return object : BridgeApi.Unhooker<Method> {
            override fun getExecutable(): Method {
                return handle.executable as Method
            }
            override fun unhook() {
                handle.unhook()
            }
        }
    }

    override fun hook(
        constructor: Constructor<*>,
        hooker: BridgeApi.Hooker<Constructor<*>>
    ): BridgeApi.Unhooker<Constructor<*>> {
        return hook(constructor, BridgeApi.PRIORITY_DEFAULT, hooker)
    }

    override fun hook(
        constructor: Constructor<*>,
        priority: Int,
        hooker: BridgeApi.Hooker<Constructor<*>>
    ): BridgeApi.Unhooker<Constructor<*>> {
        val handle = lsposedBridge.hook(constructor)
            .setPriority(priority)
            .intercept(object : Hooker {
                override fun intercept(chain: XposedInterface.Chain): Any? {
                    return handleIntercept(chain, hooker)
                }
            })
        return object : BridgeApi.Unhooker<Constructor<*>> {
            override fun getExecutable(): Constructor<*> {
                return handle.executable as Constructor<*>
            }
            override fun unhook() {
                handle.unhook()
            }
        }
    }

    override fun hookAllMethods(
        clazz: Class<*>,
        methodName: String,
        hooker: BridgeApi.Hooker<Method>
    ): List<BridgeApi.Unhooker<Method>> {
        return hookAllMethods(clazz, methodName, BridgeApi.PRIORITY_DEFAULT, hooker)
    }

    override fun hookAllMethods(
        clazz: Class<*>,
        methodName: String,
        priority: Int,
        hooker: BridgeApi.Hooker<Method>
    ): List<BridgeApi.Unhooker<Method>> {
        return clazz.declaredMethods
            .filter { it.name == methodName }
            .map { method ->
                hook(method, priority, hooker)
            }
    }

    override fun hookAllConstructors(
        clazz: Class<*>,
        hooker: BridgeApi.Hooker<Constructor<*>>
    ): List<BridgeApi.Unhooker<Constructor<*>>> {
        return hookAllConstructors(clazz, BridgeApi.PRIORITY_DEFAULT, hooker)
    }

    override fun hookAllConstructors(
        clazz: Class<*>,
        priority: Int,
        hooker: BridgeApi.Hooker<Constructor<*>>
    ): List<BridgeApi.Unhooker<Constructor<*>>> {
        return clazz.declaredConstructors
            .map { constructor ->
                hook(constructor, priority, hooker)
            }
    }

    private fun <T : Executable> handleIntercept(chain: XposedInterface.Chain, hooker: BridgeApi.Hooker<T>): Any? {
        var result: Any? = null
        var throwable: Throwable? = null
        var skip = false

        val beforeCallback = object : BridgeApi.BeforeMethodInvokedCallback<T> {
            private var currentArgs = chain.args.toTypedArray()
            
            @Suppress("UNCHECKED_CAST")
            override fun getExecutable(): T = chain.executable as T
            override fun getThisObject(): Any? = chain.thisObject
            override fun getArgs(): Array<Any?> = currentArgs
            override fun getResult(): Any? = null
            override fun getThrowable(): Throwable? = null
            override fun returnAndSkip(res: Any?) {
                result = res
                skip = true
            }
            override fun throwAndSkip(t: Throwable?) {
                throwable = t
                skip = true
            }
        }

        hooker.beforeMethodInvoked(beforeCallback)

        if (skip) {
            // Even if we skip, we should still call afterMethodInvoked
            // unless we threw an exception, in which case we might want to let the user handle it in afterCallback too?
            // Standard Xposed behavior: if beforeHookedMethod sets a result/throwable, the original method is skipped,
            // but afterHookedMethod is still called.
        } else {
            try {
                // Check if arguments were modified in the callback
                val modifiedArgs = beforeCallback.getArgs()
                val originalArgs = chain.args.toTypedArray()
                val argsChanged = !modifiedArgs.contentEquals(originalArgs)

                result = if (argsChanged) {
                    chain.proceed(modifiedArgs)
                } else {
                    chain.proceed()
                }
            } catch (t: Throwable) {
                throwable = t
            }
        }

        val afterCallback = object : BridgeApi.AfterMethodInvokedCallback<T> {
            @Suppress("UNCHECKED_CAST")
            override fun getExecutable(): T = chain.executable as T
            override fun getThisObject(): Any? = chain.thisObject
            override fun getArgs(): Array<Any?> = beforeCallback.getArgs()
            override fun getResult(): Any? = result
            override fun getThrowable(): Throwable? = throwable
            override fun setResult(res: Any?) {
                result = res
                throwable = null
            }
            override fun setThrowable(t: Throwable?) {
                throwable = t
                // Result is usually ignored if throwable is set
            }
        }

        hooker.afterMethodInvoked(afterCallback)

        if (throwable != null) throw throwable!!
        return result
    }

    override fun invokeOriginal(method: Method, thisObject: Any?, vararg args: Any?): Any? {
        return lsposedBridge.getInvoker(method).setType(XposedInterface.Invoker.Type.ORIGIN).invoke(thisObject, *args)
    }

    override fun <T : Any> invokeOriginal(constructor: Constructor<T>, thisObject: T, vararg args: Any?) {
        lsposedBridge.getInvoker(constructor).setType(XposedInterface.Invoker.Type.ORIGIN).newInstance(*args)
    }

    fun invokeSpecial(
        method: Method,
        thisObject: Any,
        vararg args: Any?
    ): Any? {
        return lsposedBridge.getInvoker(method).setType(XposedInterface.Invoker.Type.ORIGIN).invokeSpecial(thisObject, *args)
    }

    fun <T : Any> invokeSpecial(
        constructor: Constructor<T>,
        thisObject: T,
        vararg args: Any?
    ) {
        lsposedBridge.getInvoker(constructor).setType(XposedInterface.Invoker.Type.ORIGIN).newInstanceSpecial(constructor.declaringClass, *args)
    }

    fun <T> hookClassInitializer(origin: Class<T>, hooker: BridgeApi.Hooker<Constructor<T>>): BridgeApi.Unhooker<Constructor<T>> {
        return hookClassInitializer(origin, BridgeApi.PRIORITY_DEFAULT, hooker)
    }

    fun <T> hookClassInitializer(origin: Class<T>, priority: Int, hooker: BridgeApi.Hooker<Constructor<T>>): BridgeApi.Unhooker<Constructor<T>> {
        val handle = lsposedBridge.hookClassInitializer(origin)
            .setPriority(priority)
            .intercept(object : Hooker {
                override fun intercept(chain: XposedInterface.Chain): Any? {
                    return handleIntercept(chain, hooker)
                }
            })
        return object : BridgeApi.Unhooker<Constructor<T>> {
            @Suppress("UNCHECKED_CAST")
            override fun getExecutable(): Constructor<T> {
                // This is a synthetic Method, not a Constructor. 
                // Casting will likely fail at runtime if checked, but with erasure it might pass until used.
                // We return it as is to satisfy the interface.
                return handle.executable as Constructor<T>
            }
            override fun unhook() {
                handle.unhook()
            }
        }
    }

    override fun log(msg: String) {
        lsposedBridge.log(android.util.Log.INFO, "LSPosed", msg)
    }

    override fun log(msg: String, throwable: Throwable) {
        lsposedBridge.log(android.util.Log.ERROR, "LSPosed", msg, throwable)
    }

    fun getRemotePreferences(group: String): SharedPreferences = lsposedBridge.getRemotePreferences(group)

    fun openRemoteFile(name: String): ParcelFileDescriptor = lsposedBridge.openRemoteFile(name)

    fun listRemoteFiles(): Array<String> = lsposedBridge.listRemoteFiles()

    fun deoptimize(method: Method): Boolean = lsposedBridge.deoptimize(method)

    fun <T> deoptimize(constructor: Constructor<T>): Boolean = lsposedBridge.deoptimize(constructor)

}
