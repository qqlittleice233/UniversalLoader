package art.qqlittleice.xposedloader

import art.qqlittleice.xposedcompat.transition.ApiLoader
import art.qqlittleice.xposedcompat.transition.LoadedPackageParam
import art.qqlittleice.xposedcompat.transition.ModulePackageParam
import art.qqlittleice.xposedcompat.transition.SystemServerLoadedParam
import art.qqlittleice.xposedcompat.transition.bridge.BridgeApi
import art.qqlittleice.xposedcompat.transition.bridge.ModernApiBridge
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam

class ModernApiLoader : XposedModule(), ApiLoader {

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        // Module loaded
    }

    private var sParam: XposedModuleInterface.SystemServerStartingParam? = null
    private var lParam: XposedModuleInterface.PackageLoadedParam? = null

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        sParam = param
        Loader.loadSystemEntry(this)
    }

    @android.annotation.SuppressLint("NewApi")
    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        lParam = param
        Loader.loadPackageEntry(this)
    }

    override fun getBridge(): BridgeApi = ModernApiBridge(this)

    override fun createModulePackageParam(): ModulePackageParam {
        return ModulePackageParam(moduleApplicationInfo.sourceDir)
    }

    @android.annotation.SuppressLint("NewApi")
    override fun createLoadedPackageParam(): LoadedPackageParam {
        return LoadedPackageParam(
            lParam!!.packageName,
            lParam!!.applicationInfo.processName,
            lParam!!.defaultClassLoader,
            lParam!!.isFirstPackage,
            lParam!!.applicationInfo
        )
    }

    override fun createSystemServerLoadedParam(): SystemServerLoadedParam {
        return SystemServerLoadedParam(sParam?.classLoader ?: ClassLoader.getSystemClassLoader())
    }
}