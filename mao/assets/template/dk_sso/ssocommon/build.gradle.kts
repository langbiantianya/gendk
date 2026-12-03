plugins {
    `java-library`
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.sensorsdata.analytics.sso"
version = "2.1.2"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
    targetCompatibility = JavaVersion.VERSION_17
    sourceCompatibility = JavaVersion.VERSION_17
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.boot:spring-boot-dependencies:4.2.0")
    }
}

dependencies {
    api("org.springframework.boot:spring-boot-starter-webmvc")
    api("io.micrometer:micrometer-core")
    api("io.micrometer:micrometer-registry-prometheus")
    api("io.prometheus:prometheus-metrics-exporter-pushgateway")
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")
    implementation("org.springframework.boot:spring-boot-starter-hazelcast")
    implementation("com.hazelcast:hazelcast")
    implementation("ch.qos.logback:logback-classic")
    implementation("ch.qos.logback:logback-core")
    implementation("com.google.guava:guava:33.8.0-jre")
    implementation("commons-io:commons-io:2.22.0")
    implementation("org.apache.commons:commons-lang3:3.22.0")
    implementation("com.sensorsdata.armada:hyperion-client:0.4.2")
    implementation("org.apache.zookeeper:zookeeper:3.9.7")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("junit:junit")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
