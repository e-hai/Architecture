import java.io.File

/**
 * 依赖准入白名单校验器（L5 门禁第 12 项红线）。
 *
 * 职责：
 * 1. 校验 `gradle/libs.versions.toml` `[libraries]` 与 `[plugins]` 中的每一项均已在 `gradle/dependency-allowlist.txt` 登记；
 * 2. 拦截任意 `*.gradle.kts` 中绕过 Version Catalog 的硬编码外部依赖坐标及未登记 `id("...")` 插件；
 * 3. 校验 `iosApp/project.yml` `packages:` 中的 Swift Package 名称与仓库/本地路径均在白名单内；
 * 4. 仅约束库身份（`group:name` / 插件 `id` / SPM 名称与源地址），放行所有已有库与插件的版本号升级。
 */
internal object DependencyAllowlistChecker {
    private const val ALLOWLIST_REL_PATH = "gradle/dependency-allowlist.txt"
    private const val TOML_REL_PATH = "gradle/libs.versions.toml"
    private const val IOS_PROJECT_YML_REL_PATH = "iosApp/project.yml"
    private const val CONVENTION_BUILD_REL_PATH = "build-logic/convention/build.gradle.kts"

    private val IGNORED_SCAN_DIRS = setOf(".git", ".gradle", ".build", ".kotlin", "build")
    private val GRADLE_BUILTIN_PLUGINS =
        setOf("kotlin-dsl", "java-gradle-plugin", "base", "java", "java-library")

