import org.gradle.api.tasks.SourceSetContainer

plugins {
    // Apply the application plugin to add support for building a CLI application in Java.
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.22"
}

repositories {
    maven {
        url = uri("https://repo.extendedclip.com/content/repositories/placeholderapi/")
    }
	mavenCentral()
    maven {
        url = uri("https://maven.maxhenkel.de/repository/public")
    }
    maven("https://maven.sneakyrp.com/sneakymouse")
    // Until SneakyAV has a repository and publishes there: ./gradlew publishToMavenLocal in its checkout.
    mavenLocal { content { includeModule("io.github.team-sneakymouse", "sneakyav") } }
}

dependencies {
    implementation(project(":common"))
    implementation(project(":proxy-common")) // shared SCM skin hashing/download policy, not YAML repositories
    // Java/JDK API only: provided by the optional SneakyDB plugin, never shaded.
    // migrate() API; match a server running this SneakyDB or newer.
    compileOnly("io.github.team-sneakymouse:sneakydb-api:2026.11.17-452c61d0f480")
    testImplementation("io.github.team-sneakymouse:sneakydb-api:2026.11.17-452c61d0f480")
    paperweight.paperDevBundle("26.2.build.+")
    implementation("org.apache.httpcomponents:httpclient:4.5.14")
    compileOnly("me.clip:placeholderapi:2.11.5")
    compileOnly("net.luckperms:api:5.4")
    // NamesPreferenceHandler (nameplate text path) links LuckPerms types; tests exercise that path without LuckPerms enabled,
    // and TitlePermissionRefreshTest compiles against the event API.
    testImplementation("net.luckperms:api:5.4")
    compileOnly("de.maxhenkel.voicechat:voicechat-api:2.5.27")
    // SimpleVoiceChatIntegrationTest drives the mic listener with mocked SVC events.
    testImplementation("de.maxhenkel.voicechat:voicechat-api:2.5.27")
    // The same on our own voice chat, where Simple Voice Chat isn't installed (SneakyAvIntegration).
    compileOnly("io.github.team-sneakymouse:sneakyav:2026.12.29-692597108169") { isTransitive = false }
    testImplementation("io.github.team-sneakymouse:sneakyav:2026.12.29-692597108169") { isTransitive = false }
    compileOnly("io.github.team-sneakymouse:sneakyutils:${rootProject.extra["sneakyUtilsVersion"]}")
    compileOnly("io.github.team-sneakymouse:sneakyitems:${rootProject.extra["sneakyItemsVersion"]}")
    // optional at runtime: Devils, whom nothing kills (DeadCharacterListener)
    compileOnly("io.github.team-sneakymouse:sneakyracials:2026.12.30-a703e7e97efd") { isTransitive = false }
    implementation("com.google.code.gson:gson:2.10.1")
    testImplementation("org.postgresql:postgresql:42.7.7")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("org.mockito:mockito-core:5.21.0")
    // Tests compile against SCM classes that implement SneakyUtils types (e.g. DisplayOnlyInventoryHolder).
    testImplementation("io.github.team-sneakymouse:sneakyutils:${rootProject.extra["sneakyUtilsVersion"]}")
    testImplementation("io.github.team-sneakymouse:sneakyitems:${rootProject.extra["sneakyItemsVersion"]}")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val generatedVersionDir = layout.buildDirectory.dir("generated/sources/version/main")
val generateVersionSource by tasks.registering {
    inputs.property("version", project.version.toString())
    outputs.dir(generatedVersionDir)
    doLast {
        val output = generatedVersionDir.get().file(
            "net/sneakycharactermanager/paper/BuildVersion.java"
        ).asFile
        output.parentFile.mkdirs()
        output.writeText(
            "package net.sneakycharactermanager.paper;\n\n" +
                "final class BuildVersion {\n" +
                "    static final String VALUE = \"${project.version}\";\n" +
                "    private BuildVersion() {}\n" +
                "}\n"
        )
    }
}

extensions.getByType<SourceSetContainer>().named("main") {
    java.srcDir(generatedVersionDir)
}
tasks.compileJava { dependsOn(generateVersionSource) }
tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach { dependsOn(generateVersionSource) }

tasks {
    test {
        useJUnitPlatform()
    }
}
