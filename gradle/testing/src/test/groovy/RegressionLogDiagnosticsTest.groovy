import org.junit.jupiter.api.Test

class RegressionLogDiagnosticsTest {
    @Test void anIncompleteReportStillMarksACompletedLaunch() {
        def log = '''[01:02:03] [Render thread/INFO] (Minecraft) Using graphics backend Vulkan, test driver
[01:02:04] [Render thread/INFO] (Portalix) PORTALIX REGRESSION neoforge-sodium-vulkan: incomplete 11 groups'''
        assert RegressionLogDiagnostics.launchIssues(log, 'neoforge-sodium-vulkan', 'vulkan').isEmpty()
    }

    @Test void everyLoaderErrorIsFatalRegardlessOfPackage() {
        ['[01:02:03] [Render thread/ERROR] (Minecraft) Resource cleanup failed',
         '[01:02:03] [Render thread/ERROR] [another.mod/]: Resource cleanup failed',
         '[01:02:03] [Render thread/ERROR]: Resource cleanup failed'].each { line ->
            def issues = RegressionLogDiagnostics.inspect(line)
            assert issues.size() == 1 && issues[0].fatal
        }
    }

    @Test void aDeferredServicesKeyTimeoutDoesNotInvalidateAnOfflineGameTest() {
        def log = '''[01:02:05] [Yggdrasil Key Fetcher/ERROR] (Minecraft) Failed to request yggdrasil public key
com.mojang.authlib.exceptions.MinecraftClientException: Failed to read from https://api.minecraftservices.com/publickeys due to Read timed out
\tat com.mojang.authlib.minecraft.client.MinecraftClient.readInputStream(MinecraftClient.java:111)
Caused by: java.net.SocketTimeoutException: Read timed out
\tat java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:278)'''
        assert RegressionLogDiagnostics.inspect(log, true)*.category == ['offline-auth-unavailable']
        assert RegressionLogDiagnostics.inspect(log).any { it.fatal }
        assert RegressionLogDiagnostics.inspect(log.replace('Yggdrasil Key Fetcher', 'Server thread'), true).any { it.fatal }
        assert RegressionLogDiagnostics.inspect(log.replace('SocketTimeoutException', 'SocketException'), true).any { it.fatal }
        assert RegressionLogDiagnostics.inspect(log.replace('] (Minecraft) ', ']: '), true)*.category ==
            ['offline-auth-unavailable']
        def servicesLog = log.replace('Yggdrasil Key Fetcher', 'Minecraft Services Discovery')
            .replace('yggdrasil public key', 'Minecraft Services public key')
        assert RegressionLogDiagnostics.inspect(servicesLog, true)*.category == ['offline-auth-unavailable']
        assert RegressionLogDiagnostics.inspect(servicesLog).any { it.fatal }
        assert RegressionLogDiagnostics.inspect(servicesLog.replace('/publickeys ', '/profiles '), true).any { it.fatal }
    }

    @Test void failedServicesDiscoveryDoesNotInvalidateAnOfflineGameTest() {
        def log = '''[01:02:05] [Minecraft Services Discovery/WARN] (Minecraft) Failed to connect
com.mojang.authlib.exceptions.MinecraftClientException: Failed to read from https://discovery.minecraftservices.com/minecraft/client due to Read timed out
\tat knot//com.mojang.authlib.services.MinecraftServicesDiscoveryService.lambda$createDiscoverySupplier$1(MinecraftServicesDiscoveryService.java:76)
Caused by: java.net.SocketTimeoutException: Read timed out
\tat java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:278)
[01:02:06] [Minecraft Services Discovery/WARN] (Minecraft) Failed to connect
com.mojang.authlib.exceptions.MinecraftClientException: Services are unavailable
\tat knot//com.mojang.authlib.services.MinecraftServicesDiscoveryService.getEndpoint(MinecraftServicesDiscoveryService.java:139)
\tat knot//com.mojang.authlib.services.MinecraftServicesDiscoveryService.lambda$getServicesKeySet$2(MinecraftServicesDiscoveryService.java:117)'''
        assert RegressionLogDiagnostics.inspect(log, true)*.category == ['offline-auth-unavailable', 'offline-auth-unavailable']
        assert RegressionLogDiagnostics.inspect(log).every { it.fatal }
        assert RegressionLogDiagnostics.inspect(log.replace('getServicesKeySet', 'getSessionService'), true).last().fatal
    }

    @Test void offlineDiscoveryDnsFailureIsSpecificToTheVanillaService() {
        def log = '''[01:02:05] [Minecraft Services Discovery/WARN] (Minecraft) Failed to connect
com.mojang.authlib.exceptions.MinecraftClientException: Failed to read from https://discovery.minecraftservices.com/minecraft/client due to discovery.minecraftservices.com
	 at com.mojang.authlib.services.MinecraftServicesDiscoveryService.getEndpoint(MinecraftServicesDiscoveryService.java:139)
Caused by: java.net.UnknownHostException: discovery.minecraftservices.com'''
        assert RegressionLogDiagnostics.inspect(log, true).every { !it.fatal }
        assert RegressionLogDiagnostics.inspect(log).any { it.fatal }
        assert RegressionLogDiagnostics.inspect(log.replace('/minecraft/client ', '/other '), true).any { it.fatal }
        assert RegressionLogDiagnostics.inspect(log.replace('Discovery/WARN', 'Discovery/ERROR'), true).any { it.fatal }
    }

    @Test void recognizesACompletedRunInFabricProductionLogs() {
        def log = '''[01:02:03] [Render thread/INFO]: Using graphics backend OpenGL, test driver
[01:02:04] [Render thread/INFO]: PORTALIX REGRESSION fabric-native-opengl: passed 12 groups'''
        assert RegressionLogDiagnostics.launchIssues(log, 'fabric-native-opengl', 'opengl').isEmpty()
        assert RegressionLogDiagnostics.inspect(log).isEmpty()
    }

    @Test void nativeGraphicsErrorsCannotHideInInfoCallbacks() {
        def issues = RegressionLogDiagnostics.inspect('[01:02:03] [Render thread/INFO] (Minecraft) '
            + 'OpenGL debug message: id=2, source=API, type=ERROR, severity=HIGH, message=GL_INVALID_VALUE')
        assert issues.size() == 1 && issues[0].fatal
    }

    @Test void fullLogIncludesLateFailuresAndKeepsOrdinaryWarningsVisible() {
        def issues = RegressionLogDiagnostics.inspect('''[01:02:03] [main/WARN] (FMLConfig) Added missing default option
[01:02:04] [Render thread/INFO] (Minecraft) All regression cases passed
[01:02:05] [Render thread/ERROR] (Portalix) Resource cleanup failed
java.lang.IllegalStateException: leaked texture''')
        assert issues.size() == 2
        assert !issues[0].fatal && issues[1].fatal
    }
}