    private val CONVENTION_PLUGIN_ID_REGEX = Regex("""^\s*id\s*=\s*"([^"]+)"""")
    private val TOML_SECTION_REGEX = Regex("""^\[([a-zA-Z0-9_.-]+)]\s*$""")
    private val TOML_ENTRY_PREFIX_REGEX = Regex("""^([A-Za-z0-9_.-]+)\s*=\s*(.+)$""")
    private val TOML_GROUP_REGEX = Regex("""\bgroup\s*=\s*"([^"]+)"""")
    private val TOML_NAME_REGEX = Regex("""\bname\s*=\s*"([^"]+)"""")
    private val TOML_MODULE_REGEX = Regex("""\bmodule\s*=\s*"([^"]+)"""")
    private val TOML_ID_REGEX = Regex("""\bid\s*=\s*"([^"]+)"""")
    private val TOML_STRING_REGEX = Regex("""^"([^"]+)"$""")

    private val HARDCODED_DEP_REGEX =
        Regex(
            """\b(?:implementation|api|compileOnly|runtimeOnly|ksp|kspAndroid|kspIosArm64|kspIosSimulatorArm64|testImplementation|androidTestImplementation|debugImplementation|releaseImplementation|classpath)\s*\(\s*"([^"]+)"""",
        )
    private val GRADLE_PLUGIN_ID_REGEX = Regex("""\bid\s*\(\s*"([^"]+)"\s*\)""")

    private val YAML_PACKAGE_NAME_REGEX = Regex("""^  ([A-Za-z0-9_.-]+)\s*:\s*$""")
    private val YAML_PACKAGE_SOURCE_REGEX = Regex("""^    (?:url|path)\s*:\s*(.+)$""")

    private data class Allowlist(
        val gradleLibraries: Set<String>,
        val gradlePlugins: Set<String>,
        val iosSpmPackages: Map<String, String>,
    )

    private enum class AllowlistSection {
        GRADLE_LIBRARIES,
        GRADLE_PLUGINS,
        IOS_SPM_PACKAGES,
    }

    private enum class TomlSection {
        LIBRARIES,
        PLUGINS,
        OTHER,
    }

    /**
     * 对 [rootDir] 执行依赖准入白名单全量校验，并将违规明细追加至 [violations]。
     */
    fun check(
        rootDir: File,
        violations: MutableList<String>,
    ) {
        val allowlistFile = File(rootDir, ALLOWLIST_REL_PATH)
        if (!allowlistFile.isFile) {
            violations.add(
                "[依赖准入违规] 缺少依赖准入白名单文件: $ALLOWLIST_REL_PATH（请勿删除并按规范维护已批准依赖）",
            )
            return
        }

        val allowlist = parseAllowlist(allowlistFile, violations)
        val internalPluginIds = collectInternalConventionPlugins(rootDir)

        checkVersionCatalog(rootDir, allowlist, internalPluginIds, violations)
        checkGradleScripts(rootDir, allowlist, internalPluginIds, violations)
        checkIosProjectYml(rootDir, allowlist, violations)
    }

    private fun parseAllowlist(
        allowlistFile: File,
        violations: MutableList<String>,
    ): Allowlist {
        val libraries = mutableSetOf<String>()
        val plugins = mutableSetOf<String>()
        val spmPackages = mutableMapOf<String, String>()
        var section: AllowlistSection? = null

        allowlistFile.readLines().forEachIndexed { idx, raw ->
            val lineNumber = idx + 1
            val cleaned = raw.substringBefore('#').trim()
            if (cleaned.isEmpty()) return@forEachIndexed

            when (cleaned) {
                "[gradle-libraries]" -> {
                    section = AllowlistSection.GRADLE_LIBRARIES
                }

                "[gradle-plugins]" -> {
                    section = AllowlistSection.GRADLE_PLUGINS
                }

                "[ios-spm-packages]" -> {
                    section = AllowlistSection.IOS_SPM_PACKAGES
                }

                else -> {
                    when (section) {
                        AllowlistSection.GRADLE_LIBRARIES -> {
                            libraries.add(cleaned)
                        }

                        AllowlistSection.GRADLE_PLUGINS -> {
                            plugins.add(cleaned)
                        }

                        AllowlistSection.IOS_SPM_PACKAGES -> {
                            val eqIdx = cleaned.indexOf('=')
                            if (eqIdx <= 0 || eqIdx == cleaned.lastIndex) {
                                violations.add(
                                    "[依赖准入违规] $ALLOWLIST_REL_PATH:$lineNumber `[ios-spm-packages]` 格式错误，应为 `Name = url_or_path`",
                                )
                            } else {
                                val pkgName = cleaned.substring(0, eqIdx).trim()
                                val pkgSource = cleaned.substring(eqIdx + 1).trim()
                                spmPackages[pkgName] = pkgSource
                            }
                        }

                        null -> {
                            violations.add(
                                "[依赖准入违规] $ALLOWLIST_REL_PATH:$lineNumber 出现未归属任何分区的条目: $cleaned",
                            )
                        }
                    }
                }
            }
        }

        return Allowlist(
            gradleLibraries = libraries,
            gradlePlugins = plugins,
            iosSpmPackages = spmPackages,
        )
    }

    private fun collectInternalConventionPlugins(rootDir: File): Set<String> {
        val conventionBuild = File(rootDir, CONVENTION_BUILD_REL_PATH)
        if (!conventionBuild.isFile) return emptySet()
        val ids = mutableSetOf<String>()
        conventionBuild.readLines().forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEach
            val match = CONVENTION_PLUGIN_ID_REGEX.find(trimmed) ?: return@forEach
            ids.add(match.groupValues[1])
        }
        return ids
    }

    private fun checkVersionCatalog(
        rootDir: File,
        allowlist: Allowlist,
        internalPluginIds: Set<String>,
        violations: MutableList<String>,
    ) {
        val tomlFile = File(rootDir, TOML_REL_PATH)
        if (!tomlFile.isFile) return

        var section = TomlSection.OTHER
        val buffer = StringBuilder()
        var entryStartLine = 0
        var openBraces = 0

        fun flushEntry() {
            if (buffer.isEmpty()) return
            val statement = buffer.toString().trim()
            val lineNumber = entryStartLine
            buffer.clear()
            openBraces = 0

            val entryMatch = TOML_ENTRY_PREFIX_REGEX.matchEntire(statement) ?: return
            val alias = entryMatch.groupValues[1]
            val rhs = entryMatch.groupValues[2].trim()

            when (section) {
                TomlSection.LIBRARIES -> {
                    val coord = extractLibraryCoordinate(rhs)
                    if (coord == null) {
                        violations.add(
                            "[依赖准入违规] $TOML_REL_PATH:$lineNumber 库声明 `$alias` 无法解析 group:name 坐标",
                        )
                    } else if (coord !in allowlist.gradleLibraries) {
                        violations.add(
                            "[依赖准入违规] $TOML_REL_PATH:$lineNumber 未经准入的 Gradle 库 `$coord`（需负责人确认 + ADR 后登记至 $ALLOWLIST_REL_PATH）",
                        )
                    }
                }

                TomlSection.PLUGINS -> {
                    val pluginId = extractPluginId(rhs)
                    if (pluginId == null) {
                        violations.add(
                            "[依赖准入违规] $TOML_REL_PATH:$lineNumber 插件声明 `$alias` 无法解析 id",
                        )
                    } else if (pluginId !in allowlist.gradlePlugins && pluginId !in internalPluginIds) {
                        violations.add(
                            "[依赖准入违规] $TOML_REL_PATH:$lineNumber 未经准入的 Gradle 插件 `$pluginId`（需负责人确认 + ADR 后登记至 $ALLOWLIST_REL_PATH）",
                        )
                    }
                }

                TomlSection.OTHER -> {
                    Unit
                }
            }
        }

        tomlFile.readLines().forEachIndexed { idx, raw ->
            val lineNumber = idx + 1
            val cleaned = stripHashOutsideQuotes(raw).trim()
            if (cleaned.isEmpty()) return@forEachIndexed

            if (openBraces == 0) {
                val secMatch = TOML_SECTION_REGEX.matchEntire(cleaned)
                if (secMatch != null) {
                    section =
                        when (secMatch.groupValues[1]) {
                            "libraries" -> TomlSection.LIBRARIES
                            "plugins" -> TomlSection.PLUGINS
                            else -> TomlSection.OTHER
                        }
                    return@forEachIndexed
                }
            }

            if (section == TomlSection.OTHER) return@forEachIndexed

            if (buffer.isEmpty()) {
                entryStartLine = lineNumber
            } else {
                buffer.append(' ')
            }
            buffer.append(cleaned)
            openBraces += countCharOutsideQuotes(cleaned, '{') - countCharOutsideQuotes(cleaned, '}')
            if (openBraces <= 0) {
                flushEntry()
            }
        }
        flushEntry()
    }

    private fun extractLibraryCoordinate(rhs: String): String? {
        TOML_STRING_REGEX.matchEntire(rhs)?.let { match ->
            val parts = match.groupValues[1].split(':')
            if (parts.size >= 2) {
                return "${parts[0]}:${parts[1]}"
            }
        }
        TOML_MODULE_REGEX.find(rhs)?.let { match ->
            val parts = match.groupValues[1].split(':')
            if (parts.size >= 2) {
                return "${parts[0]}:${parts[1]}"
            }
        }
        val group = TOML_GROUP_REGEX.find(rhs)?.groupValues?.get(1)
        val name = TOML_NAME_REGEX.find(rhs)?.groupValues?.get(1)
        if (!group.isNullOrBlank() && !name.isNullOrBlank()) {
            return "$group:$name"
        }
        return null
    }

    private fun extractPluginId(rhs: String): String? {
        TOML_STRING_REGEX.matchEntire(rhs)?.let { match ->
            val parts = match.groupValues[1].split(':')
            if (parts.isNotEmpty() && parts[0].isNotBlank()) {
                return parts[0]
            }
        }
        return TOML_ID_REGEX
            .find(rhs)
            ?.groupValues
            ?.get(1)
            ?.takeIf { it.isNotBlank() }
    }

    private fun checkGradleScripts(
        rootDir: File,
        allowlist: Allowlist,
        internalPluginIds: Set<String>,
        violations: MutableList<String>,
    ) {
        rootDir
            .walkTopDown()
            .onEnter { dir -> dir.name !in IGNORED_SCAN_DIRS }
            .filter { it.isFile && it.name.endsWith(".gradle.kts") }
            .forEach { file ->
                val rel = file.relativeTo(rootDir).invariantSeparatorsPath
                file.readLines().forEachIndexed { idx, raw ->
                    val trimmed = raw.trim()
                    if (!isNonCommentKotlinLine(trimmed)) return@forEachIndexed
                    val lineNumber = idx + 1

                    HARDCODED_DEP_REGEX.findAll(trimmed).forEach { match ->
                        val coord = match.groupValues[1]
                        violations.add(
                            "[依赖准入违规] $rel:$lineNumber 禁止在 Gradle 脚本中硬编码依赖坐标 \"$coord\"，请统一通过 $TOML_REL_PATH 与 $ALLOWLIST_REL_PATH 准入",
                        )
                    }

                    GRADLE_PLUGIN_ID_REGEX.findAll(trimmed).forEach { match ->
                        val pluginId = match.groupValues[1]
                        val allowed =
                            pluginId in allowlist.gradlePlugins ||
                                pluginId in internalPluginIds ||
                                pluginId in GRADLE_BUILTIN_PLUGINS
                        if (!allowed) {
                            violations.add(
                                "[依赖准入违规] $rel:$lineNumber 未经准入的插件 id(\"$pluginId\")，请通过 $TOML_REL_PATH 与 $ALLOWLIST_REL_PATH 准入",
                            )
                        }
                    }
                }
            }
    }

    private fun checkIosProjectYml(
        rootDir: File,
        allowlist: Allowlist,
        violations: MutableList<String>,
    ) {
        val ymlFile = File(rootDir, IOS_PROJECT_YML_REL_PATH)
        if (!ymlFile.isFile) return

        var inPackages = false
        var currentPkgName: String? = null
        var currentPkgLine = 0
        var currentPkgSource: String? = null

        fun flushPackage() {
            val pkgName = currentPkgName ?: return
            val pkgLine = currentPkgLine
            val pkgSource = currentPkgSource
            currentPkgName = null
            currentPkgSource = null

            val expectedSource = allowlist.iosSpmPackages[pkgName]
            if (expectedSource == null) {
                violations.add(
                    "[依赖准入违规] $IOS_PROJECT_YML_REL_PATH:$pkgLine 未经准入的 iOS SPM 包 `$pkgName`（需负责人确认 + ADR 后登记至 $ALLOWLIST_REL_PATH）",
                )
            } else if (pkgSource == null || pkgSource != expectedSource) {
                violations.add(
                    "[依赖准入违规] $IOS_PROJECT_YML_REL_PATH:$pkgLine iOS SPM 包 `$pkgName` 源地址/路径 `${pkgSource ?: "<缺失>"}` 与白名单 `$expectedSource` 不一致",
                )
            }
        }

        ymlFile.readLines().forEachIndexed { idx, raw ->
            val lineNumber = idx + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachIndexed

            val indent = raw.takeWhile { it == ' ' }.length
            if (!inPackages) {
                if (indent == 0 && stripHashOutsideQuotes(trimmed).trim() == "packages:") {
                    inPackages = true
                }
                return@forEachIndexed
            }

            if (indent == 0) {
                flushPackage()
                inPackages = false
                return@forEachIndexed
            }

            val withoutComment = stripHashOutsideQuotes(raw).trimEnd()
            val pkgMatch = YAML_PACKAGE_NAME_REGEX.matchEntire(withoutComment)
            if (pkgMatch != null) {
                flushPackage()
                currentPkgName = pkgMatch.groupValues[1]
                currentPkgLine = lineNumber
                currentPkgSource = null
                return@forEachIndexed
            }

            if (currentPkgName != null && currentPkgSource == null) {
                val srcMatch = YAML_PACKAGE_SOURCE_REGEX.matchEntire(withoutComment)
                if (srcMatch != null) {
                    currentPkgSource =
                        srcMatch.groupValues[1]
                            .trim()
                            .removeSurrounding("\"")
                            .removeSurrounding("'")
                }
            }
        }
        flushPackage()
    }

    private fun isNonCommentKotlinLine(trimmed: String): Boolean =
        trimmed.isNotEmpty() &&
            !trimmed.startsWith("//") &&
            !trimmed.startsWith("*") &&
            !trimmed.startsWith("/**")

    private fun stripHashOutsideQuotes(line: String): String {
        var inQuotes = false
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"' && (i == 0 || line[i - 1] != '\\')) {
                inQuotes = !inQuotes
            } else if (ch == '#' && !inQuotes) {
                return line.substring(0, i)
            }
        }
        return line
    }

    private fun countCharOutsideQuotes(
        line: String,
        target: Char,
    ): Int {
        var inQuotes = false
        var count = 0
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"' && (i == 0 || line[i - 1] != '\\')) {
                inQuotes = !inQuotes
            } else if (!inQuotes && ch == target) {
                count++
            }
        }
        return count
    }
}
