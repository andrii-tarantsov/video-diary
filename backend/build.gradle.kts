plugins {
    kotlin("jvm") version "2.3.21"
    kotlin("plugin.serialization") version "2.3.21"
    application
}

val ktorVersion = "3.6.3"

dependencies {
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-netty:$ktorVersion")
    implementation("io.ktor:ktor-server-auth:$ktorVersion")
    implementation("io.ktor:ktor-server-auth-jwt:$ktorVersion")
    implementation("io.ktor:ktor-server-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-server-status-pages:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
    implementation("ch.qos.logback:logback-classic:1.6.10")

    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("org.flywaydb:flyway-core:13.15.0")
    runtimeOnly("org.flywaydb:flyway-database-postgresql:13.15.0")
    runtimeOnly("com.google.cloud.sql:postgres-socket-factory:1.31.3")

    implementation(platform("com.google.cloud:libraries-bom:26.97.0"))
    implementation("com.google.cloud:google-cloud-storage")
    implementation("com.google.cloud:google-cloud-tasks")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host:$ktorVersion")
    testImplementation("io.ktor:ktor-server-partial-content:$ktorVersion")
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("dev.videodiary.server.MainKt")
}

// Local server for work on the app without Google Cloud, see DevServer.kt.
tasks.register<JavaExec>("runDev") {
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("dev.videodiary.server.DevServerKt")
}

tasks.test {
    useJUnitPlatform()
    maxParallelForks = 2
}
