plugins {
    id("net.neoforged.moddev")
    id("neoforge-mutex")
}

val modVersion = providers.gradleProperty("version").orNull ?: sc.properties.get<String>("mod.version")
val mc = sc.current.version
val modern = sc.current.parsed >= "26.1"
version = modVersion
group = property("mod.group") as String
base.archivesName = "${property("mod.id")}-neoforge-$mc"

val requiredJava = when {
    modern -> JavaVersion.VERSION_25
    else -> JavaVersion.VERSION_21
}

sourceSets.main {
    java.exclude("com/workshopcraft/simplebooks/fabric/**", "com/workshopcraft/simplebooks/forge/**")
    if (!modern) resources.setSrcDirs(listOf(rootProject.file("src/legacy/1.21.1"), rootProject.file("src/main/resources")))
}

neoForge {
    version = property("deps.neo_loader") as String
    if (modern) accessTransformers.files.setFrom(rootProject.file("src/main/resources/META-INF/accesstransformer.cfg"))
    else accessTransformers.files.setFrom()
    mods {
        register(property("mod.id") as String) {
            sourceSet(sourceSets.main.get())
        }
    }
    runs {
        register("client") {
            gameDirectory = rootProject.file("runs/${sc.current.project}")
            client()
            programArguments.addAll(providers.gradleProperty("quickPlay").map { listOf("--quickPlayMultiplayer", it) }.orElse(listOf()))
        }
        register("server") {
            gameDirectory = rootProject.file("runs/${sc.current.project}-server")
            server()
        }
    }
}

dependencies {
    compileOnly("org.jspecify:jspecify:1.0.0")
    val dev = rootProject.file("dev/morefood-neoforge.jar")
    if (mc == "26.1.2" && dev.exists()) runtimeOnly(files(dev))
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
            "neoforge" to if (modern) "[26.1.0.0-beta,)" else "[21.1,)",
            "java" to requiredJava.majorVersion,
            "refmap" to "",
            "logo_key" to if (sc.current.parsed >= "26.2") "iconFile" else "logoFile",
        )
        inputs.properties(props)
        filesMatching(listOf("META-INF/neoforge.mods.toml", "pack.mcmeta", "simplebooks.mixins.json")) { expand(props) }
        exclude("fabric.mod.json", "META-INF/mods.toml", "simplebooks.accesswidener")
        if (!modern) exclude("pack.mcmeta", "META-INF/accesstransformer.cfg", "assets/simplebooks/items/**")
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

    named("createMinecraftArtifacts") {
        dependsOn("stonecutterGenerate")
    }

    withType<Jar> {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        val name = project.property("mod.name")
        inputs.property("mod_name", name)
        from(rootProject.file("LICENSE")) { rename { "${it}_$name" } }
    }
}

apply(from = rootProject.file("gradle/dev-pack.gradle.kts"))
