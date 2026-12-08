import java.io.FileOutputStream
import java.net.URI
import java.util.zip.GZIPOutputStream

plugins {
    id("java")
    id("buildsrc.convention.kotlin-jvm")
    alias(libs.plugins.springBoot)
    alias(libs.plugins.springDependencyManagement)
}

group = "com.sensorsdata.app"
version = "0.0.1-SNAPSHOT"

ext["jetty.version"] = libs.versions.jetty.get()

dependencies {
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.springBootConfigurationProcessor)

    implementation(project(":webhook"))
{{ if eq .SpringBootMajorVersion "4" }}
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
{{ else }}
    implementation(libs.springBootStarterWeb)
{{ end }}
    implementation(libs.springBootStarterActuator)
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<Delete>("cleanLibs") {
    delete(fileTree("../dingkai/${rootProject.name}/lib"))
}

tasks.register<Copy>("copyDependencies") {
    dependsOn("cleanLibs")
    from(configurations.runtimeClasspath)
    into("../dingkai/${rootProject.name}/lib/")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.register<Delete>("cleanResources") {
    delete(fileTree("../dingkai/${rootProject.name}/resources/"))
}

tasks.register<Delete>("cleanBuildJar") {
    delete(file("../dingkai/${rootProject.name}/server.jar"))
}

tasks.register<Copy>("copyResources") {
    dependsOn("cleanResources")
    from("build/resources/main")
    into("../dingkai/${rootProject.name}/resources/")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.register<Copy>("copyBuildJar") {
    dependsOn("cleanBuildJar")
    from(file("build/libs/server.jar"))
    into("../dingkai/${rootProject.name}/")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.named("jar") {
    finalizedBy("copyBuildJar")
    finalizedBy("copyDependencies")
    finalizedBy("copyResources")
}

tasks.named("clean") {
    finalizedBy("cleanLibs")
    finalizedBy("cleanResources")
    finalizedBy("cleanBuildJar")
}

tasks.getByName<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    enabled = false
}

tasks.getByName<Jar>("jar") {
    enabled = true
    archiveFileName.set("server.jar")
    manifest {
        attributes(
            "Manifest-Version" to "1.0",
            "Main-Class" to "com.sensorsdata.Main",
            "Spring-Boot-Version" to "{{.SpringBootVersion}}",
            "Class-Path" to configurations.runtimeClasspath.get()
                .filter { it.extension == "jar" }
                .map { "lib/${it.name}" }
                .plus("resources/")
                .joinToString(" "),
            "Build-Jdk-Spec" to JavaVersion.current().toString(),
            "Gradle-Version" to project.gradle.gradleVersion
        )
    }
    exclude(
        "**/*.properties",
        "**/*.yml",
        "**/*.yaml",
        "**/*.xml",
        "static/**",
        "templates/**"
    )
}

tasks.register("downloadJre") {
    group = "定开"
    doLast {
        val jreVersion = "{{.JdkVersionNumber}}"
        val jreDir = file("../dingkai/azul${jreVersion}")
        val jreUrl = when (jreVersion) {
            "21" -> "https://cdn.azul.com/zulu/bin/zulu21.54.201-ca-jre21.0.13.1-linux_x64.tar.gz"
            else -> "https://cdn.azul.com/zulu/bin/zulu17.68.17-ca-jre17.0.20-linux_x64.tar.gz"
        }
        val targetFile = layout.buildDirectory.file("zulu${jreVersion}.tar.gz").get().asFile
        val javaBin = jreDir.resolve("bin/java")

        if (!javaBin.exists()) {
            if (jreDir.exists()) {
                println("JRE in ${jreDir} is incomplete, re-installing...")
                delete(jreDir)
            }
            if (!targetFile.exists()) {
                println("Downloading JRE from ${jreUrl}...")
                targetFile.parentFile.mkdirs()
                targetFile.writeBytes(URI(jreUrl).toURL().readBytes())
            }

            val extractDir = layout.buildDirectory.dir("jre-extract").get().asFile
            delete(extractDir)
            copy {
                from(tarTree(resources.gzip(targetFile)))
                into(extractDir)
            }
            val innerDir = extractDir.listFiles()?.firstOrNull { it.isDirectory }
            if (innerDir == null || !innerDir.resolve("bin/java").exists()) {
                throw GradleException("解压 ${targetFile} 失败，未找到 bin/java")
            }
            copy {
                from(innerDir)
                into(jreDir)
            }
            delete(extractDir)
            println("JRE ${jreVersion} installed to ${jreDir}")
        } else {
            println("JRE already installed to ${jreDir}, skipping download.")
        }
    }
}

tasks.register("convertLineEndings") {
    group = "定开"
    doLast {
        val binDir = file("../dingkai/${rootProject.name}/bin")
        if (binDir.exists()) {
            binDir.listFiles()?.filter { it.extension in listOf("sh", "bash") }?.forEach { script ->
                val content = script.readText().replace("\r\n", "\n").replace("\r", "\n")
                script.writeText(content)
                println("Converted line endings for: ${script.name}")
            }
        }
    }
}

tasks.register<Tar>("buildTar") {
    dependsOn(
        "build",
        "copyBuildJar",
        "copyDependencies",
        "copyResources",
        "downloadJre"
    )
    group = "定开"
    archiveExtension.set("tar")
    archiveFileName.set("${rootProject.name}.tar")
    destinationDirectory.set(file("../output"))
    from(file("../dingkai/")) {
        exclude("**/.DS_Store")
    }
    includeEmptyDirs = false
}

tasks.register("打包") {
    group = "定开"
    dependsOn("convertLineEndings", "buildTar")
    doLast {
        val outputDir = file("../output")
        val tarFile = outputDir.resolve("${rootProject.name}.tar")
        val gzFile = outputDir.resolve("${rootProject.name}.tar.gz")
        outputDir.mkdirs()
        if (gzFile.exists()) {
            gzFile.delete()
        }
        GZIPOutputStream(FileOutputStream(gzFile)).use { gzipOut ->
            tarFile.inputStream().use { it.copyTo(gzipOut) }
        }
        tarFile.delete()
        println("Packaged to: ${gzFile.absolutePath}")
    }
}
