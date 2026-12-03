plugins {
    java
    application
    kotlin("jvm") version "2.4.21"
}

group = "cx.aphex"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven(url = "https://s01.oss.sonatype.org/content/repositories/releases/")
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    testImplementation("junit:junit:4.13.2")

    implementation("com.ealva:ealvatag:0.4.6")
}

application {
    mainClass.set("cx.aphex.dj_pipeline.MainKt")
}
