pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/central")
        maven("https://jfrog-internal.sensorsdata.cn/artifactory/maven-public/")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    @Suppress("UnstableApiUsage")
    repositories {
        maven("https://maven.aliyun.com/repository/central")
        maven("https://jfrog-internal.sensorsdata.cn/artifactory/maven-public/")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        gradlePluginPortal()
        mavenCentral()
    }

    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "buildSrc"
