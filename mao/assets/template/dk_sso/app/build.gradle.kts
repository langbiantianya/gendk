import java.io.FileOutputStream
import java.net.URI
import java.util.zip.GZIPOutputStream

plugins {
    id("org.springframework.boot").version("4.2.0")
    id("io.spring.dependency-management").version("1.1.7")
    id("java")
}

group = "com.sensorsdata.analytics.sso"
version = "0.0.1-SNAPSHOT"

// Use patched versions newer than the Spring Boot 4.2.0 BOM defaults.
extra["logback.version"] = "1.6.8"
extra["tomcat.version"] = "11.0.29"
extra["jackson-bom.version"] = "3.3.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
    targetCompatibility = JavaVersion.VERSION_17
    sourceCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":ssocommon"))
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("com.hazelcast:hazelcast")
    implementation("commons-codec:commons-codec:1.23.0")
    implementation("org.apache.commons:commons-lang3:3.22.0")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.withType<Test> {
    useJUnitPlatform()
}

tasks.withType<JavaCompile> {
    options.compilerArgs.add("-Xlint:deprecation")
}

// ... 已有任务配置 ...

tasks.register<Delete>("cleanLibs") {
    delete(fileTree("../dingkai/sso/lib"))
}

tasks.register<Copy>("copyDependencies") {
    dependsOn("cleanLibs")
    from(configurations.runtimeClasspath)
    into("../dingkai/sso/lib/")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.register<Delete>("cleanResources") {
    delete(fileTree("../dingkai/sso/resources/"))
}

tasks.register<Delete>("cleanBuildJar") {
    delete(file("../dingkai/sso/sso.jar"))
}


tasks.register<Copy>("copyResources") {
    dependsOn("cleanResources")
    from("build/resources/main")
    into("../dingkai/sso/resources/")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.register<Copy>("copyBuildJar") {
    dependsOn("cleanBuildJar")
    from(file("build/libs/sso.jar"))
    into("../dingkai/sso/")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

// 可选：将复制依赖任务绑定到 build 任务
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
// 禁用 Spring Boot 的 fat jar 打包
tasks.getByName<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    enabled = false
}

// 启用标准 jar 打包（不包含依赖）
tasks.getByName<Jar>("jar") {
    enabled = true
    archiveFileName.set("sso.jar")
    manifest {
        attributes(
            "Manifest-Version" to "1.0",
            "Main-Class" to "com.sensorsdata.analytics.sso.Main",
            "Class-Path" to configurations.runtimeClasspath.get()
                .filter { it.name.endsWith(".jar") }
                .map { "lib/${it.name}" }
                .plus("resources/") // 添加 resources 目录
                .joinToString(" ")
        )
    }
    // 添加资源排除规则

    exclude(
        "**/*.properties",
        "**/*.yml",
        "**/*.yaml",
        "static/**",
        "templates/**"
    )

}


tasks.register("downloadJre") {
    group = "定开"
    doLast {
        val jreDir = file("../dingkai/azul17")
        val jreUrl = "https://cdn.azul.com/zulu/bin/zulu17.68.17-ca-jre17.0.20-linux_x64.tar.gz"
        val targetFile = file("./build/zulu17.tar.gz")
        // 以 bin/java 判断是否安装完成，避免目录存在但结构不对（例如多了一层 zulu* 目录）时跳过安装
        val javaBin = jreDir.resolve("bin/java")

        if (!javaBin.exists()) {
            if (jreDir.exists()) {
                println("JRE in ${jreDir} is incomplete or has a wrong layout, re-installing...")
                delete(jreDir)
            }

            if (!targetFile.exists()) {
                println("Downloading JRE from ${jreUrl}...")
                jreDir.mkdirs()
                // 下载文件
                val bytes = URI(jreUrl).toURL().readBytes()
                targetFile.writeBytes(bytes)
            }

            // tar.gz 内自带一级目录（zulu17.68.17-ca-jre17.0.20-linux_x64/），
            // 先解压到临时目录，再拷贝这一级目录的内容到 azul17，
            // 保证 JAVA_HOME(=azul17) 下直接就是 bin/lib/... 结构
            val extractDir = layout.buildDirectory.dir("jre-extract").get().asFile
            delete(extractDir)
            copy {
                from(tarTree(resources.gzip(targetFile)))
                into(extractDir)
            }
            val innerDir = extractDir.listFiles()?.firstOrNull { it.isDirectory }
            if (innerDir == null || !innerDir.resolve("bin/java").exists()) {
                throw GradleException("解压 ${targetFile} 失败，未找到 bin/java，请检查压缩包结构")
            }
            copy {
                from(innerDir)
                into(jreDir)
            }
            delete(extractDir)

            // 清理 tar.gz
//            targetFile.delete()

            println("JRE installed to ${jreDir}")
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
    dependsOn("build", "copyBuildJar", "copyDependencies", "copyResources", "downloadJre")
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
        val tarFile = file("../output/${rootProject.name}.tar")
        val gzFile = file("../output/${rootProject.name}.tar.gz")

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