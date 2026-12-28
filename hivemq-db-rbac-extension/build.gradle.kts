plugins {
    id("com.hivemq.extension") version "5.0.0"
}

group = "org.hivemqrbac"
description = "HiveMQ DB RBAC Extension"

hivemqExtension {
    name = "HiveMQ DB RBAC Extension"
    author = "HiveMQ DB RBAC contributors"
    priority = 1000
    startPriority = 10000
    sdkVersion = "4.4.0"

    resources {
        from("LICENSE")
        from("NOTICE")
    }
}

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(11)
    options.compilerArgs.addAll(listOf("-parameters"))
    options.encoding = "UTF-8"
}

tasks.processResources {
    from("LICENSE")
    from("NOTICE")
}

tasks.hivemqExtensionJar {
    manifest {
        attributes["Main-Class"] = "org.hivemqrbac.generator.PasswordGenerator"
    }
}

dependencies {
    compileOnly("org.jetbrains:annotations:26.1.0")

    // PostgreSQL JDBC driver. It is merged into the extension JAR by the HiveMQ extension plugin (ShadowJar).
    implementation("org.postgresql:postgresql:42.7.4")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<AbstractArchiveTask>().configureEach {
    filePermissions {
        unix("0644")
    }
    dirPermissions {
        unix("0755")
    }
}
