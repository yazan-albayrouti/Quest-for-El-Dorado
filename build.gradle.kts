plugins {
    kotlin("jvm") version "2.3.0"
    application
    jacoco
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
}

group = "edu.udo.cs.sopra"
version = "1.0"

kotlin {
    jvmToolchain(11)
}

application {
    mainClass.set("MainKt")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("tools.aqua:bgw-gui:0.11")
    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}

detekt {
    config.setFrom("detektConfig.yml")
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    classDirectories.setFrom(sourceSets.main.map { main ->
        main.output.classesDirs.asFileTree.matching {
            exclude("gui/**", "entity/**", "service/bot/**")
        }
    })
    reports {
        xml.required.set(true)
    }
}

distributions {
    main {
        contents {
            from("HowToPlay.pdf")
        }
    }
}

tasks.clean {
    delete("public")
}
