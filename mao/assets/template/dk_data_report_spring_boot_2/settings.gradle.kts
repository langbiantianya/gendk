// The settings file is the entry point of every Gradle build.
// Its primary purpose is to define the subprojects.
// It is also used for some aspects of project-wide configuration, like managing plugins, dependencies, etc.
// https://docs.gradle.org/current/userguide/settings_file_basics.html
rootProject.name = "{{.ModuleName}}"

pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/central")
        maven("https://jfrog-internal.sensorsdata.cn/artifactory/maven-public/")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        gradlePluginPortal()
        mavenCentral()
    }
}

gradle.allprojects {
    repositories {
        maven("https://maven.aliyun.com/repository/central")
        maven("https://jfrog-internal.sensorsdata.cn/artifactory/maven-public/")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "{{ if eq .JdkVersionNumber "8" }}0.10.0{{ else }}1.0.0{{ end }}"
}

include("core")
include("app")
