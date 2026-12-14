plugins {
    id("dev.kikugie.loom-back-compat")
}

val modVersion = providers.gradleProperty("version").orNull ?: sc.properties.get<String>("mod.version")
val mc = sc.current.version
val modern = sc.current.parsed >= "26.1"
version = modVersion
group = property("mod.group") as String
base.archivesName = "${property("mod.id")}-fabric-$mc"

val requiredJava = when {
    modern -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    else -> JavaVersion.VERSION_17
}

dependencies {
    compileOnly("org.jspecify:jspecify:1.0.0")
    minecraft("com.mojang:minecraft:$mc")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    val dev = rootProject.file("dev/morefood-fabric.jar")
    if (mc == "26.1.2" && dev.exists()) modRuntimeOnly(files(dev))
}

loom {
    fabricModJsonPath = rootProject.file("src/main/resources/fabric.mod.json")
    if (modern) accessWidenerPath = rootProject.file("src/main/resources/simplebooks.accesswidener")
    runConfigs.all {
        runDirectory = rootProject.file("runs/${sc.current.project}")
    }
    providers.gradleProperty("quickPlay").orNull?.let { host -> runs.named("client") { programArgs("--quickPlayMultiplayer", host, "--username", "Dev") } }
}

sourceSets.main {
    java.exclude("com/workshopcraft/simplebooks/neoforge/**", "com/workshopcraft/simplebooks/forge/**")
    if (!modern) resources.setSrcDirs(listOf(rootProject.file("src/legacy/${if (sc.current.parsed < "1.21") "1.20.1" else "1.21.1"}"), rootProject.file("src/main/resources")))
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava
    toolchain.languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
}



tasks {
    processResources {
        val props = mapOf(
            "id" to sc.properties.get<String>("mod.id"),
            "name" to sc.properties.get<String>("mod.name"),
            "version" to modVersion,
            "author" to sc.properties.get<String>("mod.author"),
            "description" to sc.properties.get<String>("mod.description"),
            "minecraft" to sc.properties.get<String>("mod.mc_compat"),
            "loader" to Regex("\\d+\\.\\d+\\.\\d+").find(sc.properties.get<String>("deps.fabric_loader"))!!.value,
            "java" to requiredJava.majorVersion,
            "refmap" to "",
        )
        inputs.properties(props)
        filesMatching(listOf("fabric.mod.json", "simplebooks.mixins.json")) {
            expand(props)
        }
        if (!modern) filesMatching("fabric.mod.json") { filter(StripAccessWidener::class.java) }
        exclude("META-INF/neoforge.mods.toml", "META-INF/mods.toml")
        if (!modern) exclude("pack.mcmeta", "simplebooks.accesswidener", "META-INF/accesstransformer.cfg", "assets/simplebooks/items/**")
        if (sc.current.parsed < "1.21") exclude("data/simplebooks/recipe/**", "data/simplebooks/loot_table/**")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE

        if (sc.current.parsed >= "26.4") {
            val lootDir = destinationDir.resolve("data/simplebooks/loot_table")
            doLast {
        // 26.4 loot tables take one "condition" and one "modifier" (keyed by "type") instead of "conditions" and "functions" lists
        @Suppress("UNCHECKED_CAST")
        fun lootTablesTo264(dir: File) {
            fun single(list: Any?, key: String, where: File): Map<String, Any?> {
                val l = list as List<Map<String, Any?>>
                require(l.size == 1) { "26.4 loot rewrite expects one $key in $where" }
                val m = LinkedHashMap<String, Any?>()
                m["type"] = l[0][key]
                l[0].forEach { (k, v) -> if (k != key) m[k] = v }
                return m
            }
            fun convert(node: MutableMap<String, Any?>, f: File) {
                node.remove("conditions")?.let { node["condition"] = single(it, "condition", f) }
                node.remove("functions")?.let { node["modifier"] = single(it, "function", f) }
            }
            dir.walkTopDown().filter { it.isFile && it.extension == "json" }.forEach { f ->
                val root = groovy.json.JsonSlurper().parse(f) as MutableMap<String, Any?>
                convert(root, f)
                for (pool in root["pools"] as List<MutableMap<String, Any?>>) {
                    convert(pool, f)
                    for (entry in pool["entries"] as List<MutableMap<String, Any?>>) convert(entry, f)
                }
                f.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(root)))
            }
        }
                lootTablesTo264(lootDir)
                // 26.4 resource packs are format 104
                destinationDir.resolve("pack.mcmeta").writeText("""{
    "pack": {
        "description": "Simple Books",
        "min_format": 104,
        "max_format": 129
    }
}
""")
            }
        }
    }

    withType<Jar> {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        val name = project.property("mod.name")
        inputs.property("mod_name", name)
        from(rootProject.file("LICENSE")) { rename { "${it}_$name" } }
    }
}

apply(from = rootProject.file("gradle/dev-pack.gradle.kts"))
