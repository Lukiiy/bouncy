plugins {
    java
}

group = "me.lukiiy"
version = "1.0-SNAPSHOT"
description = "Makes everything bouncy!"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.9-R0.1-SNAPSHOT")
}

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

tasks {
    processResources {
        val props = mapOf(
            "version" to version,
            "description" to project.description
        )

        filesMatching("plugin.yml") { expand(props) }
    }
}
