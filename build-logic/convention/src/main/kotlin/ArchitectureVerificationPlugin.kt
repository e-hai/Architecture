import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import java.io.File

/**
 * 工程架构红线自动化校验插件（L5 门禁）。
 * 挂载于根工程，提供 `./gradlew verifyArchitecture` 任务，强制守护 AGENTS.md 中的十二项核心架构边界。
 */
class ArchitectureVerificationPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.tasks.register("verifyArchitecture") {
            group = "verification"
            description =
                "校验 KMP 三级模块化隔离、9 大原生委托 Kit 纯 commonMain 约束、Fake over Mock、AGP 9.0、Obj-C init 命名、iOS SDK 隔离、禁裸日志、Delegate 对称性、数据层边界、Swift @Throws 契约与依赖准入白名单。"

            val rootDir = target.rootDir
            doLast {
                val violations = verify(rootDir)

                if (violations.isNotEmpty()) {
                    val report = violations.joinToString(separator = "\n") { "  - $it" }
                    throw GradleException(
                        "架构红线校验失败（发现 ${violations.size} 处违规）：\n$report",
                    )
                }
                logger.lifecycle("[verifyArchitecture] 全部 12 项架构红线校验通过。")
            }
        }
    }

    /**
     * 对指定工程根目录 [rootDir] 执行全部 12 项架构红线校验，返回违规清单。
     */
    internal fun verify(rootDir: File): List<String> {
        val violations = mutableListOf<String>()
        checkPureCommonDelegateKits(rootDir, violations)
        checkNativeSdkIsolation(rootDir, violations)
        checkModuleDependencyDirection(rootDir, violations)
        checkFakeOverMock(rootDir, violations)
        checkAgp9Compliance(rootDir, violations)
        checkObjCInitNaming(rootDir, violations)
        checkIosNativeSdkIsolation(rootDir, violations)
        checkNoRawLogging(rootDir, violations)
        checkDelegateSymmetry(rootDir, violations)
        checkFeatureDataLayerBoundary(rootDir, violations)
        checkSwiftThrowsContract(rootDir, violations)
        DependencyAllowlistChecker.check(rootDir, violations)
        return violations
    }

    private fun checkPureCommonDelegateKits(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val delegateKits =
            listOf("log", "crashreport", "analytics", "abtesting", "mmp", "ads", "pay", "push", "video")
        delegateKits.forEach { kit ->
            val kitDir = File(rootDir, "core/$kit")
            if (!kitDir.isDirectory) return@forEach
            listOf("androidMain", "iosMain").forEach { forbiddenSourceSet ->
                val srcDir = File(kitDir, "src/$forbiddenSourceSet")
                if (srcDir.exists()) {
                    violations.add(
                        "[范式 A 违规] :core:$kit 必须为 100% 纯 commonMain 契约模块，禁止存在 src/$forbiddenSourceSet 目录",
                    )
                }
            }
        }
    }

    private fun checkNativeSdkIsolation(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val scanRoots = mutableListOf(File(rootDir, "shared/src"), File(rootDir, "features"))
        File(rootDir, "core")
            .listFiles { file -> file.isDirectory && file.name != "pag" }
            ?.forEach { scanRoots.add(File(it, "src")) }

        val forbiddenImportPrefixes =
            listOf(
                "import io.github.pagkit.",
                "import com.kit.",
                "import com.google.android.gms.ads.",
                "import com.appsflyer.",
                "import com.google.firebase.",
                "import org.libpag.",
            )

        scanKotlinFiles(rootDir, scanRoots) { file, lineNumber, line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("import ")) {
                val matched = forbiddenImportPrefixes.firstOrNull { trimmed.startsWith(it) }
                if (matched != null) {
                    val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
                    violations.add(
                        "[原生 SDK 泄露] $relPath:$lineNumber 禁止在宿主 delegates 之外直接导入原生包 ($matched)",
                    )
                }
            }
        }
    }

    private fun checkModuleDependencyDirection(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        File(rootDir, "core")
            .listFiles { file -> file.isDirectory }
            ?.map { File(it, "build.gradle.kts") }
            ?.filter { it.isFile }
            ?.forEach { buildFile ->
                scanNonCommentLines(buildFile) { lineNumber, line ->
                    if (FORBIDDEN_CORE_DEP_REGEX.containsMatchIn(line)) {
                        val rel = buildFile.relativeTo(rootDir).invariantSeparatorsPath
                        violations.add("[反向依赖违规] $rel:$lineNumber :core 模块严禁依赖 :features / :shared / :androidApp")
                    }
                }
            }

        File(rootDir, "features")
            .listFiles { file -> file.isDirectory }
            ?.forEach { featureDir ->
                val featureName = featureDir.name
                val apiBuild = File(featureDir, "api/build.gradle.kts")
                if (apiBuild.isFile) {
                    scanNonCommentLines(apiBuild) { lineNumber, line ->
                        if (FEATURE_IMPL_DEP_REGEX.containsMatchIn(line)) {
                            val rel = apiBuild.relativeTo(rootDir).invariantSeparatorsPath
                            violations.add("[API 隔离违规] $rel:$lineNumber :api 模块严禁依赖任何 :impl 模块")
                        }
                    }
                }

                val implBuild = File(featureDir, "impl/build.gradle.kts")
                if (implBuild.isFile) {
                    scanNonCommentLines(implBuild) { lineNumber, line ->
                        val match = OTHER_FEATURE_IMPL_REGEX.find(line)
                        if (match != null) {
                            val targetFeature = match.groupValues[1].ifEmpty { match.groupValues[2] }
                            if (targetFeature != featureName) {
                                val rel = implBuild.relativeTo(rootDir).invariantSeparatorsPath
                                violations.add(
                                    "[Feature 越界违规] $rel:$lineNumber 禁止依赖其他特性的 impl ($targetFeature)，仅允许依赖对应 api",
                                )
                            }
                        }
                    }
                }
            }
    }

    private fun checkFakeOverMock(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val candidateFiles = mutableListOf<File>()
        File(rootDir, "gradle/libs.versions.toml").takeIf { it.isFile }?.let(candidateFiles::add)
        rootDir
            .walkTopDown()
            .onEnter { dir -> dir.name !in IGNORED_DIRS }
            .filter { file ->
                file.isFile &&
                    (file.name.endsWith(".gradle.kts") || file.name.endsWith(".kt"))
            }.forEach(candidateFiles::add)

        candidateFiles.forEach { file ->
            scanNonCommentLines(file) { lineNumber, line ->
                val isImportOrBuildConfig = !file.name.endsWith(".kt") || line.startsWith("import ")
                if (isImportOrBuildConfig && FORBIDDEN_MOCK_REGEX.containsMatchIn(line)) {
                    val rel = file.relativeTo(rootDir).invariantSeparatorsPath
                    violations.add("[Fake over Mock 违规] $rel:$lineNumber 严禁引入动态 Mock 框架 (mockk/mockito/powermock)")
                }
            }
        }
    }

    private fun checkAgp9Compliance(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val gradleProps = File(rootDir, "gradle.properties")
        if (gradleProps.isFile) {
            gradleProps.readLines().forEachIndexed { idx, raw ->
                val line = raw.trim()
                if (!line.startsWith("#") &&
                    (line.contains("android.builtInKotlin=false") || line.contains("android.newDsl=false"))
                ) {
                    violations.add("[AGP 9.0 规范违规] gradle.properties:${idx + 1} 严禁开启降级开关 ($line)")
                }
            }
        }

        rootDir
            .walkTopDown()
            .onEnter { dir -> dir.name !in IGNORED_DIRS }
            .filter { it.isFile && it.name.endsWith(".gradle.kts") }
            .forEach { buildFile ->
                scanNonCommentLines(buildFile) { lineNumber, line ->
                    if (FORBIDDEN_AGP_LEGACY_REGEX.containsMatchIn(line)) {
                        val rel = buildFile.relativeTo(rootDir).invariantSeparatorsPath
                        violations.add(
                            "[AGP 9.0 规范违规] $rel:$lineNumber 严禁使用旧插件 com.android.library / org.jetbrains.kotlin.android",
                        )
                    }
                }
            }
    }

    private fun checkObjCInitNaming(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val scanRoots = mutableListOf(File(rootDir, "shared/src/commonMain"))
        File(rootDir, "core")
            .listFiles { file -> file.isDirectory }
            ?.forEach { scanRoots.add(File(it, "src/commonMain")) }

        scanKotlinFiles(rootDir, scanRoots) { file, lineNumber, rawLine ->
            val trimmed = rawLine.trim()
            if (isNonCommentCodeLine(trimmed) && FORBIDDEN_OBJC_INIT_REGEX.containsMatchIn(trimmed)) {
                val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
                violations.add(
                    "[Obj-C 导出命名违规] $relPath:$lineNumber 跨端公开/内部初始化方法禁止以 init 开头，请统一使用 doInit* 命名",
                )
            }
        }
    }

    private fun checkIosNativeSdkIsolation(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val iosSources = File(rootDir, "iosApp/Sources")
        if (!iosSources.isDirectory) return

        iosSources
            .walkTopDown()
            .onEnter { dir -> dir.name !in IGNORED_DIRS }
            .filter { it.isFile && it.extension == "swift" }
            .forEach { file ->
                val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
                if (relPath.startsWith("iosApp/Sources/Bridge/")) return@forEach

                scanNonCommentLines(file) { lineNumber, line ->
                    val module = SWIFT_IMPORT_REGEX.find(line)?.groupValues?.getOrNull(1)
                    if (module != null && module in FORBIDDEN_IOS_NATIVE_MODULES) {
                        violations.add(
                            "[iOS 原生 SDK 泄露] $relPath:$lineNumber 禁止在 iosApp/Sources/Bridge/ 之外直接导入原生 SDK ($module)",
                        )
                    }
                }
            }
    }

    private fun checkNoRawLogging(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val kotlinBusinessRoots =
            mutableListOf(
                File(rootDir, "shared/src"),
                File(rootDir, "androidApp/src"),
            )
        File(rootDir, "features")
            .listFiles { file -> file.isDirectory }
            ?.forEach { kotlinBusinessRoots.add(File(it, "src")) }

        scanKotlinFiles(rootDir, kotlinBusinessRoots) { file, lineNumber, rawLine ->
            val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
            if (isTestSourcePath(relPath) || file.name == "AndroidLogDelegate.kt") return@scanKotlinFiles
            val trimmed = rawLine.trim()
            if (isNonCommentCodeLine(trimmed) && FORBIDDEN_KOTLIN_RAW_LOG_REGEX.containsMatchIn(trimmed)) {
                violations.add(
                    "[裸日志违规] $relPath:$lineNumber 禁止绕过 CoreLog 使用裸 println / android.util.Log",
                )
            }
        }

        val coreRoots =
            File(rootDir, "core")
                .listFiles { file -> file.isDirectory && file.name != "log" }
                ?.map { File(it, "src") }
                .orEmpty()
        scanKotlinFiles(rootDir, coreRoots) { file, lineNumber, rawLine ->
            val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
            if (isTestSourcePath(relPath)) return@scanKotlinFiles
            val trimmed = rawLine.trim()
            if (isNonCommentCodeLine(trimmed) && FORBIDDEN_ANDROID_UTIL_LOG_REGEX.containsMatchIn(trimmed)) {
                violations.add(
                    "[裸日志违规] $relPath:$lineNumber :core 模块禁止使用 android.util.Log",
                )
            }
        }

        val iosSources = File(rootDir, "iosApp/Sources")
        if (iosSources.isDirectory) {
            iosSources
                .walkTopDown()
                .onEnter { dir -> dir.name !in IGNORED_DIRS }
                .filter { it.isFile && it.extension == "swift" }
                .forEach { file ->
                    val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
                    scanNonCommentLines(file) { lineNumber, line ->
                        if (FORBIDDEN_SWIFT_RAW_LOG_REGEX.containsMatchIn(line)) {
                            violations.add(
                                "[裸日志违规] $relPath:$lineNumber 禁止绕过 CoreLog.shared 使用裸 print / NSLog",
                            )
                        }
                    }
                }
        }
    }

    private fun checkDelegateSymmetry(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val androidKotlinRoot = File(rootDir, "androidApp/src/main/kotlin")
        val iosDelegatesDir = File(rootDir, "iosApp/Sources/Bridge/Delegates")

        DELEGATE_KIT_PASCAL_NAMES.forEach { (kit, pascal) ->
            if (!File(rootDir, "core/$kit").isDirectory) return@forEach

            val expectedAndroidFile = "Android${pascal}Delegate.kt"
            val hasAndroidDelegate =
                androidKotlinRoot.isDirectory &&
                    androidKotlinRoot
                        .walkTopDown()
                        .any { it.isFile && it.name == expectedAndroidFile }
            if (!hasAndroidDelegate) {
                violations.add(
                    "[双端 Delegate 对称性违规] 存在 :core:$kit 但缺少 Android 宿主委托文件 $expectedAndroidFile",
                )
            }

            val expectedIosFile = File(iosDelegatesDir, "Ios${pascal}Delegate.swift")
            if (!expectedIosFile.isFile) {
                violations.add(
                    "[双端 Delegate 对称性违规] 存在 :core:$kit 但缺少 iOS 宿主委托文件 iosApp/Sources/Bridge/Delegates/Ios${pascal}Delegate.swift",
                )
            }
        }
    }

    private fun checkFeatureDataLayerBoundary(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val featureRoots =
            File(rootDir, "features")
                .listFiles { file -> file.isDirectory }
                ?.map { File(it, "src") }
                .orEmpty()
        scanKotlinFiles(rootDir, featureRoots) { file, lineNumber, rawLine ->
            val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
            if (isTestSourcePath(relPath)) return@scanKotlinFiles
            val trimmed = rawLine.trim()
            if (FORBIDDEN_FEATURE_DATA_IMPORT_REGEX.containsMatchIn(trimmed)) {
                violations.add(
                    "[数据层边界违规] $relPath:$lineNumber features 层禁止直接导入 DTO/Entity，请通过 Domain Model 传递",
                )
            }
        }
    }

    private fun checkSwiftThrowsContract(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val exportedModules = mutableListOf(File(rootDir, "shared"))
        val sharedBuildFile = File(rootDir, "shared/build.gradle.kts")
        if (sharedBuildFile.isFile) {
            scanNonCommentLines(sharedBuildFile) { _, line ->
                val match = EXPORT_CORE_MODULE_REGEX.find(line)
                if (match != null) {
                    exportedModules.add(File(rootDir, "core/${match.groupValues[1]}"))
                }
            }
        }

        val scanRoots =
            exportedModules.flatMap { modDir ->
                listOf(File(modDir, "src/commonMain"), File(modDir, "src/iosMain"))
            }

        scanRoots
            .filter { it.isDirectory }
            .forEach { root ->
                root
                    .walkTopDown()
                    .onEnter { dir -> dir.name !in IGNORED_DIRS }
                    .filter { file ->
                        file.isFile &&
                            file.name.endsWith(".kt") &&
                            !isTestSourcePath(file.relativeTo(rootDir).invariantSeparatorsPath) &&
                            !file.name.startsWith("Fake")
                    }.forEach { file ->
                        scanFileForSwiftThrows(file, rootDir, violations)
                    }
            }
    }

    private fun scanFileForSwiftThrows(
        file: File,
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val relPath = file.relativeTo(rootDir).invariantSeparatorsPath
        val lines = file.readLines()
        var inBlockComment = false
        var pendingHasThrows = false
        var pendingHasExempt = false
        var trackingBody = false
        var bodyStartDepth = 0
        var braceDepth = 0
        var activeFunLine = 0
        var activeFunHasThrows = false
        var activeFunHasExempt = false
        var activeFunReported = false

        lines.forEachIndexed { idx, rawLine ->
            val lineNumber = idx + 1
            var line = rawLine
            if (inBlockComment) {
                val endIdx = line.indexOf("*/")
                if (endIdx < 0) return@forEachIndexed
                inBlockComment = false
                line = line.substring(endIdx + 2)
            }
            val blockStart = line.indexOf("/*")
            if (blockStart >= 0 && !line.trimStart().startsWith("//")) {
                val blockEnd = line.indexOf("*/", blockStart + 2)
                if (blockEnd >= 0) {
                    line = line.removeRange(blockStart, blockEnd + 2)
                } else {
                    inBlockComment = true
                    line = line.substring(0, blockStart)
                }
            }

            val trimmed = line.substringBefore("//").trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            val depthBefore = braceDepth
            val openCount = trimmed.count { it == '{' }
            val closeCount = trimmed.count { it == '}' }
            braceDepth = (braceDepth + openCount - closeCount).coerceAtLeast(0)

            if (trackingBody) {
                if (!activeFunReported &&
                    !activeFunHasThrows &&
                    !activeFunHasExempt &&
                    THROW_STATEMENT_REGEX.containsMatchIn(trimmed)
                ) {
                    violations.add(
                        "[Swift @Throws 违规] $relPath:$activeFunLine Swift 可见函数包含 suspend 或 throw，必须标注 @Throws(...) 防止 iOS 进程直接 abort",
                    )
                    activeFunReported = true
                }
                if (braceDepth <= bodyStartDepth) {
                    trackingBody = false
                }
                return@forEachIndexed
            }

            if (trimmed.startsWith("@")) {
                if (trimmed.contains("@Throws")) pendingHasThrows = true
                if (trimmed.contains("SwiftThrowsExempt")) pendingHasExempt = true
                return@forEachIndexed
            }

            if (SWIFT_VISIBLE_FUN_REGEX.containsMatchIn(trimmed)) {
                val inlineHasThrows = pendingHasThrows || trimmed.contains("@Throws")
                val inlineHasExempt = pendingHasExempt || trimmed.contains("SwiftThrowsExempt")
                val isSuspend = SUSPEND_MODIFIER_REGEX.containsMatchIn(trimmed)
                val inlineThrow = !trimmed.contains('{') && THROW_STATEMENT_REGEX.containsMatchIn(trimmed)

                if ((isSuspend || inlineThrow) && !inlineHasThrows && !inlineHasExempt) {
                    violations.add(
                        "[Swift @Throws 违规] $relPath:$lineNumber Swift 可见函数包含 suspend 或 throw，必须标注 @Throws(...) 防止 iOS 进程直接 abort",
                    )
                } else if (openCount > closeCount) {
                    trackingBody = true
                    bodyStartDepth = depthBefore
                    activeFunLine = lineNumber
                    activeFunHasThrows = inlineHasThrows
                    activeFunHasExempt = inlineHasExempt
                    activeFunReported = false
                }
                pendingHasThrows = false
                pendingHasExempt = false
                return@forEachIndexed
            }

            if (!SWIFT_MODIFIER_ONLY_REGEX.matches(trimmed)) {
                pendingHasThrows = false
                pendingHasExempt = false
            }
        }
    }

    private fun scanKotlinFiles(
        rootDir: File,
        roots: List<File>,
        onLine: (file: File, lineNumber: Int, line: String) -> Unit,
    ) {
        roots
            .filter { it.exists() }
            .forEach { root ->
                root
                    .walkTopDown()
                    .onEnter { dir -> dir.name !in IGNORED_DIRS }
                    .filter { it.isFile && it.name.endsWith(".kt") && it.parentFile != rootDir }
                    .forEach { file ->
                        file.readLines().forEachIndexed { idx, line ->
                            onLine(file, idx + 1, line)
                        }
                    }
            }
    }

    private fun scanNonCommentLines(
        file: File,
        onLine: (lineNumber: Int, line: String) -> Unit,
    ) {
        file.readLines().forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (isNonCommentCodeLine(trimmed)) {
                onLine(idx + 1, trimmed)
            }
        }
    }

    private fun isNonCommentCodeLine(trimmed: String): Boolean =
        trimmed.isNotEmpty() &&
            !trimmed.startsWith("//") &&
            !trimmed.startsWith("#") &&
            !trimmed.startsWith("*") &&
            !trimmed.startsWith("/**")

    internal fun isTestSourcePath(relPath: String): Boolean {
        val normalized = relPath.replace('\\', '/')
        return normalized.contains("/src/commonTest/") ||
            normalized.contains("/src/test/") ||
            normalized.contains("/src/androidTest/") ||
            normalized.contains("/src/androidHostTest/") ||
            normalized.contains("/src/iosTest/") ||
            normalized.endsWith("Test.kt")
    }

    private companion object {
        val IGNORED_DIRS = setOf(".git", ".gradle", ".build", ".kotlin", "build", "build-logic")
        val FORBIDDEN_CORE_DEP_REGEX =
            Regex("""projects\.(features|shared)\b|project\(":(features|shared|androidApp)""")
        val FEATURE_IMPL_DEP_REGEX =
            Regex("""projects\.features\.[a-zA-Z0-9_]+\.impl\b|project\(":features:[^"]+:impl"\)""")
        val OTHER_FEATURE_IMPL_REGEX =
            Regex("""projects\.features\.([a-zA-Z0-9_]+)\.impl\b|project\(":features:([^":]+):impl"\)""")
        val FORBIDDEN_MOCK_REGEX =
            Regex("""\b(io\.mockk|org\.mockito|org\.powermock|mockk|mockito)\b""")
        val FORBIDDEN_AGP_LEGACY_REGEX =
            Regex("""com\.android\.library|org\.jetbrains\.kotlin\.android""")
        val FORBIDDEN_OBJC_INIT_REGEX =
            Regex(
                """^(?!private\s)(?:(?:public|internal|override|suspend|inline|open|abstract|expect|actual)\s+)*fun\s+init(?:[A-Z0-9_]\w*)?\s*\(""",
            )
        val SWIFT_IMPORT_REGEX =
            Regex("""^(?:@\w+\s+)?import\s+(?:(?:class|struct|enum|func|var|typealias|protocol)\s+)?([A-Za-z0-9_]+)""")
        val FORBIDDEN_IOS_NATIVE_MODULES =
            setOf(
                "LogKit",
                "CrashReportKit",
                "AnalyticsKit",
                "ABTestingKit",
                "MMPKit",
                "AdsKit",
                "PayKit",
                "PushKit",
                "VideoKit",
                "Firebase",
                "FirebaseCore",
                "FirebaseAnalytics",
                "FirebaseCrashlytics",
                "FirebaseRemoteConfig",
                "FirebaseMessaging",
                "GoogleMobileAds",
                "AppsFlyerLib",
                "libpag",
            )
        val FORBIDDEN_KOTLIN_RAW_LOG_REGEX = Regex("""\bprintln\s*\(|\bandroid\.util\.Log\b""")
        val FORBIDDEN_ANDROID_UTIL_LOG_REGEX = Regex("""\bandroid\.util\.Log\b""")
        val FORBIDDEN_SWIFT_RAW_LOG_REGEX = Regex("""\b(?:print|NSLog)\s*\(""")
        val FORBIDDEN_FEATURE_DATA_IMPORT_REGEX = Regex("""^import\s+\S*\.(dto|entity)\.""")
        val EXPORT_CORE_MODULE_REGEX = Regex("""export\(\s*project\(\s*":core:([a-zA-Z0-9_-]+)"\s*\)\s*\)""")
        val SWIFT_VISIBLE_FUN_REGEX =
            Regex(
                """^(?!private\s)(?:(?:public|internal|override|suspend|inline|open|abstract|expect|actual|operator|infix|tailrec)\s+)*fun\s+""",
            )
        val SUSPEND_MODIFIER_REGEX = Regex("""\bsuspend\s+fun\b""")
        val THROW_STATEMENT_REGEX = Regex("""\bthrow\s+""")
        val SWIFT_MODIFIER_ONLY_REGEX = Regex("""^(public|internal|override|suspend|inline|open|abstract|expect|actual)\b""")
        val DELEGATE_KIT_PASCAL_NAMES =
            mapOf(
                "log" to "Log",
                "crashreport" to "CrashReport",
                "analytics" to "Analytics",
                "abtesting" to "AbTesting",
                "mmp" to "Mmp",
                "ads" to "Ads",
                "pay" to "Pay",
                "push" to "Push",
                "video" to "Video",
            )
    }
}
