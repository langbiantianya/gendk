plugins {
    id("buildsrc.convention.kotlin-jvm")
    id("java-library")
}

group = "com.sensorsdata.webhook-helper"
version = "0.0.1-SNAPSHOT"

dependencies {
    compileOnly(libs.servletApi)
    compileOnly(libs.lombok)
    compileOnly(libs.jakartaInjectApi)
    annotationProcessor(libs.lombok)
    implementation(libs.jacksonDatabind)
    implementation(libs.bundles.logback)
    implementation(libs.bundles.jetty)
    implementation(libs.commonsLang3)
    implementation(libs.commonsCollections4)
    implementation(libs.commonsCodec)
}


tasks.test {
    useJUnitPlatform()
}
