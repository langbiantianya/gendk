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
