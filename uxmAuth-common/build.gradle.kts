import java.security.MessageDigest

plugins {
    id("uxm.java")
}

dependencies {
    api(uxm.uxmlib.common)
    api(project(":uxmAuth-api"))
    api(uxm.configurate.hocon)
    api(uxm.uxmlib.storage)

    runtimeOnly(libs.mariadb.jdbc)
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.h2)

    implementation(libs.bouncycastle)
    implementation(uxm.uxmlib.redis)
    implementation(libs.lettuce.core)
    implementation(libs.maxmind.db)
    implementation(libs.zxing.core)

    compileOnly(libs.bundles.adventure)
    compileOnly(libs.gson)
    testRuntimeOnly(libs.gson)
}

val fetchedModules =
    listOf(
        "org.xerial:sqlite-jdbc",
        "org.mariadb.jdbc:mariadb-java-client",
        "org.postgresql:postgresql",
        "com.h2database:h2",
        "org.bouncycastle:bcprov-jdk18on",
        "io.lettuce:lettuce-core",
        "io.netty:netty-codec-dns",
        "io.netty:netty-resolver-dns",
        "io.projectreactor:reactor-core",
        "org.reactivestreams:reactive-streams",
        "redis.clients.authentication:redis-authx-core",
    )

val libraryList =
    tasks.register("libraryList") {
        description = "Writes the libraries a server fetches at its start, each with its SHA-256."
        val jars =
            configurations.runtimeClasspath.flatMap { classpath ->
                classpath.incoming.artifacts.resolvedArtifacts.map { artifacts ->
                    artifacts
                        .mapNotNull { artifact ->
                            val id = artifact.id.componentIdentifier as? ModuleComponentIdentifier
                            id?.let { "${it.group}:${it.module}:${it.version}" to artifact.file }
                        }.filter { (name, _) -> name.substringBeforeLast(":") in fetchedModules }
                        .sortedBy { (name, _) -> name }
                }
            }
        val list = layout.buildDirectory.file("generated/libraries/uxmauth-libraries.txt")
        inputs.files(configurations.runtimeClasspath)
        outputs.file(list)
        doLast {
            val found = jars.get()
            if (found.size != fetchedModules.size) {
                throw GradleException("Expected $fetchedModules, found ${found.map { it.first }}")
            }
            list.get().asFile.writeText(
                found.joinToString("\n", postfix = "\n") { (name, file) ->
                    val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                    name + " " + digest.joinToString("") { byte -> "%02x".format(byte) }
                },
            )
        }
    }

tasks.processResources { from(libraryList) }
